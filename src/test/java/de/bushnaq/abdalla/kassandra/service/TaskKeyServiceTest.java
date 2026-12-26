/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.service;

import de.bushnaq.abdalla.kassandra.audit.AuditOperationContextHolder;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dao.*;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.repository.*;
import de.bushnaq.abdalla.kassandra.rest.exception.UniqueConstraintViolationException;
import de.bushnaq.abdalla.kassandra.util.BackendPlanningDataGenerator;
import de.bushnaq.abdalla.kassandra.util.BackendPlanningDataGenerator.PlanningData;
import de.bushnaq.abdalla.kassandra.util.AbstractTestUtil;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests that every task has one key that never changes and is never used twice.
 */
@Tag("UnitTest")
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
@WithMockUser(username = "key-user", roles = "ADMIN")
public class TaskKeyServiceTest extends AbstractTestUtil {
    @Autowired
    private FeatureRepository     featureRepository;
    @Autowired
    private JdbcTemplate          jdbcTemplate;
    @Autowired
    private PlanningChangeService planningChangeService;
    @Autowired
    private ProductRepository     productRepository;
    @Autowired
    private SprintRepository      sprintRepository;
    @Autowired
    private TaskKeyService        taskKeyService;
    @Autowired
    private TaskRepository        taskRepository;
    @Autowired
    private VersionRepository     versionRepository;

    private PlanningData createData() {
        return new BackendPlanningDataGenerator(planningChangeService).createPlanningData();
    }

    /**
     * Finds or creates the global backlog. It belongs to the product "Default".
     */
    private SprintDAO backlog() {
        SprintDAO backlog = sprintRepository.findByName(DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME);
        if (backlog != null) {
            return backlog;
        }
        ProductDAO product = new ProductDAO();
        product.setName(DefaultEntitiesInitializer.DEFAULT_NAME);
        planningChangeService.persist(product, "Created product");
        VersionDAO version = new VersionDAO();
        version.setProductId(product.getId());
        version.setName(DefaultEntitiesInitializer.DEFAULT_NAME);
        planningChangeService.persist(version, "Created version");
        FeatureDAO feature = new FeatureDAO();
        feature.setVersionId(version.getId());
        feature.setName(DefaultEntitiesInitializer.DEFAULT_NAME);
        planningChangeService.persist(feature, "Created feature");
        SprintDAO sprint = new SprintDAO();
        sprint.setFeatureId(feature.getId());
        sprint.setName(DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME);
        sprint.setStatus(Status.CREATED);
        return planningChangeService.persist(sprint, "Created sprint");
    }

    private UUID productOf(SprintDAO sprint) {
        return versionRepository.findById(featureRepository.findById(sprint.getFeatureId()).orElseThrow().getVersionId())
                .orElseThrow().getProductId();
    }

    private void move(UUID taskId, SprintDAO target) {
        TaskDAO task = taskRepository.findById(taskId).orElseThrow();
        task.setSprintId(target.getId());
        planningChangeService.update(task, "Moved task");
    }

    @Test
    public void moveFromTheBacklogGivesANewNumberAndCanBeUndone() {
        PlanningData data             = createData();
        SprintDAO    backlog          = backlog();
        UUID         backlogProductId = productOf(backlog);
        TaskDAO      idea             = newTask(data, "Idea");
        idea.setSprintId(backlog.getId());
        planningChangeService.persist(idea, "Created task");
        String backlogKey = key(idea.getId());

        // The page saves a task of the backlog and the moved task as one step
        TaskDAO other = newTask(data, "Other idea");
        other.setSprintId(backlog.getId());
        planningChangeService.persist(other, "Created task");
        UUID operationId = UUID.randomUUID();
        AuditOperationContextHolder.setOperationId(operationId);
        TaskDAO changed = taskRepository.findById(other.getId()).orElseThrow();
        changed.setOrderId(3);
        planningChangeService.update(changed, "Moved task");
        AuditOperationContextHolder.setOperationId(operationId);
        move(idea.getId(), data.sprint());
        assertEquals("PRO-3", key(idea.getId()));
        assertEquals(operationId, planningChangeService.history(data.product().getId()).getFirst().getId());
        assertNotEquals(operationId, planningChangeService.history(backlogProductId).getFirst().getId());

        // The backlog cannot take back a task that is in a sprint now
        planningChangeService.undo(backlogProductId);
        assertThrows(IllegalStateException.class, () -> planningChangeService.undo(backlogProductId));

        planningChangeService.undo(data.product().getId());
        assertEquals(backlogKey, key(idea.getId()));
        assertEquals(backlog.getId(), taskRepository.findById(idea.getId()).orElseThrow().getSprintId());
        planningChangeService.redo(data.product().getId());
        assertEquals("PRO-3", key(idea.getId()));

        move(idea.getId(), backlog);
        assertNotEquals("PRO-3", key(idea.getId()));
        assertEquals("Moved task", planningChangeService.history(data.product().getId()).getFirst().getSummary());
        planningChangeService.undo(data.product().getId());
        assertEquals("PRO-3", key(idea.getId()));
    }

    @Test
    public void taskCannotMoveBetweenTwoProducts() {
        PlanningData data  = createData();
        ProductDAO   other = new ProductDAO();
        other.setName("Other");
        planningChangeService.persist(other, "Created product");
        VersionDAO version = new VersionDAO();
        version.setProductId(other.getId());
        version.setName("1.0");
        planningChangeService.persist(version, "Created version");
        FeatureDAO feature = new FeatureDAO();
        feature.setVersionId(version.getId());
        feature.setName("Feature");
        planningChangeService.persist(feature, "Created feature");
        SprintDAO sprint = new SprintDAO();
        sprint.setFeatureId(feature.getId());
        sprint.setName("Other sprint");
        sprint.setStatus(Status.CREATED);
        planningChangeService.persist(sprint, "Created sprint");
        assertThrows(IllegalArgumentException.class, () -> move(data.childTask().getId(), sprint));
        assertEquals("PRO-2", key(data.childTask().getId()));
    }

    private String key(UUID taskId) {
        return taskKeyService.fillKeys(List.of(taskRepository.findById(taskId).orElseThrow())).getFirst().getKey();
    }

    private TaskDAO newTask(PlanningData data, String name) {
        TaskDAO task = new TaskDAO();
        task.setSprintId(data.sprint().getId());
        task.setName(name);
        task.setProgress(0f);
        task.setTaskMode(data.task().getTaskMode());
        task.setOrderId(9);
        return task;
    }

    @Test
    public void clientCannotChangeTheNumber() {
        PlanningData data = createData();
        assertEquals("PRO-1", key(data.task().getId()));
        assertEquals("PRO-2", key(data.childTask().getId()));

        TaskDAO wrong = newTask(data, "Wrong number");
        wrong.setTaskNumber(1);
        planningChangeService.persist(wrong, "Created task");
        assertEquals("PRO-3", key(wrong.getId()));

        for (Integer number : new Integer[]{null, 77}) {
            TaskDAO changed = newTask(data, "Changed " + number);
            changed.setId(wrong.getId());
            changed.setTaskNumber(number);
            planningChangeService.update(changed, "Updated task");
            assertEquals("PRO-3", key(wrong.getId()));
            planningChangeService.updateBatch(List.of(changed), "Updated tasks");
            assertEquals("PRO-3", key(wrong.getId()));
        }
    }

    @Test
    public void numberIsNotUsedAgainAfterDeleteAndUndo() {
        PlanningData data      = createData();
        UUID         productId = data.product().getId();
        TaskDAO      third     = planningChangeService.persist(newTask(data, "Third"), "Created task");
        planningChangeService.undo(productId);
        assertTrue(taskRepository.findById(third.getId()).isEmpty());
        planningChangeService.redo(productId);
        assertEquals("PRO-3", key(third.getId()));

        planningChangeService.deleteTaskTree(third.getId(), "Deleted task");
        TaskDAO fourth = planningChangeService.persist(newTask(data, "Fourth"), "Created task");
        assertEquals("PRO-4", key(fourth.getId()));
        planningChangeService.undo(productId);
        planningChangeService.undo(productId);
        assertEquals("PRO-3", key(third.getId()));
        TaskDAO fifth = planningChangeService.persist(newTask(data, "Fifth"), "Created task");
        assertEquals("PRO-5", key(fifth.getId()));
    }

    @Test
    public void prefixBelongsToOneProductForever() {
        PlanningData data    = createData();
        ProductDAO   product = productRepository.findById(data.product().getId()).orElseThrow();
        product.setTaskPrefix(" new ");
        planningChangeService.update(product, "Updated product");
        assertEquals("NEW-1", key(data.task().getId()));

        for (String used : List.of("NEW", "PRO")) {
            ProductDAO other = new ProductDAO();
            other.setName("Other " + used);
            other.setTaskPrefix(used);
            assertThrows(UniqueConstraintViolationException.class, () -> planningChangeService.persist(other, "Created product"));
        }
        ProductDAO wrong = new ProductDAO();
        wrong.setName("Wrong");
        wrong.setTaskPrefix("A1");
        assertThrows(IllegalArgumentException.class, () -> planningChangeService.persist(wrong, "Created product"));

        // A client that does not know the prefix must not remove it
        product.setTaskPrefix(null);
        planningChangeService.update(product, "Updated product");
        assertEquals("NEW-1", key(data.task().getId()));

        planningChangeService.undo(product.getId());
        planningChangeService.undo(product.getId());
        assertEquals("PRO-1", key(data.task().getId()));
    }

    @Test
    public void twoUsersNeverGetTheSameNumber() throws Exception {
        PlanningData data = createData();
        int          count = 24;
        try (ExecutorService executor = Executors.newFixedThreadPool(6)) {
            List<Future<TaskDAO>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                String name = "Parallel " + i;
                futures.add(executor.submit(() -> planningChangeService.persist(newTask(data, name), "Created task")));
            }
            Set<Integer> numbers = new TreeSet<>();
            for (Future<TaskDAO> future : futures) {
                numbers.add(future.get(60, TimeUnit.SECONDS).getTaskNumber());
            }
            assertEquals(count, numbers.size(), numbers.toString());
        }
    }

    @Test
    public void oldDatabaseGetsKeysOnce() {
        PlanningData data  = createData();
        TaskDAO      third = planningChangeService.persist(newTask(data, "Third"), "Created task");
        planningChangeService.deleteTaskTree(data.childTask().getId(), "Deleted task");
        // The state of a database before the task keys
        jdbcTemplate.execute("DROP TABLE task_prefixes");
        jdbcTemplate.execute("DROP TABLE task_counters");
        for (String table : List.of("products", "products_aud")) {
            jdbcTemplate.execute("ALTER TABLE " + table + " DROP COLUMN task_prefix");
        }
        for (String table : List.of("tasks", "tasks_aud")) {
            jdbcTemplate.execute("ALTER TABLE " + table + " DROP COLUMN task_number");
        }

        taskKeyService.addMissingTables();
        taskKeyService.assignMissingKeys();
        assertEquals("PRO-1", key(data.task().getId()));
        assertEquals("PRO-2", key(third.getId()));
        assertEquals("BL", productRepository.findByName("Default").getTaskPrefix());
        taskKeyService.addMissingTables();
        taskKeyService.assignMissingKeys();
        assertEquals("PRO-1", key(data.task().getId()));

        // Undo uses a history that has no numbers. Deleted tasks got the last numbers.
        planningChangeService.undo(data.product().getId());
        assertEquals("PRO-3", key(data.childTask().getId()));
        TaskDAO fourth = planningChangeService.persist(newTask(data, "Fourth"), "Created task");
        assertEquals("PRO-4", key(fourth.getId()));
    }
}
