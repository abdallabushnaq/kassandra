/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *   Unless required by applicable law or agreed to in writing, software
 *   distributed under the License is distributed on an "AS IS" BASIS,
 *   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *   See the License for the specific language governing permissions and
 *   limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.service;

import de.bushnaq.abdalla.kassandra.audit.AuditOperationContextHolder;
import de.bushnaq.abdalla.kassandra.dao.*;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.TaskMode;
import de.bushnaq.abdalla.kassandra.repository.*;
import de.bushnaq.abdalla.kassandra.util.AbstractTestUtil;
import de.bushnaq.abdalla.kassandra.util.BackendPlanningDataGenerator;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests product-scoped planning history and its soft-delete replay behavior.
 */
@Tag("UnitTest")
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
public class PlanningChangeServiceTest extends AbstractTestUtil {
    @Autowired
    private ProductAclEntryRepository   aclRepository;
    @Autowired
    private AuditLogService             auditLogService;
    @Autowired
    private EnversPlanningStateService  enversPlanningStateService;
    @Autowired
    private FeatureRepository           featureRepository;
    @Autowired
    private JsonMapper                  jsonMapper;
    @Autowired
    private PlanningChangeService       planningChangeService;
    @Autowired
    private ProductAclService           productAclService;
    @Autowired
    private ProductRepository           productRepository;
    @Autowired
    private SprintRepository            sprintRepository;
    @Autowired
    private TaskRepository              taskRepository;
    @Autowired
    private UndoableOperationRepository undoableOperationRepository;
    @Autowired
    private VersionRepository           versionRepository;
    @Autowired
    private WorklogRepository           worklogRepository;

    /**
     * Uses the complete deletion revision when no earlier ACL audit row exists.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void aclDeletionWithoutEarlierAuditStateIsUndoable() {
        PlanningData       data       = createPlanningData();
        ProductAclEntryDAO permission = permission(data.product().getId(), UUID.randomUUID());
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> aclRepository.save(permission));
        ProductAclEntryDAO original = aclRepository.findById(permission.getId()).orElseThrow();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> entityManager
                .createNativeQuery("DELETE FROM product_acl_entries_aud WHERE id = :id")
                .setParameter("id", permission.getId()).executeUpdate());
        planningChangeService.delete(ProductAclEntryDAO.class, permission.getId(), "Revoked legacy permission");
        var deletion = planningChangeService.history(data.product().getId()).getFirst();
        var entry    = deletion.getEntries().getFirst();
        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                assertTrue(enversPlanningStateService.findBeforeRevision(ProductAclEntryDAO.class, permission.getId(),
                        entry.getRevisionNumber()).isEmpty()));
        planningChangeService.undo(data.product().getId());
        ProductAclEntryDAO restored = aclRepository.findById(permission.getId()).orElseThrow();
        assertEquals(original.getUserId(), restored.getUserId());
        assertEquals(original.getCreated(), restored.getCreated());
        assertEquals(original.getUpdated(), restored.getUpdated());
        planningChangeService.redo(data.product().getId());
        assertFalse(aclRepository.existsById(permission.getId()));
    }

    /**
     * Restores ACL scalar updates and rejects replay when its recorded source revision is missing.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void aclUpdatesReplayAndMissingSourceFailsExplicitly() {
        PlanningData       data           = createPlanningData();
        UUID               originalUserId = UUID.randomUUID();
        ProductAclEntryDAO permission     = permission(data.product().getId(), originalUserId);
        planningChangeService.persist(permission, "Granted permission");
        UUID replacementUserId = UUID.randomUUID();
        permission.setUserId(replacementUserId);
        planningChangeService.update(permission, "Changed permission");
        planningChangeService.undo(data.product().getId());
        assertEquals(originalUserId, aclRepository.findById(permission.getId()).orElseThrow().getUserId());
        planningChangeService.redo(data.product().getId());
        assertEquals(replacementUserId, aclRepository.findById(permission.getId()).orElseThrow().getUserId());
        var operation = planningChangeService.history(data.product().getId()).getFirst();
        int revision  = operation.getEntries().getFirst().getRevisionNumber();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> entityManager
                .createNativeQuery("DELETE FROM product_acl_entries_aud WHERE id = :id AND rev = :rev")
                .setParameter("id", permission.getId()).setParameter("rev", revision).executeUpdate());
        assertThrows(IllegalStateException.class, () -> planningChangeService.undo(data.product().getId()));
        assertEquals(replacementUserId, aclRepository.findById(permission.getId()).orElseThrow().getUserId());
        assertFalse(undoableOperationRepository.findById(operation.getId()).orElseThrow().isUndone());
    }

    private void addPredecessor(UUID taskId, UUID predecessorId) {
        TaskDAO     task     = taskRepository.findById(taskId).orElseThrow();
        RelationDAO relation = new RelationDAO();
        relation.setPredecessorId(predecessorId);
        relation.setVisible(true);
        task.getPredecessors().add(relation);
        planningChangeService.update(task, "Added relation");
    }

    private void assertDaoState(Object expected, Object actual) throws Exception {
        assertEquals(jsonMapper.writeValueAsString(expected), jsonMapper.writeValueAsString(actual));
    }

    /**
     * Displays historical relation endpoints before and after task renaming.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void auditUsesHistoricalRelationNames() {
        PlanningData data     = createPlanningData();
        RelationDAO  relation = new RelationDAO();
        relation.setPredecessorId(data.task().getId());
        relation.setVisible(true);
        data.childTask().getPredecessors().add(relation);
        planningChangeService.update(data.childTask(), "Added relation");
        TaskDAO child = taskRepository.findById(data.childTask().getId()).orElseThrow();
        child.getPredecessors().getFirst().setVisible(false);
        planningChangeService.update(child, "Changed relation visibility");
        assertTrue(auditLogService.find(null, "UPDATE", "Relation", null, null, 0, 50).items().stream()
                .filter(event -> relation.getId().toString().equals(event.entityId()))
                .anyMatch(event -> event.fieldChanges().stream()
                        .anyMatch(change -> change.contains("visible: true -> false"))));

        data.task().setName("Renamed task");
        planningChangeService.update(data.task(), "Renamed task");
        child = taskRepository.findById(data.childTask().getId()).orElseThrow();
        child.getPredecessors().clear();
        planningChangeService.update(child, "Removed relation");

        var history = auditLogService.find(null, null, "Relation", null, null, 0, 50).items().stream()
                .filter(event -> relation.getId().toString().equals(event.entityId())).toList();
        assertTrue(history.stream().anyMatch(event -> "Task -> Child task".equals(event.label())));
        assertTrue(history.stream().anyMatch(event -> "Renamed task -> Child task".equals(event.label())));

    }

    private <T> T copy(T source, Class<T> entityType) throws Exception {
        return jsonMapper.readValue(jsonMapper.writeValueAsString(source), entityType);
    }

    private PlanningData createPlanningData() {
        ProductDAO product = new ProductDAO();
        product.setName("Product");
        planningChangeService.persist(product, "Created product");
        VersionDAO version = new VersionDAO();
        version.setProductId(product.getId());
        version.setName("1.0");
        planningChangeService.persist(version, "Created version");
        FeatureDAO feature = new FeatureDAO();
        feature.setVersionId(version.getId());
        feature.setName("Feature");
        planningChangeService.persist(feature, "Created feature");
        SprintDAO sprint = new SprintDAO();
        sprint.setFeatureId(feature.getId());
        sprint.setName("Sprint");
        sprint.setStatus(Status.CREATED);
        sprint.setStart(LocalDateTime.of(2026, 1, 1, 9, 0));
        sprint.setEnd(LocalDateTime.of(2026, 1, 14, 17, 0));
        sprint.setOriginalEstimation(Duration.ofHours(120));
        sprint.setRemaining(Duration.ofHours(120));
        sprint.setWorked(Duration.ZERO);
        planningChangeService.persist(sprint, "Created sprint");
        TaskDAO task = task(sprint.getId(), null, "Task", LocalDateTime.of(2026, 1, 2, 9, 0));
        planningChangeService.persist(task, "Created task");
        TaskDAO child = task(sprint.getId(), task.getId(), "Child task", LocalDateTime.of(2026, 1, 3, 9, 0));
        planningChangeService.persist(child, "Created child task");
        return new PlanningData(product, version, feature, sprint, task, child);
    }

    /**
     * Retains a deleted product as a tombstone and restores it through undo.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void deleteUndoRedoRetainsTombstoneAndAuditHistory() {
        ProductDAO product = new ProductDAO();
        product.setName("History product");
        UUID productId = product.getId();
        planningChangeService.persist(product, "Created product");

        product.setName("Renamed history product");
        planningChangeService.update(product, "Renamed product");
        planningChangeService.deleteTree(ProductDAO.class, productId, "Deleted product hierarchy");

        assertTrue(productRepository.findById(productId).isEmpty());
        assertEquals(1, ((Number) entityManager.createNativeQuery("SELECT COUNT(*) FROM products WHERE id = :id")
                .setParameter("id", productId)
                .getSingleResult()).intValue());
        assertEquals(Boolean.TRUE, entityManager.createNativeQuery("SELECT deleted FROM products WHERE id = :id")
                .setParameter("id", productId)
                .getSingleResult());

        planningChangeService.undo(productId);
        assertEquals(Boolean.FALSE, entityManager.createNativeQuery("SELECT deleted FROM products WHERE id = :id")
                .setParameter("id", productId)
                .getSingleResult());
        assertEquals("Renamed history product", productRepository.findById(productId).orElseThrow().getName());
        assertTrue(planningChangeService.canRedo(productId));

        planningChangeService.redo(productId);
        assertTrue(productRepository.findById(productId).isEmpty());
        assertFalse(planningChangeService.canRedo(productId));
        assertEquals(3, planningChangeService.history(productId).size());
        assertTrue(((Number) entityManager.createNativeQuery("SELECT COUNT(*) FROM audit_revisions").getSingleResult()).intValue() >= 5);
        var auditEvents = auditLogService.find(null, null, "History product", null, null, 0, 50).items();
        assertTrue(auditEvents.stream()
                .anyMatch(event -> event.replay() && event.fieldChanges().stream()
                        .anyMatch(change -> change.startsWith("deleted:"))), auditEvents.toString());
    }

    /**
     * Restores a grouped revoke/re-grant without colliding with the permission's unique slot.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void groupedAclReplacementPreservesUniquePermissionSlot() {
        PlanningData       data     = createPlanningData();
        ProductAclEntryDAO original = permission(data.product().getId(), UUID.randomUUID());
        planningChangeService.persist(original, "Granted user access");
        UUID operationId = UUID.randomUUID();
        AuditOperationContextHolder.setOperationId(operationId);
        planningChangeService.delete(ProductAclEntryDAO.class, original.getId(), "Replaced permission");
        ProductAclEntryDAO replacement = permission(data.product().getId(), original.getUserId());
        AuditOperationContextHolder.setOperationId(operationId);
        planningChangeService.persist(replacement, "Replaced permission");
        var entries = undoableOperationRepository.findById(operationId).orElseThrow().getEntries();
        assertEquals(2, entries.size());
        assertNotEquals(entries.getFirst().getRevisionNumber(), entries.getLast().getRevisionNumber());
        for (int replay = 0; replay < 2; replay++) {
            planningChangeService.undo(data.product().getId());
            assertTrue(aclRepository.existsById(original.getId()));
            assertFalse(aclRepository.existsById(replacement.getId()));
            planningChangeService.redo(data.product().getId());
            assertFalse(aclRepository.existsById(original.getId()));
            assertTrue(aclRepository.existsById(replacement.getId()));
        }
    }

    /**
     * Groups multiple transactions by their Envers revision references without persisting JSON snapshots.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void groupedOperationsReferenceDistinctEnversRevisions() {
        PlanningData data        = createPlanningData();
        UUID         operationId = UUID.randomUUID();

        AuditOperationContextHolder.setOperationId(operationId);
        data.task().setName("First grouped update");
        planningChangeService.update(data.task(), "Grouped task updates");

        TaskDAO updatedTask = taskRepository.findById(data.task().getId()).orElseThrow();
        AuditOperationContextHolder.setOperationId(operationId);
        updatedTask.setName("Second grouped update");
        planningChangeService.update(updatedTask, "Grouped task updates");

        UndoableOperationDAO operation = undoableOperationRepository.findById(operationId).orElseThrow();
        assertEquals(2, operation.getEntries().size());
        assertTrue(operation.getEntries().stream().allMatch(entry -> entry.getRevisionNumber() > 0));
        assertNotEquals(operation.getEntries().getFirst().getRevisionNumber(), operation.getEntries().getLast().getRevisionNumber());
        assertEquals(0, ((Number) entityManager.createNativeQuery("""
                SELECT COUNT(*)
                FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'UNDOABLE_OPERATION_ENTRIES'
                  AND COLUMN_NAME IN ('BEFORE_SNAPSHOT', 'AFTER_SNAPSHOT')
                """).getSingleResult()).intValue());

        planningChangeService.undo(data.product().getId());
        assertEquals("Task", taskRepository.findById(data.task().getId()).orElseThrow().getName());
        planningChangeService.redo(data.product().getId());
        assertEquals("Second grouped update", taskRepository.findById(data.task().getId()).orElseThrow().getName());
    }

    /**
     * Keeps an undone product creation in the history scope after the product is soft-deleted.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "USER")
    public void historyProductIdsIncludeUndoneProductCreation() {
        ProductDAO product = new ProductDAO();
        product.setName("Product");
        planningChangeService.persist(product, "Created product");
        planningChangeService.undo(product.getId());

        assertTrue(productRepository.findById(product.getId()).isEmpty());
        assertTrue(planningChangeService.historyProductIds().contains(product.getId()));
    }

    /**
     * Denies incomplete lifecycle evidence and rolls back the whole tree restoration.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void incompleteAclStateRollsBackProductUndo() {
        PlanningData       data       = createPlanningData();
        ProductAclEntryDAO permission = permission(data.product().getId(), UUID.randomUUID());
        planningChangeService.persist(permission, "Granted permission");
        planningChangeService.deleteTree(ProductDAO.class, data.product().getId(), "Deleted product hierarchy");
        var deletion = planningChangeService.history(data.product().getId()).getFirst();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> entityManager
                .createNativeQuery("UPDATE product_acl_entries_aud SET product_id = NULL WHERE id = :id")
                .setParameter("id", permission.getId()).executeUpdate());
        assertTrue(planningChangeService.historicalProductAcl(data.product().getId()).isEmpty());
        assertThrows(IllegalStateException.class, () -> planningChangeService.undo(data.product().getId()));
        assertTrue(productRepository.findById(data.product().getId()).isEmpty());
        assertTrue(taskRepository.findById(data.childTask().getId()).isEmpty());
        assertTrue(aclRepository.findByProductId(data.product().getId()).isEmpty());
        assertFalse(undoableOperationRepository.findById(deletion.getId()).orElseThrow().isUndone());
    }

    /**
     * Keeps redo available after idempotent revocations, and discards it after a real permission mutation.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void noOpRevocationPreservesRedoBranch() {
        PlanningData       data       = createPlanningData();
        ProductAclEntryDAO permission = permission(data.product().getId(), UUID.randomUUID());
        planningChangeService.persist(permission, "Granted permission");
        planningChangeService.undo(data.product().getId());
        int historySize = planningChangeService.history(data.product().getId()).size();
        productAclService.revokeUserAccess(data.product().getId(), permission.getUserId());
        productAclService.revokeGroupAccess(data.product().getId(), UUID.randomUUID());
        assertTrue(planningChangeService.canRedo(data.product().getId()));
        assertEquals(historySize, planningChangeService.history(data.product().getId()).size());
        planningChangeService.persist(permission(data.product().getId(), UUID.randomUUID()), "Granted another permission");
        assertFalse(planningChangeService.canRedo(data.product().getId()));
        assertEquals(historySize, planningChangeService.history(data.product().getId()).size());
    }

    private ProductAclEntryDAO permission(UUID productId, UUID userId) {
        ProductAclEntryDAO permission = new ProductAclEntryDAO();
        permission.setProductId(productId);
        permission.setUserId(userId);
        return permission;
    }

    private List<UUID> predecessors(UUID taskId) {
        return taskRepository.findById(taskId).orElseThrow().getPredecessors().stream().map(RelationDAO::getPredecessorId).toList();
    }

    /**
     * Physically removes and recreates permissions while retaining the planning tree's tombstones.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void productTreeDeletionRestoresCompleteAcl() {
        PlanningData       data            = createPlanningData();
        ProductAclEntryDAO userPermission  = permission(data.product().getId(), UUID.randomUUID());
        ProductAclEntryDAO groupPermission = new ProductAclEntryDAO();
        groupPermission.setProductId(data.product().getId());
        groupPermission.setGroupId(UUID.randomUUID());
        planningChangeService.persistBatch(List.of(userPermission, groupPermission), "Granted permissions");
        ProductAclEntryDAO original = aclRepository.findById(userPermission.getId()).orElseThrow();
        planningChangeService.deleteTree(ProductDAO.class, data.product().getId(), "Deleted product hierarchy");
        assertTrue(aclRepository.findByProductId(data.product().getId()).isEmpty());
        assertEquals(2, planningChangeService.historicalProductAcl(data.product().getId()).size());
        for (int replay = 0; replay < 2; replay++) {
            planningChangeService.undo(data.product().getId());
            ProductAclEntryDAO restored = aclRepository.findById(original.getId()).orElseThrow();
            assertEquals(original.getProductId(), restored.getProductId());
            assertEquals(original.getUserId(), restored.getUserId());
            assertEquals(original.getCreated(), restored.getCreated());
            assertEquals(original.getUpdated(), restored.getUpdated());
            assertTrue(aclRepository.existsById(groupPermission.getId()));
            assertTrue(taskRepository.existsById(data.childTask().getId()));
            planningChangeService.redo(data.product().getId());
            assertTrue(aclRepository.findByProductId(data.product().getId()).isEmpty());
            assertTrue(productRepository.findById(data.product().getId()).isEmpty());
        }
    }

    /**
     * Undoes and redoes relation add, update, and removal through the owning task.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void relationAddUpdateAndDeleteUndo() {
        PlanningData data = createPlanningData();
        // Add Relation
        RelationDAO relation = new RelationDAO();
        relation.setPredecessorId(data.task().getId());
        relation.setVisible(true);
        data.childTask().getPredecessors().add(relation);
        TaskDAO child = planningChangeService.update(data.childTask(), "Added relation");
        planningChangeService.undo(data.product().getId());
        assertTrue(taskRepository.findById(child.getId()).orElseThrow().getPredecessors().isEmpty());
        planningChangeService.redo(data.product().getId());

        // Update Relation
        child = taskRepository.findById(child.getId()).orElseThrow();
        child.getPredecessors().getFirst().setVisible(false);
        child = planningChangeService.update(child, "Updated relation");
        planningChangeService.undo(data.product().getId());
        assertTrue(taskRepository.findById(child.getId()).orElseThrow().getPredecessors().getFirst().getVisible());

        // Delete Relation
        child = taskRepository.findById(child.getId()).orElseThrow();
        child.getPredecessors().clear();
        planningChangeService.update(child, "Deleted relation");
        planningChangeService.undo(data.product().getId());
        assertEquals(1, taskRepository.findById(child.getId()).orElseThrow().getPredecessors().size());
    }

    private void rename(UUID productId, String name) {
        ProductDAO product = productRepository.findById(productId).orElseThrow();
        product.setName(name);
        planningChangeService.update(product, "Renamed product");
    }

    /**
     * Restores each parent aggregate after an update and complete subtree deletion.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void sprintFeatureVersionAndProductAddUpdateDeleteUndo() {
        PlanningData data = createPlanningData();
        // Update and Delete Sprint
        data.sprint().setStart(data.sprint().getStart().plusDays(2));
        planningChangeService.update(data.sprint(), "Moved sprint");
        planningChangeService.undo(data.product().getId());
        assertEquals(LocalDateTime.of(2026, 1, 1, 9, 0), sprintRepository.findById(data.sprint().getId()).orElseThrow().getStart());
        planningChangeService.deleteTree(SprintDAO.class, data.sprint().getId(), "Deleted sprint hierarchy");
        planningChangeService.undo(data.product().getId());
        assertTrue(sprintRepository.findById(data.sprint().getId()).isPresent());
        // Update and Delete Feature
        data.feature().setName("Renamed feature");
        planningChangeService.update(data.feature(), "Updated feature");
        planningChangeService.undo(data.product().getId());
        assertEquals("Feature", featureRepository.findById(data.feature().getId()).orElseThrow().getName());
        planningChangeService.deleteTree(FeatureDAO.class, data.feature().getId(), "Deleted feature hierarchy");
        planningChangeService.undo(data.product().getId());
        assertTrue(featureRepository.findById(data.feature().getId()).isPresent());
        // Update and Delete Version
        data.version().setName("2.0");
        planningChangeService.update(data.version(), "Updated version");
        planningChangeService.undo(data.product().getId());
        assertEquals("1.0", versionRepository.findById(data.version().getId()).orElseThrow().getName());
        planningChangeService.deleteTree(VersionDAO.class, data.version().getId(), "Deleted version hierarchy");
        planningChangeService.undo(data.product().getId());
        assertTrue(versionRepository.findById(data.version().getId()).isPresent());
        // Delete Product
        planningChangeService.deleteTree(ProductDAO.class, data.product().getId(), "Deleted product hierarchy");
        planningChangeService.undo(data.product().getId());
        assertTrue(productRepository.findById(data.product().getId()).isPresent());
    }

    private TaskDAO task(UUID sprintId, UUID parentTaskId, String name, LocalDateTime start) {
        TaskDAO task = new TaskDAO();
        task.setSprintId(sprintId);
        task.setParentTaskId(parentTaskId);
        task.setName(name);
        task.setStart(start);
        task.setFinish(start.plusDays(5));
        task.setDuration(Duration.ofDays(5));
        task.setMinEstimate(Duration.ofHours(32));
        task.setMaxEstimate(Duration.ofHours(48));
        task.setRemainingEstimate(Duration.ofHours(40));
        task.setTimeSpent(Duration.ofHours(8));
        task.setImpactOnCost(true);
        task.setCritical(true);
        task.setProgress(0.0f);
        task.setTaskMode(TaskMode.MANUALLY_SCHEDULED);
        return task;
    }

    /**
     * Restores a deleted task subtree and reverts a batch task-date move.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void taskDeleteAndTaskTreeDateMoveUndo() {
        PlanningData data = createPlanningData();
        // Update Task and Subtasks
        LocalDateTime originalParentStart = data.task().getStart();
        LocalDateTime originalChildStart  = data.childTask().getStart();
        data.task().setStart(originalParentStart.plusDays(3));
        data.childTask().setStart(originalChildStart.plusDays(3));
        planningChangeService.updateBatch(List.of(data.task(), data.childTask()), "Moved task tree");
        planningChangeService.undo(data.product().getId());
        assertEquals(originalParentStart, taskRepository.findById(data.task().getId()).orElseThrow().getStart());
        assertEquals(originalChildStart, taskRepository.findById(data.childTask().getId()).orElseThrow().getStart());

        // Delete Task Tree
        planningChangeService.deleteTaskTree(data.task().getId(), "Deleted task hierarchy");
        assertTrue(taskRepository.findById(data.task().getId()).isEmpty());
        assertTrue(taskRepository.findById(data.childTask().getId()).isEmpty());
        planningChangeService.undo(data.product().getId());
        assertTrue(taskRepository.findById(data.task().getId()).isPresent());
        assertTrue(taskRepository.findById(data.childTask().getId()).isPresent());
    }

    /**
     * Restores the complete previous task state after two consecutive undo operations.
     *
     * @throws Exception if a DAO snapshot cannot be serialized
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void twoConsecutiveUndosRestoreCompleteTaskStates() throws Exception {
        BackendPlanningDataGenerator.PlanningData data     = new BackendPlanningDataGenerator(planningChangeService).createPlanningData();
        TaskDAO                                   original = copy(data.task(), TaskDAO.class);
        data.task().setName("First update");
        data.task().setMinEstimate(Duration.ofHours(36));
        data.task().setMaxEstimate(Duration.ofHours(56));
        data.task().setDuration(Duration.ofDays(7));
        planningChangeService.update(data.task(), "First task update");
        TaskDAO firstUpdate = copy(taskRepository.findById(data.task().getId()).orElseThrow(), TaskDAO.class);
        data.task().setName("Second update");
        data.task().setRemainingEstimate(Duration.ofHours(12));
        data.task().setProgress(0.7f);
        planningChangeService.update(data.task(), "Second task update");

        planningChangeService.undo(data.product().getId());
        assertDaoState(firstUpdate, taskRepository.findById(data.task().getId()).orElseThrow());
        planningChangeService.undo(data.product().getId());
        assertDaoState(original, taskRepository.findById(data.task().getId()).orElseThrow());
    }

    /**
     * Undo brings back the state right before the change, also when an earlier undo or redo wrote that state.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void undoAfterUndoRestoresTheStateBeforeTheChange() {
        UUID productId = createPlanningData().product().getId();
        rename(productId, "B");
        planningChangeService.undo(productId);
        rename(productId, "C");
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var changes = planningChangeService.entityChanges(planningChangeService.history(productId).getFirst()).getFirst().getFieldChanges();
            assertTrue(changes.contains("name: Product -> C"), changes.toString());
        });
        planningChangeService.undo(productId);
        assertEquals("Product", productRepository.findById(productId).orElseThrow().getName());
        planningChangeService.redo(productId);
        assertEquals("C", productRepository.findById(productId).orElseThrow().getName());

        // The state before the next change was written by a redo
        rename(productId, "D");
        planningChangeService.undo(productId);
        assertEquals("C", productRepository.findById(productId).orElseThrow().getName());
        planningChangeService.undo(productId);
        assertEquals("Product", productRepository.findById(productId).orElseThrow().getName());
    }

    /**
     * A dependency that was undone does not come back with the undo of a later change.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void undoAfterUndoRestoresThePredecessors() {
        PlanningData data      = createPlanningData();
        UUID         productId = data.product().getId();
        UUID         childId   = data.childTask().getId();
        TaskDAO      other     = task(data.sprint().getId(), null, "Other task", LocalDateTime.of(2026, 1, 2, 9, 0));
        planningChangeService.persist(other, "Created task");
        addPredecessor(childId, data.task().getId());
        planningChangeService.undo(productId);
        addPredecessor(childId, other.getId());
        planningChangeService.undo(productId);
        assertTrue(predecessors(childId).isEmpty());
        planningChangeService.redo(productId);
        assertEquals(List.of(other.getId()), predecessors(childId));

        // A dependency that came back with an undo is still there after the undo of a later change
        TaskDAO child = taskRepository.findById(childId).orElseThrow();
        child.getPredecessors().clear();
        planningChangeService.update(child, "Removed relation");
        planningChangeService.undo(productId);
        assertEquals(List.of(other.getId()), predecessors(childId));
        addPredecessor(childId, data.task().getId());
        assertEquals(2, predecessors(childId).size());
        planningChangeService.undo(productId);
        assertEquals(List.of(other.getId()), predecessors(childId));
    }

    /**
     * Undoes and redoes worklog creation, update, and deletion.
     */
    @Test
    @WithMockUser(username = "history-user", roles = "ADMIN")
    public void worklogAddUpdateAndDeleteUndo() {
        PlanningData data = createPlanningData();
        // Add Worklog
        WorklogDAO worklog = new WorklogDAO();
        worklog.setAuthorId(UUID.randomUUID());
        worklog.setSprintId(data.sprint().getId());
        worklog.setTaskId(data.task().getId());
        worklog.setStart(LocalDateTime.of(2026, 1, 5, 9, 0));
        worklog.setTimeSpent(Duration.ofHours(2));
        worklog.setTimeRemainingEstimate(Duration.ofHours(6));
        worklog.setComment("initial");
        planningChangeService.persist(worklog, "Created worklog");
        planningChangeService.undo(data.product().getId());
        assertTrue(worklogRepository.findById(worklog.getId()).isEmpty());
        planningChangeService.redo(data.product().getId());

        // Update Worklog
        worklog.setComment("updated");
        planningChangeService.update(worklog, "Updated worklog");
        planningChangeService.undo(data.product().getId());
        assertEquals("initial", worklogRepository.findById(worklog.getId()).orElseThrow().getComment());

        // Delete Worklog
        planningChangeService.delete(WorklogDAO.class, worklog.getId(), "Deleted worklog");
        planningChangeService.undo(data.product().getId());
        assertTrue(worklogRepository.findById(worklog.getId()).isPresent());
    }

    private record PlanningData(ProductDAO product, VersionDAO version, FeatureDAO feature, SprintDAO sprint,
                                TaskDAO task,
                                TaskDAO childTask) {
    }
}
