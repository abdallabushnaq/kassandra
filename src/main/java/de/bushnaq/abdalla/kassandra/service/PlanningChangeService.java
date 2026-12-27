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

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.audit.AuditOperationContextHolder;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dao.FeatureDAO;
import de.bushnaq.abdalla.kassandra.dao.ProductDAO;
import de.bushnaq.abdalla.kassandra.dao.ProductAclEntryDAO;
import de.bushnaq.abdalla.kassandra.dao.RelationDAO;
import de.bushnaq.abdalla.kassandra.dao.SprintDAO;
import de.bushnaq.abdalla.kassandra.dao.TaskDAO;
import de.bushnaq.abdalla.kassandra.dao.UndoableOperationDAO;
import de.bushnaq.abdalla.kassandra.dao.UndoableOperationEntryDAO;
import de.bushnaq.abdalla.kassandra.dao.VersionDAO;
import de.bushnaq.abdalla.kassandra.dao.WorklogDAO;
import de.bushnaq.abdalla.kassandra.dto.UndoRedoHistory;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.repository.FeatureRepository;
import de.bushnaq.abdalla.kassandra.repository.ProductRepository;
import de.bushnaq.abdalla.kassandra.repository.ProductAclEntryRepository;
import de.bushnaq.abdalla.kassandra.repository.SprintRepository;
import de.bushnaq.abdalla.kassandra.repository.TaskRepository;
import de.bushnaq.abdalla.kassandra.repository.UndoableOperationRepository;
import de.bushnaq.abdalla.kassandra.repository.UserRepository;
import de.bushnaq.abdalla.kassandra.repository.UserGroupRepository;
import de.bushnaq.abdalla.kassandra.repository.VersionRepository;
import de.bushnaq.abdalla.kassandra.repository.WorklogRepository;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.util.date.DateUtil;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.envers.RevisionType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.BeanUtils;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Records and replays planning-data changes as product-scoped undoable operations.
 */
@Service
@Slf4j
public class PlanningChangeService {
    @Autowired
    private CacheManager                cacheManager;
    @Autowired
    private EntityManager               entityManager;
    @Autowired
    private EnversPlanningStateService  enversPlanningStateService;
    @Autowired
    private FeatureRepository           featureRepository;
    @Autowired
    private JsonMapper                  objectMapper;
    @Autowired
    private ProductRepository           productRepository;
    @Autowired
    private ProductAclEntryRepository   productAclEntryRepository;
    @Autowired
    private SprintRepository            sprintRepository;
    @Autowired
    private TaskKeyService              taskKeyService;
    @Autowired
    private TaskRepository              taskRepository;
    @Autowired
    private UndoableOperationRepository undoableOperationRepository;
    @Autowired
    private UserRepository              userRepository;
    @Autowired
    private UserGroupRepository         userGroupRepository;
    @Autowired
    private VersionRepository           versionRepository;
    @Autowired
    private WorklogRepository           worklogRepository;

    /**
     * Returns whether the product has a currently applied operation to undo.
     *
     * @param productId the product history to inspect
     * @return {@code true} when undo is available
     */
    public boolean canUndo(UUID productId) {
        return undoableOperationRepository.findFirstByProductIdAndUndoneFalseOrderBySequenceNumberDesc(productId).isPresent();
    }

    /**
     * Returns whether the product has a currently undone operation to redo.
     *
     * @param productId the product history to inspect
     * @return {@code true} when redo is available
     */
    public boolean canRedo(UUID productId) {
        return undoableOperationRepository.findFirstByProductIdAndUndoneTrueOrderBySequenceNumberAsc(productId).isPresent();
    }

    /**
     * Deletes a task, its descendants, and inbound predecessor references as one operation.
     *
     * @param taskId  root task ID
     * @param summary user-visible operation description
     * @throws IllegalArgumentException when the task does not exist
     */
    @Transactional
    public void deleteTaskTree(UUID taskId, String summary) {
        TaskDAO rootTask = entityManager.find(TaskDAO.class, taskId);
        if (rootTask == null) {
            throw new IllegalArgumentException("Planning entity does not exist: " + taskId);
        }
        UUID          productId     = resolveProductId(rootTask);
        List<TaskDAO> tasksToDelete = new java.util.ArrayList<>();
        collectTaskTree(rootTask, tasksToDelete);
        java.util.Set<UUID> taskIds = tasksToDelete.stream().map(TaskDAO::getId).collect(java.util.stream.Collectors.toSet());
        List<TaskDAO> inboundTasks = taskRepository.findByPredecessorIdIn(taskIds).stream()
                .filter(task -> !taskIds.contains(task.getId()))
                .toList();

        UndoableOperationDAO operation      = createOperation(productId, "DELETE", summary);
        int                  revisionNumber = enversPlanningStateService.currentRevisionNumber();
        List<PendingEntry>   entries        = new java.util.ArrayList<>();
        try {
            int restoreOrder = tasksToDelete.size();
            for (TaskDAO task : tasksToDelete) {
                entries.addAll(pendingEntries(task, restoreOrder--));
            }
            for (TaskDAO inboundTask : inboundTasks) {
                List<PendingEntry> inboundEntries = pendingEntries(inboundTask, ++restoreOrder);
                inboundTask.getPredecessors().removeIf(relation -> taskIds.contains(relation.getPredecessorId()));
                addTaskRelationEntries(inboundEntries, inboundTask, restoreOrder);
                entries.addAll(inboundEntries);
            }
            tasksToDelete.reversed().forEach(entityManager::remove);
            finishOperation(operation, revisionNumber, entries);
        } finally {
            AuditOperationContextHolder.clear();
        }
    }

    /**
     * Deletes a planning entity and all planning descendants as one operation.
     *
     * @param entityType product, version, feature, or sprint entity class
     * @param id         root entity ID
     * @param summary    user-visible operation description
     * @throws IllegalArgumentException when the root does not exist or is unsupported
     */
    @Transactional
    public void deleteTree(Class<?> entityType, UUID id, String summary) {
        if (entityType == TaskDAO.class) {
            deleteTaskTree(id, summary);
            return;
        }
        Object root = entityManager.find(entityType, id);
        if (root == null) {
            throw new IllegalArgumentException("Planning entity does not exist: " + id);
        }
        List<Object> entities = new java.util.ArrayList<>();
        collectPlanningTree(root, entities);
        java.util.Set<UUID> taskIds = entities.stream()
                .filter(TaskDAO.class::isInstance)
                .map(TaskDAO.class::cast)
                .map(TaskDAO::getId)
                .collect(java.util.stream.Collectors.toSet());
        List<TaskDAO> inboundTasks = taskIds.isEmpty() ? List.of() : taskRepository.findByPredecessorIdIn(taskIds).stream()
                .filter(task -> !taskIds.contains(task.getId()))
                .toList();
        UndoableOperationDAO operation      = createOperation(resolveProductId(root), "DELETE", summary);
        int                  revisionNumber = enversPlanningStateService.currentRevisionNumber();
        List<PendingEntry>   entries        = new java.util.ArrayList<>();
        try {
            int restoreOrder = entities.size();
            for (Object entity : entities) {
                entries.addAll(pendingEntries(entity, restoreOrder--));
            }
            for (TaskDAO inboundTask : inboundTasks) {
                List<PendingEntry> inboundEntries = pendingEntries(inboundTask, ++restoreOrder);
                inboundTask.getPredecessors().removeIf(relation -> taskIds.contains(relation.getPredecessorId()));
                addTaskRelationEntries(inboundEntries, inboundTask, restoreOrder);
                entries.addAll(inboundEntries);
            }
            entities.reversed().forEach(entityManager::remove);
            finishOperation(operation, revisionNumber, entries);
        } finally {
            AuditOperationContextHolder.clear();
        }
    }

    /**
     * Deletes an existing planning entity and records its previous state.
     *
     * @param entityType entity class
     * @param id         entity ID
     * @param summary    user-visible operation description
     * @throws IllegalArgumentException when the entity does not exist
     */
    @Transactional
    public void delete(Class<?> entityType, UUID id, String summary) {
        Object existing = entityManager.find(entityType, id);
        if (existing == null) {
            throw new IllegalArgumentException("Planning entity does not exist: " + id);
        }
        UndoableOperationDAO operation      = createOperation(resolveProductId(existing), "DELETE", summary);
        int                  revisionNumber = enversPlanningStateService.currentRevisionNumber();
        try {
            entityManager.remove(existing);
            finishOperation(operation, revisionNumber, pendingEntries(existing, 0));
        } finally {
            AuditOperationContextHolder.clear();
        }
    }

    /**
     * Returns the product-scoped operation history, newest first.
     *
     * @param productId the product history to retrieve
     * @return immutable operation metadata and revision references
     */
    public List<UndoableOperationDAO> history(UUID productId) {
        return undoableOperationRepository.findByProductIdOrderBySequenceNumberDesc(productId);
    }

    /**
     * Returns product IDs that have recorded planning history.
     *
     * @return product IDs with at least one operation
     */
    public List<UUID> historyProductIds() {
        return undoableOperationRepository.findDistinctProductIds();
    }

    /**
     * Loads the permissions captured by the lifecycle operation making a product absent.
     * Live products must use their current ACL instead.
     *
     * @param productId absent product whose history access is checked
     * @return complete lifecycle permissions, or an empty list when no trustworthy boundary exists
     */
    @Transactional
    public List<ProductAclEntryDAO> historicalProductAcl(UUID productId) {
        if (productRepository.existsById(productId)) {
            return List.of();
        }
        List<UndoableOperationEntryDAO> boundaries = undoableOperationRepository
                .findAppliedProductEntries(productId, ProductDAO.class.getName(), PageRequest.of(0, 1));
        RevisionType expectedType = RevisionType.DEL;
        if (boundaries.isEmpty()) {
            boundaries   = undoableOperationRepository
                    .findUndoneProductEntries(productId, ProductDAO.class.getName(), PageRequest.of(0, 1));
            expectedType = RevisionType.ADD;
        }
        if (boundaries.isEmpty()) {
            return List.of();
        }
        UndoableOperationEntryDAO boundary = boundaries.getFirst();
        Optional<EnversPlanningStateService.HistoricalState> productState = enversPlanningStateService
                .findAtRevision(ProductDAO.class, productId, boundary.getRevisionNumber());
        if (productState.isEmpty() || productState.get().revisionType() != expectedType) {
            log.warn("No trustworthy lifecycle boundary for absent product {}", productId);
            return List.of();
        }
        List<ProductAclEntryDAO> permissions = new ArrayList<>();
        for (UndoableOperationEntryDAO entry : undoableOperationRepository.findLifecycleAclEntries(
                boundary.getOperation().getId(), boundary.getRevisionNumber(), ProductAclEntryDAO.class.getName())) {
            Optional<EnversPlanningStateService.HistoricalState> state = enversPlanningStateService
                    .findAtRevision(ProductAclEntryDAO.class, entry.getEntityId(), entry.getRevisionNumber());
            if (state.isEmpty() || state.get().revisionType() != expectedType
                    || !(state.get().entity() instanceof ProductAclEntryDAO permission)
                    || !completeAclState(permission, entry.getEntityId()) || !productId.equals(permission.getProductId())) {
                log.warn("Incomplete lifecycle ACL evidence for product {} and entry {}", productId, entry.getEntityId());
                return List.of();
            }
            permissions.add(permission);
        }
        return List.copyOf(permissions);
    }

    /**
     * Returns globally ordered history for multiple products.
     *
     * @param productIds products whose history is requested
     * @param limit      maximum number of operations to retrieve
     * @return operations ordered newest first
     */
    public List<UndoableOperationDAO> history(Collection<UUID> productIds, int limit) {
        return undoableOperationRepository.findByProductIdInOrderByCreatedDesc(productIds,
                org.springframework.data.domain.PageRequest.of(0, limit));
    }

    /**
     * Returns the named entities changed by an operation.
     *
     * @param operation recorded planning operation
     * @return entity type and name descriptions
     */
    public List<UndoRedoHistory.EntityChange> entityChanges(UndoableOperationDAO operation) {
        return operation.getEntries().stream()
                .map(this::entityChange)
                .toList();
    }

    /**
     * Records and persists a newly created planning entity.
     *
     * @param <T>     entity type
     * @param entity  entity to persist
     * @param summary user-visible operation description
     * @return the managed persisted entity
     */
    @Transactional
    public <T> T persist(T entity, String summary) {
        UUID                 productId      = resolveProductId(entity);
        UUID                 entityId       = entityId(entity);
        UndoableOperationDAO operation      = createOperation(productId, "CREATE", summary);
        int                  revisionNumber = enversPlanningStateService.currentRevisionNumber();
        try {
            prepareNew(entity, productId);
            entityManager.persist(entity);
            finishOperation(operation, revisionNumber, pendingEntries(entity, 0));
            return entity;
        } finally {
            AuditOperationContextHolder.clear();
        }
    }

    /**
     * Records and persists a batch of new planning entities as one product operation.
     *
     * @param <T>      entity type
     * @param entities entities to persist
     * @param summary  user-visible operation description
     * @return the persisted entities
     * @throws IllegalArgumentException when entities are empty or belong to different products
     */
    @Transactional
    public <T> List<T> persistBatch(List<T> entities, String summary) {
        if (entities.isEmpty()) {
            throw new IllegalArgumentException("Cannot record an empty planning batch");
        }
        UUID productId = resolveProductId(entities.getFirst());
        if (entities.stream().anyMatch(entity -> !productId.equals(resolveProductId(entity)))) {
            throw new IllegalArgumentException("A planning batch must belong to one product");
        }
        UndoableOperationDAO operation      = createOperation(productId, "CREATE", summary);
        int                  revisionNumber = enversPlanningStateService.currentRevisionNumber();
        List<PendingEntry>   entries        = new java.util.ArrayList<>();
        try {
            int restoreOrder = 0;
            for (T entity : entities) {
                prepareNew(entity, productId);
                entityManager.persist(entity);
                entries.addAll(pendingEntries(entity, restoreOrder++));
            }
            finishOperation(operation, revisionNumber, entries);
            return entities;
        } finally {
            AuditOperationContextHolder.clear();
        }
    }

    /**
     * Reapplies the latest undone operation for a product.
     *
     * @param productId product history to redo
     * @throws IllegalStateException when no redo operation is available
     */
    @Transactional
    public void redo(UUID productId) {
        lockProduct(productId);
        UndoableOperationDAO operation = undoableOperationRepository.findFirstByProductIdAndUndoneTrueOrderBySequenceNumberAsc(productId)
                .orElseThrow(() -> new IllegalStateException("No redo operation is available"));
        replayRedo(operation);
    }

    /**
     * Reapplies all consecutive undone operations through the selected operation.
     *
     * @param productId   product history to redo
     * @param operationId last operation to reapply
     * @throws IllegalArgumentException when the selected operation is not available to redo
     */
    @Transactional
    public void redoThrough(UUID productId, UUID operationId) {
        lockProduct(productId);
        List<UndoableOperationDAO> operations = undoableOperationRepository.findByProductIdOrderBySequenceNumberDesc(productId).stream()
                .filter(UndoableOperationDAO::isUndone)
                .sorted(Comparator.comparingLong(UndoableOperationDAO::getSequenceNumber))
                .toList();
        int targetIndex = indexOfOperation(operations, operationId);
        for (int index = 0; index <= targetIndex; index++) {
            replayRedo(operations.get(index));
        }
    }

    /**
     * Records and persists an update to an existing planning entity. A task can also move between the global backlog and
     * a sprint of a product. It gets a new number then, and the move belongs to the history of the product.
     *
     * @param <T>     entity type
     * @param entity  detached entity containing the replacement state
     * @param summary user-visible operation description
     * @return the managed replacement entity
     * @throws IllegalArgumentException when the entity does not exist or moves to another product
     */
    @Transactional
    public <T> T update(T entity, String summary) {
        UUID   entityId = entityId(entity);
        Object existing = entityManager.find(entity.getClass(), entityId);
        if (existing == null) {
            throw new IllegalArgumentException("Planning entity does not exist: " + entityId);
        }

        UUID    oldProductId = resolveProductId(existing);
        UUID    newProductId = resolveProductId(entity);
        boolean moved        = !oldProductId.equals(newProductId);
        UUID    productId    = oldProductId;
        if (moved) {
            UUID backlogProductId = backlogProductId();
            if (!(entity instanceof TaskDAO) || !oldProductId.equals(backlogProductId) && !newProductId.equals(backlogProductId)) {
                throw new IllegalArgumentException("Moving planning data between products is not supported");
            }
            productId = newProductId.equals(backlogProductId) ? oldProductId : newProductId;
        }
        UndoableOperationDAO operation      = createOperation(productId, "UPDATE", summary);
        int                  revisionNumber = enversPlanningStateService.currentRevisionNumber();
        try {
            prepareUpdate(existing, entity);
            if (moved) {
                taskKeyService.assignNumber((TaskDAO) entity, newProductId);
            }
            T                  merged  = entityManager.merge(entity);
            List<PendingEntry> entries = pendingEntries(existing, 0);
            addTaskRelationEntries(entries, entity, 0);
            finishOperation(operation, revisionNumber, entries);
            return merged;
        } finally {
            AuditOperationContextHolder.clear();
        }
    }

    /**
     * Records and persists a batch of updates as one product operation.
     *
     * @param <T>      entity type
     * @param entities detached replacement entities
     * @param summary  user-visible operation description
     * @return the managed replacement entities
     * @throws IllegalArgumentException when an entity does not exist or belongs to another product
     */
    @Transactional
    public <T> List<T> updateBatch(List<T> entities, String summary) {
        if (entities.isEmpty()) {
            throw new IllegalArgumentException("Cannot record an empty planning batch");
        }
        Object firstExisting = entityManager.find(entities.getFirst().getClass(), entityId(entities.getFirst()));
        if (firstExisting == null) {
            throw new IllegalArgumentException("Planning entity does not exist: " + entityId(entities.getFirst()));
        }
        UUID                 productId      = resolveProductId(firstExisting);
        UndoableOperationDAO operation      = createOperation(productId, "BATCH_UPDATE", summary);
        int                  revisionNumber = enversPlanningStateService.currentRevisionNumber();
        List<T>              merged         = new java.util.ArrayList<>(entities.size());
        List<PendingEntry>   entries        = new java.util.ArrayList<>(entities.size());
        try {
            int restoreOrder = 0;
            for (T entity : entities) {
                Object existing = entityManager.find(entity.getClass(), entityId(entity));
                if (existing == null || !productId.equals(resolveProductId(existing))
                        || !productId.equals(resolveProductId(entity))) {
                    throw new IllegalArgumentException("A planning batch must update existing entities of one product");
                }
                entries.addAll(pendingEntries(existing, restoreOrder));
                addTaskRelationEntries(entries, entity, restoreOrder++);
                prepareUpdate(existing, entity);
                merged.add(entityManager.merge(entity));
            }
            finishOperation(operation, revisionNumber, entries);
            return merged;
        } finally {
            AuditOperationContextHolder.clear();
        }
    }

    /**
     * Records a change of a sprint together with its tasks as one operation, for example when it is closed.
     *
     * @param sprint  managed sprint
     * @param changed managed tasks that the change modifies
     * @param created new tasks. Without a number they get the next one of their product
     * @param removed managed tasks to delete
     * @param summary user-visible operation description
     * @param change  modifies the sprint and the tasks
     */
    @Transactional
    void changeSprint(SprintDAO sprint, Collection<TaskDAO> changed, Collection<TaskDAO> created, Collection<TaskDAO> removed,
                      String summary, Runnable change) {
        UndoableOperationDAO operation      = createOperation(resolveProductId(sprint), "UPDATE", summary);
        int                  revisionNumber = enversPlanningStateService.currentRevisionNumber();
        try {
            int                order   = 0;
            List<PendingEntry> entries = new ArrayList<>(pendingEntries(sprint, order++));
            for (TaskDAO task : changed) {
                entries.addAll(pendingEntries(task, order++));
            }
            for (TaskDAO task : removed) {
                entries.addAll(pendingEntries(task, order++));
            }
            change.run();
            for (TaskDAO task : changed) {
                addTaskRelationEntries(entries, task, order);
            }
            for (TaskDAO task : created) {
                if (task.getTaskNumber() == null) {
                    taskKeyService.assignNumber(task, resolveProductId(task));
                }
                task.setAddedAfterStart(isRunning(task.getSprintId()));
                entityManager.persist(task);
                entries.addAll(pendingEntries(task, order++));
            }
            removed.forEach(entityManager::remove);
            finishOperation(operation, revisionNumber, entries);
        } finally {
            AuditOperationContextHolder.clear();
        }
    }

    /**
     * Records an in-place mutation of an existing entity.
     *
     * @param <T>        entity type
     * @param entityType entity class
     * @param id         entity ID
     * @param summary    user-visible operation description
     * @param mutation   mutation to apply to the managed entity
     * @throws IllegalArgumentException when the entity does not exist
     */
    @Transactional
    public <T> void update(Class<T> entityType, UUID id, String summary, Consumer<T> mutation) {
        T entity = entityManager.find(entityType, id);
        if (entity == null) {
            throw new IllegalArgumentException("Planning entity does not exist: " + id);
        }
        UndoableOperationDAO operation      = createOperation(resolveProductId(entity), "UPDATE", summary);
        int                  revisionNumber = enversPlanningStateService.currentRevisionNumber();
        try {
            List<PendingEntry> entries = pendingEntries(entity, 0);
            mutation.accept(entity);
            addTaskRelationEntries(entries, entity, 0);
            finishOperation(operation, revisionNumber, entries);
        } finally {
            AuditOperationContextHolder.clear();
        }
    }

    /**
     * Reverts the latest applied operation for a product.
     *
     * @param productId product history to undo
     * @throws IllegalStateException when no undo operation is available
     */
    @Transactional
    public void undo(UUID productId) {
        lockProduct(productId);
        UndoableOperationDAO operation = undoableOperationRepository.findFirstByProductIdAndUndoneFalseOrderBySequenceNumberDesc(productId)
                .orElseThrow(() -> new IllegalStateException("No undo operation is available"));
        replayUndo(operation);
    }

    /**
     * Reverts all consecutive applied operations through the selected operation.
     *
     * @param productId   product history to undo
     * @param operationId oldest operation to revert
     * @throws IllegalArgumentException when the selected operation is not available to undo
     */
    @Transactional
    public void undoThrough(UUID productId, UUID operationId) {
        lockProduct(productId);
        List<UndoableOperationDAO> operations = undoableOperationRepository.findByProductIdOrderBySequenceNumberDesc(productId).stream()
                .filter(operation -> !operation.isUndone())
                .toList();
        int targetIndex = indexOfOperation(operations, operationId);
        for (int index = 0; index <= targetIndex; index++) {
            replayUndo(operations.get(index));
        }
    }

    /**
     * Lists all operations that would be replayed by undoing or redoing through the selected operation.
     *
     * @param productId   product history to inspect
     * @param operationId selected operation
     * @param undo        {@code true} for undo preview, {@code false} for redo preview
     * @return operations in the replay range
     */
    public List<UndoableOperationDAO> replayPreview(UUID productId, UUID operationId, boolean undo) {
        List<UndoableOperationDAO> operations = undoableOperationRepository.findByProductIdOrderBySequenceNumberDesc(productId).stream()
                .filter(operation -> undo != operation.isUndone())
                .toList();
        int targetIndex = indexOfOperation(operations, operationId);
        return undo ? operations.subList(0, targetIndex + 1) : operations.subList(targetIndex, operations.size());
    }

    /**
     * The server gives the parts of the task keys, whatever a client sends.
     */
    private void prepareNew(Object entity, UUID productId) {
        if (entity instanceof TaskDAO task) {
            taskKeyService.assignNumber(task, productId);
            task.setMovedTo(null);
            task.setAddedAfterStart(isRunning(task.getSprintId()));
        } else if (entity instanceof ProductDAO product) {
            taskKeyService.reservePrefix(product, null);
        }
    }

    private void prepareUpdate(Object existing, Object entity) {
        if (entity instanceof TaskDAO task) {
            TaskDAO old = (TaskDAO) existing;
            boolean stays = old.getSprintId().equals(task.getSprintId());
            if (!stays && old.getMovedTo() != null) {
                throw new IllegalArgumentException("The rest of the task '" + old.getName() + "' is already in another sprint");
            }
            task.setTaskNumber(old.getTaskNumber());
            task.setMovedTo(old.getMovedTo());
            task.setAddedAfterStart(stays ? old.isAddedAfterStart() : isRunning(task.getSprintId()));
        } else if (entity instanceof ProductDAO product) {
            taskKeyService.reservePrefix(product, ((ProductDAO) existing).getTaskPrefix());
        }
    }

    /** Tasks that are added to a running sprint are counted in its result. */
    private boolean isRunning(UUID sprintId) {
        return sprintRepository.findById(sprintId).filter(sprint -> sprint.getStatus() == Status.STARTED && sprint.getStart() != null
                && !sprint.getStart().isAfter(ParameterOptions.getLocalNow())).isPresent();
    }

    /**
     * The product of the global backlog.
     *
     * @return its identifier, or null if there is no backlog
     */
    private UUID backlogProductId() {
        SprintDAO backlog = sprintRepository.findByName(DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME);
        return backlog == null ? null : resolveProductId(backlog);
    }

    /**
     * The history of one product must not change a task that now belongs to another one, for example undo the creation of
     * a backlog task that is already in a sprint.
     */
    private void requireTasksOfProduct(UndoableOperationDAO operation) {
        UUID productId = operation.getProductId();
        for (UndoableOperationEntryDAO entry : operation.getEntries()) {
            TaskDAO task = entry.getEntityType().equals(TaskDAO.class.getName())
                    ? entityManager.find(TaskDAO.class, entry.getEntityId()) : null;
            if (task != null) {
                UUID current = resolveProductId(task);
                if (!productId.equals(current) && !current.equals(backlogProductId())) {
                    throw new IllegalStateException("The task '" + task.getName() + "' was moved to another product");
                }
            }
        }
    }

    private void replayRedo(UndoableOperationDAO operation) {
        logOperation("Redoing", operation);
        requireTasksOfProduct(operation);
        try {
            beginReplay(operation);
            operation.getEntries().stream()
                    .sorted(Comparator.comparingInt(UndoableOperationEntryDAO::getRevisionNumber)
                            .thenComparingInt(UndoableOperationEntryDAO::getRestoreOrder))
                    .forEach(this::restoreAtRevision);
            operation.setUndone(false);
            entityManager.flush();
            invalidateAclCache(operation);
        } finally {
            AuditOperationContextHolder.clear();
        }
    }

    private void replayUndo(UndoableOperationDAO operation) {
        logOperation("Undoing", operation);
        requireTasksOfProduct(operation);
        try {
            beginReplay(operation);
            operation.getEntries().stream()
                    .sorted(Comparator.<UndoableOperationEntryDAO>comparingInt(UndoableOperationEntryDAO::getRevisionNumber)
                            .reversed()
                            .thenComparing(Comparator.comparingInt(UndoableOperationEntryDAO::getRestoreOrder).reversed()))
                    .forEach(this::restoreBeforeRevision);
            operation.setUndone(true);
            entityManager.flush();
            invalidateAclCache(operation);
        } finally {
            AuditOperationContextHolder.clear();
        }
    }

    private void beginReplay(UndoableOperationDAO operation) {
        AuditOperationContextHolder.setReplayOperationId(operation.getId());
        // Envers creates the revision at transaction completion unless it is reserved while replay is active.
        enversPlanningStateService.currentRevisionNumber();
    }

    private int indexOfOperation(List<UndoableOperationDAO> operations, UUID operationId) {
        for (int index = 0; index < operations.size(); index++) {
            if (operations.get(index).getId().equals(operationId)) {
                return index;
            }
        }
        throw new IllegalArgumentException("Planning operation is not available for replay: " + operationId);
    }

    private void finishOperation(UndoableOperationDAO operation, int revisionNumber, List<PendingEntry> pendingEntries) {
        entityManager.flush();
        pendingEntries.stream()
                .forEach(entry -> addEntry(operation, entry, revisionNumber));
        entityManager.flush();
        if (pendingEntries.stream().anyMatch(entry -> entry.entityType() == ProductAclEntryDAO.class)) {
            invalidateAclCacheAfterCommit();
        }
    }

    private void invalidateAclCache(UndoableOperationDAO operation) {
        if (operation.getEntries().stream().anyMatch(entry -> entry.getEntityType().equals(ProductAclEntryDAO.class.getName()))) {
            invalidateAclCacheAfterCommit();
        }
    }

    private void invalidateAclCacheAfterCommit() {
        Cache cache = cacheManager.getCache("productAcl");
        if (cache == null) {
            throw new IllegalStateException("Product ACL cache is unavailable");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /**
             * Invalidates permission reads after the enclosing transaction commits.
             */
            @Override
            public void afterCommit() {
                cache.clear();
            }
        });
    }

    private void addEntry(UndoableOperationDAO operation, PendingEntry pendingEntry, int revisionNumber) {
        UndoableOperationEntryDAO entry = new UndoableOperationEntryDAO();
        entry.setEntityType(pendingEntry.entityType().getName());
        entry.setEntityId(pendingEntry.entityId());
        entry.setRevisionNumber(revisionNumber);
        entry.setRestoreOrder(pendingEntry.restoreOrder());
        operation.addEntry(entry);
    }

    private List<PendingEntry> pendingEntries(Object entity, int restoreOrder) {
        List<PendingEntry> entries = new java.util.ArrayList<>();
        entries.add(new PendingEntry(entity.getClass(), entityId(entity), restoreOrder));
        addTaskRelationEntries(entries, entity, restoreOrder);
        return entries;
    }

    private void addTaskRelationEntries(List<PendingEntry> entries, Object entity, int restoreOrder) {
        if (!(entity instanceof TaskDAO task)) {
            return;
        }
        task.getPredecessors().forEach(relation -> {
            boolean present = entries.stream()
                    .anyMatch(entry -> entry.entityType() == RelationDAO.class && entry.entityId().equals(relation.getId()));
            if (!present) {
                entries.add(new PendingEntry(RelationDAO.class, relation.getId(), restoreOrder));
            }
        });
    }

    private UndoRedoHistory.EntityChange entityChange(UndoableOperationEntryDAO entry) {
        Class<?> entityType = entityType(entry.getEntityType());
        Optional<EnversPlanningStateService.HistoricalState> exactState = enversPlanningStateService
                .findAtRevision(entityType, entry.getEntityId(), entry.getRevisionNumber());
        Optional<EnversPlanningStateService.HistoricalState> previousState = enversPlanningStateService
                .findBeforeRevision(entityType, entry.getEntityId(), entry.getRevisionNumber());
        EnversPlanningStateService.HistoricalState state = exactState.orElse(null);
        Object displayState = state != null && state.revisionType() == RevisionType.DEL
                ? previousState.map(EnversPlanningStateService.HistoricalState::entity).orElse(null)
                : state == null ? previousState.map(EnversPlanningStateService.HistoricalState::entity).orElse(null) : state.entity();
        if (entityType == ProductAclEntryDAO.class && state != null) {
            displayState = state.entity();
        }
        UndoRedoHistory.EntityChange change = new UndoRedoHistory.EntityChange();
        change.setAction(state == null ? "Updated" : action(state.revisionType()));
        change.setEntityType(entityType.getSimpleName().replace("DAO", ""));
        change.setFieldChanges(fieldChanges(previousState.map(EnversPlanningStateService.HistoricalState::entity).orElse(null),
                state == null ? null : state.entity(), state == null ? null : state.revisionType()));
        if (displayState == null) {
            change.setDisplayName(entry.getEntityId().toString());
            return change;
        }
        if (displayState instanceof ProductAclEntryDAO permission) {
            change.setDisplayName(aclDisplayName(permission));
            return change;
        }
        try {
            Map<?, ?> values = values(displayState);
            if (displayState instanceof WorklogDAO) {
                change.setDisplayName(worklogDisplayName(values, entry.getEntityId()));
            } else {
                Object name = values.get("name");
                change.setDisplayName(name == null ? entry.getEntityId().toString() : name.toString());
            }
        } catch (JacksonException exception) {
            log.warn("Could not read the historical name for {} {}", entityType.getSimpleName(), entry.getEntityId(), exception);
            change.setDisplayName(entry.getEntityId().toString());
        }
        return change;
    }

    private String action(RevisionType revisionType) {
        return switch (revisionType) {
            case ADD -> "Created";
            case DEL -> "Deleted";
            case MOD -> "Updated";
        };
    }

    private String aclDisplayName(ProductAclEntryDAO permission) {
        if (permission.getUserId() != null) {
            return "User " + userRepository.findById(permission.getUserId())
                    .map(user -> user.getName()).orElse(permission.getUserId().toString());
        }
        if (permission.getGroupId() != null) {
            return "Group " + userGroupRepository.findById(permission.getGroupId())
                    .map(group -> group.getName()).orElse(permission.getGroupId().toString());
        }
        return "Incomplete ACL " + permission.getId();
    }

    private List<String> fieldChanges(Object before, Object after, RevisionType revisionType) {
        if (revisionType != RevisionType.MOD || before == null || after == null) {
            return List.of();
        }
        try {
            return HistoricalFieldChanges.between(values(before), values(after));
        } catch (JacksonException exception) {
            log.warn("Could not calculate field changes from Envers state", exception);
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> values(Object entity) throws JacksonException {
        if (entity instanceof TaskDAO task) {
            TaskDAO taskWithoutPredecessors = new TaskDAO();
            BeanUtils.copyProperties(task, taskWithoutPredecessors, "predecessors", "key", "taskNumber", "movedTo", "addedAfterStart");
            entity = taskWithoutPredecessors;
        }
        return objectMapper.readValue(objectMapper.writeValueAsString(entity), Map.class);
    }

    private String worklogDisplayName(Map<?, ?> values, UUID entityId) {
        Object start     = values.get("start");
        Object timeSpent = values.get("timeSpent");
        if (!(start instanceof String startValue) || !(timeSpent instanceof String timeSpentValue)) {
            return entityId.toString();
        }
        try {
            LocalDateTime startTime = LocalDateTime.parse(startValue);
            return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").format(startTime) + " - "
                    + DateUtil.createDurationString(java.time.Duration.parse(timeSpentValue), false, true, false);
        } catch (RuntimeException exception) {
            log.warn("Could not format historical worklog {}", entityId, exception);
            return entityId.toString();
        }
    }

    private void logOperation(String action, UndoableOperationDAO operation) {
        log.info("{} operation {} by {}: {}", action, operation.getId(), operation.getActor(), operation.getSummary());
        operation.getEntries().forEach(entry -> {
            UndoRedoHistory.EntityChange change = entityChange(entry);
            log.info("{} {} {} ({})", action, change.getEntityType(), change.getDisplayName(), entry.getEntityId());
        });
    }

    private void restoreAtRevision(UndoableOperationEntryDAO entry) {
        if (entry.getEntityType().equals(ProductAclEntryDAO.class.getName())) {
            EnversPlanningStateService.HistoricalState state = requiredAclState(entry);
            if (state.revisionType() == RevisionType.DEL) {
                remove(entry);
            } else {
                restoreAcl(entry, state);
            }
            return;
        }
        enversPlanningStateService.findAtRevision(entityType(entry.getEntityType()), entry.getEntityId(), entry.getRevisionNumber())
                .ifPresent(state -> restore(entry, state, entry.getRevisionNumber()));
    }

    private void restoreBeforeRevision(UndoableOperationEntryDAO entry) {
        if (entry.getEntityType().equals(ProductAclEntryDAO.class.getName())) {
            EnversPlanningStateService.HistoricalState source = requiredAclState(entry);
            switch (source.revisionType()) {
                case ADD -> remove(entry);
                case DEL -> restoreAcl(entry, source);
                case MOD -> restoreAcl(entry, enversPlanningStateService
                        .findBeforeRevision(ProductAclEntryDAO.class, entry.getEntityId(), entry.getRevisionNumber())
                        .orElseThrow(() -> new IllegalStateException("Missing preceding ACL state: " + entry.getEntityId())));
            }
            return;
        }
        if (enversPlanningStateService.findAtRevision(entityType(entry.getEntityType()), entry.getEntityId(),
                entry.getRevisionNumber()).isEmpty()) {
            return;
        }
        Optional<EnversPlanningStateService.HistoricalState> state = enversPlanningStateService
                .findBeforeRevision(entityType(entry.getEntityType()), entry.getEntityId(), entry.getRevisionNumber());
        if (state.isEmpty()) {
            remove(entry);
            return;
        }
        restore(entry, state.get(), entry.getRevisionNumber() - 1);
    }

    private EnversPlanningStateService.HistoricalState requiredAclState(UndoableOperationEntryDAO entry) {
        EnversPlanningStateService.HistoricalState state = enversPlanningStateService
                .findAtRevision(ProductAclEntryDAO.class, entry.getEntityId(), entry.getRevisionNumber())
                .orElseThrow(() -> new IllegalStateException("Missing ACL source revision: " + entry.getEntityId()));
        if (!(state.entity() instanceof ProductAclEntryDAO permission) || !completeAclState(permission, entry.getEntityId())
                || !entry.getOperation().getProductId().equals(permission.getProductId())) {
            throw new IllegalStateException("Incomplete ACL source state: " + entry.getEntityId());
        }
        return state;
    }

    private boolean completeAclState(ProductAclEntryDAO permission, UUID id) {
        return id.equals(permission.getId()) && permission.getProductId() != null
                && (permission.getUserId() == null) != (permission.getGroupId() == null)
                && permission.getCreated() != null && permission.getUpdated() != null;
    }

    private void restoreAcl(UndoableOperationEntryDAO entry, EnversPlanningStateService.HistoricalState state) {
        if (!(state.entity() instanceof ProductAclEntryDAO permission) || !completeAclState(permission, entry.getEntityId())
                || !entry.getOperation().getProductId().equals(permission.getProductId())) {
            throw new IllegalStateException("Incomplete ACL source state: " + entry.getEntityId());
        }
        // Flush revocations before inserts occupying the same unique permission slot.
        entityManager.flush();
        ProductAclEntryDAO current = entityManager.find(ProductAclEntryDAO.class, entry.getEntityId());
        if (current == null) {
            ProductAclEntryDAO restored = new ProductAclEntryDAO();
            BeanUtils.copyProperties(permission, restored);
            entityManager.persist(restored);
        } else {
            BeanUtils.copyProperties(permission, current);
        }
    }

    private void restore(UndoableOperationEntryDAO entry, EnversPlanningStateService.HistoricalState state,
                         int relationRevisionNumber) {
        if (state.revisionType() == RevisionType.DEL) {
            remove(entry);
            return;
        }
        Object restored = state.entity();
        if (restored == null) {
            throw new IllegalStateException("Planning-history revision has no restorable state: " + entry.getRevisionNumber());
        }
        Class<?> entityType = entityType(entry.getEntityType());
        revive(entityType, entry.getEntityId());
        if (restored instanceof TaskDAO task) {
            restoreTask(entry, task, relationRevisionNumber);
            return;
        }
        if (restored instanceof ProductDAO product && product.getTaskPrefix() == null) {
            // Written before products had a prefix
            product.setTaskPrefix(entityManager.find(ProductDAO.class, entry.getEntityId()).getTaskPrefix());
        }
        entityManager.merge(restored);
    }

    private void restoreTask(UndoableOperationEntryDAO entry, TaskDAO historicalTask, int revisionNumber) {
        TaskDAO currentTask = entityManager.find(TaskDAO.class, entry.getEntityId());
        if (currentTask == null) {
            throw new IllegalStateException("Planning-history task is unavailable: " + entry.getEntityId());
        }
        if (!currentTask.getSprintId().equals(historicalTask.getSprintId())) {
            UUID restoredProductId = resolveProductId(historicalTask);
            if (!restoredProductId.equals(resolveProductId(currentTask))) {
                // Back to the product in which the task had this number. A number is never given to another task.
                if (historicalTask.getTaskNumber() != null) {
                    currentTask.setTaskNumber(historicalTask.getTaskNumber());
                } else {
                    taskKeyService.assignNumber(currentTask, restoredProductId);
                }
            }
        }
        BeanUtils.copyProperties(historicalTask, currentTask, "predecessors", "key", "taskNumber");
        boolean predecessorMembershipChanged = enversPlanningStateService
                .hasTaskPredecessorChangeAtRevision(entry.getEntityId(), entry.getRevisionNumber());
        if (predecessorMembershipChanged) {
            restoreTaskPredecessors(entry, currentTask, revisionNumber);
        } else {
            restorePredecessorFields(entry, currentTask, revisionNumber);
        }
    }

    private void restoreTaskPredecessors(UndoableOperationEntryDAO entry, TaskDAO currentTask, int revisionNumber) {
        List<EnversPlanningStateService.HistoricalState> predecessorStates = enversPlanningStateService
                .taskPredecessorIdsAtRevision(entry.getEntityId(), revisionNumber).stream()
                .map(relationId -> enversPlanningStateService.findAtOrBeforeRevision(RelationDAO.class, relationId, revisionNumber))
                .flatMap(Optional::stream)
                .filter(state -> state.revisionType() != RevisionType.DEL)
                .toList();
        List<RelationDAO> currentPredecessors = new java.util.ArrayList<>(currentTask.getPredecessors());
        currentTask.getPredecessors().clear();
        entityManager.flush();
        currentPredecessors.forEach(entityManager::detach);
        for (EnversPlanningStateService.HistoricalState predecessorState : predecessorStates) {
            RelationDAO predecessor = (RelationDAO) predecessorState.entity();
            revive(RelationDAO.class, predecessor.getId());
            currentTask.getPredecessors().add(entityManager.merge(predecessor));
        }
    }

    private void restorePredecessorFields(UndoableOperationEntryDAO entry, TaskDAO currentTask, int revisionNumber) {
        for (RelationDAO currentPredecessor : currentTask.getPredecessors()) {
            Optional<EnversPlanningStateService.HistoricalState> state = revisionNumber == entry.getRevisionNumber()
                    ? enversPlanningStateService.findAtOrBeforeRevision(RelationDAO.class, currentPredecessor.getId(), revisionNumber)
                    : enversPlanningStateService.findBeforeRevision(RelationDAO.class, currentPredecessor.getId(),
                    entry.getRevisionNumber());
            state.filter(historicalState -> historicalState.revisionType() != RevisionType.DEL)
                    .map(EnversPlanningStateService.HistoricalState::entity)
                    .map(RelationDAO.class::cast)
                    .ifPresent(historicalPredecessor -> BeanUtils.copyProperties(historicalPredecessor, currentPredecessor));
        }
    }

    private void remove(UndoableOperationEntryDAO entry) {
        Object existing = entityManager.find(entityType(entry.getEntityType()), entry.getEntityId());
        if (existing != null) {
            entityManager.remove(existing);
        }
    }

    private UndoableOperationDAO createOperation(UUID productId, String kind, String summary) {
        lockProduct(productId);
        UUID clientOperationId = AuditOperationContextHolder.getOperationId();
        if (clientOperationId != null) {
            UndoableOperationDAO existingOperation = undoableOperationRepository.findById(clientOperationId).orElse(null);
            if (existingOperation != null) {
                if (!productId.equals(existingOperation.getProductId())) {
                    joinProducts(existingOperation, productId);
                }
                AuditOperationContextHolder.setOperationId(existingOperation.getId());
                return existingOperation;
            }
        }
        removeUndoneOperations(productId);
        UndoableOperationDAO operation = new UndoableOperationDAO();
        if (clientOperationId != null) {
            operation.setId(clientOperationId);
        }
        operation.setProductId(productId);
        operation.setKind(kind);
        operation.setSummary(summary);
        operation.setActor(SecurityUtils.getUserEmail());
        operation.setCreated(ParameterOptions.getPersistenceNow());
        operation.setSequenceNumber(undoableOperationRepository.findMaxSequenceNumber(productId) + 1);
        entityManager.persist(operation);
        AuditOperationContextHolder.setOperationId(operation.getId());
        return operation;
    }

    /**
     * One operation belongs to one product. Only a move from or to the backlog also changes tasks of the backlog, it
     * belongs to the history of the other product.
     */
    private void joinProducts(UndoableOperationDAO operation, UUID productId) {
        UUID backlogProductId = backlogProductId();
        if (productId.equals(backlogProductId)) {
            return;
        }
        if (!operation.getProductId().equals(backlogProductId)) {
            throw new IllegalArgumentException("A planning operation cannot span products");
        }
        removeUndoneOperations(productId);
        long sequenceNumber = undoableOperationRepository.findMaxSequenceNumber(productId) + 1;
        operation.setProductId(productId);
        operation.setSequenceNumber(sequenceNumber);
    }

    private void removeUndoneOperations(UUID productId) {
        undoableOperationRepository.findByProductIdOrderBySequenceNumberDesc(productId).stream()
                .filter(UndoableOperationDAO::isUndone)
                .forEach(undoableOperationRepository::delete);
    }

    void lockProduct(UUID productId) {
        if (productRepository.existsById(productId)) {
            productRepository.findByIdForUpdate(productId)
                    .orElseThrow(() -> new IllegalArgumentException("Product does not exist: " + productId));
        }
    }

    UUID resolveProductId(Object entity) {
        if (entity instanceof ProductAclEntryDAO permission) {
            return permission.getProductId();
        }
        if (entity instanceof ProductDAO product) {
            return product.getId();
        }
        if (entity instanceof VersionDAO version) {
            return version.getProductId();
        }
        if (entity instanceof FeatureDAO feature) {
            return versionRepository.findById(feature.getVersionId())
                    .orElseThrow(() -> new IllegalArgumentException("Version does not exist: " + feature.getVersionId()))
                    .getProductId();
        }
        if (entity instanceof SprintDAO sprint) {
            return resolveProductId(featureRepository.findById(sprint.getFeatureId())
                    .orElseThrow(() -> new IllegalArgumentException("Feature does not exist: " + sprint.getFeatureId())));
        }
        if (entity instanceof TaskDAO task) {
            return resolveProductId(sprintRepository.findById(task.getSprintId())
                    .orElseThrow(() -> new IllegalArgumentException("Sprint does not exist: " + task.getSprintId())));
        }
        if (entity instanceof WorklogDAO worklog) {
            return resolveProductId(sprintRepository.findById(worklog.getSprintId())
                    .orElseThrow(() -> new IllegalArgumentException("Sprint does not exist: " + worklog.getSprintId())));
        }
        throw new IllegalArgumentException("Unsupported planning entity: " + entity.getClass().getName());
    }

    private UUID entityId(Object entity) {
        if (entity instanceof ProductAclEntryDAO permission) {
            return permission.getId();
        }
        if (entity instanceof ProductDAO product) {
            return product.getId();
        }
        if (entity instanceof VersionDAO version) {
            return version.getId();
        }
        if (entity instanceof FeatureDAO feature) {
            return feature.getId();
        }
        if (entity instanceof SprintDAO sprint) {
            return sprint.getId();
        }
        if (entity instanceof TaskDAO task) {
            return task.getId();
        }
        if (entity instanceof WorklogDAO worklog) {
            return worklog.getId();
        }
        if (entity instanceof RelationDAO relation) {
            return relation.getId();
        }
        throw new IllegalArgumentException("Unsupported planning entity: " + entity.getClass().getName());
    }

    private void revive(Class<?> entityType, UUID entityId) {
        entityManager.createNativeQuery("UPDATE " + tableName(entityType) + " SET deleted = false, deleted_at = NULL WHERE id = :id")
                .setParameter("id", entityId)
                .executeUpdate();
    }

    private void collectTaskTree(TaskDAO task, List<TaskDAO> tasks) {
        tasks.add(task);
        taskRepository.findByParentTaskId(task.getId()).forEach(child -> collectTaskTree(child, tasks));
    }

    private void collectPlanningTree(Object root, List<Object> entities) {
        entities.add(root);
        if (root instanceof ProductDAO product) {
            entities.addAll(productAclEntryRepository.findByProductId(product.getId()));
            versionRepository.findByProductId(product.getId())
                    .forEach(version -> collectPlanningTree(version, entities));
        } else if (root instanceof VersionDAO version) {
            featureRepository.findByVersionId(version.getId())
                    .forEach(feature -> collectPlanningTree(feature, entities));
        } else if (root instanceof FeatureDAO feature) {
            sprintRepository.findByFeatureId(feature.getId())
                    .forEach(sprint -> collectPlanningTree(sprint, entities));
        } else if (root instanceof SprintDAO sprint) {
            java.util.Set<UUID> childTaskIds = taskRepository.findBySprintId(sprint.getId()).stream()
                    .map(TaskDAO::getParentTaskId)
                    .filter(java.util.Objects::nonNull)
                    .collect(java.util.stream.Collectors.toSet());
            taskRepository.findBySprintId(sprint.getId()).stream()
                    .filter(task -> !childTaskIds.contains(task.getId()))
                    .forEach(task -> collectTaskTreeAsObjects(task, entities));
            entities.addAll(worklogRepository.findBySprintId(sprint.getId()));
        } else {
            throw new IllegalArgumentException("Unsupported planning tree root: " + root.getClass().getName());
        }
    }

    private void collectTaskTreeAsObjects(TaskDAO task, List<Object> entities) {
        entities.add(task);
        taskRepository.findByParentTaskId(task.getId()).forEach(child -> collectTaskTreeAsObjects(child, entities));
    }

    private Class<?> entityType(String entityType) {
        return switch (entityType) {
            case "de.bushnaq.abdalla.kassandra.dao.ProductAclEntryDAO" -> ProductAclEntryDAO.class;
            case "de.bushnaq.abdalla.kassandra.dao.ProductDAO" -> ProductDAO.class;
            case "de.bushnaq.abdalla.kassandra.dao.VersionDAO" -> VersionDAO.class;
            case "de.bushnaq.abdalla.kassandra.dao.FeatureDAO" -> FeatureDAO.class;
            case "de.bushnaq.abdalla.kassandra.dao.SprintDAO" -> SprintDAO.class;
            case "de.bushnaq.abdalla.kassandra.dao.TaskDAO" -> TaskDAO.class;
            case "de.bushnaq.abdalla.kassandra.dao.WorklogDAO" -> WorklogDAO.class;
            case "de.bushnaq.abdalla.kassandra.dao.RelationDAO" -> RelationDAO.class;
            default -> throw new IllegalArgumentException("Unsupported planning entity type: " + entityType);
        };
    }

    private String tableName(Class<?> entityType) {
        if (entityType == ProductDAO.class) {
            return "products";
        }
        if (entityType == VersionDAO.class) {
            return "versions";
        }
        if (entityType == FeatureDAO.class) {
            return "features";
        }
        if (entityType == SprintDAO.class) {
            return "sprints";
        }
        if (entityType == TaskDAO.class) {
            return "tasks";
        }
        if (entityType == WorklogDAO.class) {
            return "worklogs";
        }
        if (entityType == RelationDAO.class) {
            return "relations";
        }
        throw new IllegalArgumentException("Unsupported planning entity: " + entityType.getName());
    }

    private record PendingEntry(Class<?> entityType, UUID entityId, int restoreOrder) {
    }
}
