/*
 *
 * Copyright (C) 2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *   Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.rest.api;

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.service.SearchService;
import de.bushnaq.abdalla.kassandra.util.AbstractTestUtil;
import de.bushnaq.abdalla.kassandra.util.PersistingEntityGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Closes sprints with open tasks and opens them again. No task and no logged work may be lost.
 */
@Tag("UnitTest")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
public class CloseSprintApiTest extends AbstractTestUtil {
    private Task                      done;
    private Task                      emptyStory;
    private Feature                   feature;
    private Task                      half;
    @Autowired
    private PersistingEntityGenerator peg;
    private Product                   product;
    @Autowired
    private SearchService             searchService;
    private Task                      story;
    private Sprint                    sydney;
    @Autowired
    private UndoRedoApi               undoRedoApi;
    private User                      user;
    private Task                      untouched;
    private Sprint                    zurich;

    private Sprint addSprint(String name, Feature feature, Status status) {
        Sprint sprint = new Sprint();
        sprint.setName(name);
        sprint.setFeatureId(feature.getId());
        sprint.setStatus(status);
        sprint.setStart(ParameterOptions.getLocalNow().minusDays(10));
        sprint.setEnd(ParameterOptions.getLocalNow().minusDays(1));
        return peg.sprintApi.persist(sprint);
    }

    private Task addTask(String name, Sprint sprint, Task story, int hours, Task... predecessors) {
        Task task = new Task();
        task.setName(name);
        task.setSprintId(sprint.getId());
        task.setParentTaskId(story == null ? null : story.getId());
        task.setMinEstimate(Duration.ofHours(hours));
        task.setMaxEstimate(Duration.ofHours(2L * hours));
        task.setRemainingEstimate(Duration.ofHours(hours));
        for (Task predecessor : predecessors) {
            task.addPredecessor(predecessor, true);
        }
        return peg.taskApi.persist(task);
    }

    @BeforeEach
    void createSprints(TestInfo testInfo) {
        PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
        String name = testInfo.getTestMethod().orElseThrow().getName();
        user    = peg.userApi.getByEmail("kristen.hubbell@kassandra.org").orElseGet(this::addUser);
        product = new Product();
        product.setName(name);
        product = peg.productApi.persist(product);
        feature = addFeature(product);
        sydney  = addSprint("Sydney", feature, Status.CREATED);
        zurich  = addSprint("Zurich", feature, Status.CREATED);

        story     = addTask("Voice", sydney, null, 0);
        done      = addTask("Design", sydney, story, 10);
        half      = addTask("Code", sydney, story, 10, done);
        untouched = addTask("Documentation", sydney, story, 4, half);
        emptyStory = addTask("Nobody has planned this", sydney, null, 0);
        sydney.setStatus(Status.STARTED);
        peg.sprintApi.update(sydney);
        log(done, 12, 0);
        log(half, 6, 8);
        setStatus(done, TaskStatus.DONE);
        setStatus(half, TaskStatus.IN_PROGRESS);
    }

    private User addUser() {
        User person = new User();
        person.setName("Closer");
        person.setEmail("kristen.hubbell@kassandra.org");
        person.setFirstWorkingDay(ParameterOptions.getLocalNow().toLocalDate().minusYears(1));
        return peg.userApi.persist(person);
    }

    private Feature addFeature(Product product) {
        Version version = new Version();
        version.setName("1.0.0");
        version.setProductId(product.getId());
        Feature feature = new Feature();
        feature.setName("Feature of " + product.getName());
        feature.setVersionId(peg.versionApi.persist(version).getId());
        return peg.featureApi.persist(feature);
    }

    private void log(Task task, int hours, int rest) {
        Worklog worklog = new Worklog();
        worklog.setTaskId(task.getId());
        worklog.setSprintId(task.getSprintId());
        worklog.setAuthorId(user.getId());
        worklog.setStart(ParameterOptions.getLocalNow().minusDays(2));
        worklog.setTimeSpent(Duration.ofHours(hours));
        worklog.setTimeRemainingEstimate(Duration.ofHours(rest));
        worklog.setComment("Work");
        peg.worklogApi.persist(worklog);
    }

    private void setStatus(Task task, TaskStatus status) {
        Task stored = peg.taskApi.getById(task.getId());
        stored.setTaskStatus(status);
        peg.taskApi.update(stored);
    }

    private Sprint close(UUID target) {
        return peg.sprintApi.close(sydney.getId(), new CloseSprintRequest(target, sydney.getStart(), sydney.getEnd(), "Sydney ended."));
    }

    /** The sprint as the pages show it. */
    private Sprint load(Sprint sprint) {
        Sprint loaded = peg.sprintApi.getById(sprint.getId());
        loaded.initialize();
        loaded.initUserMap(peg.userApi.getAll());
        loaded.initTaskMap(peg.taskApi.getAll(sprint.getId()), peg.worklogApi.getAll(sprint.getId()));
        loaded.recalculate(ParameterOptions.getLocalNow());
        return loaded;
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void openTasksContinueInTheNextSprintAndTheHoursStay() {
        Sprint before = load(sydney);
        close(zurich.getId());

        // The closed sprint is the same as before, so its burndown chart does not change
        Sprint closed = load(sydney);
        assertEquals(Status.CLOSED, closed.getStatus());
        assertEquals("Sydney ended.", closed.getClosingResult());
        assertNotNull(closed.getClosedAt());
        assertEquals(before.getWorked(), closed.getWorked());
        assertEquals(before.getRemaining(), closed.getRemaining());
        assertEquals(Duration.ofHours(18), peg.sprintApi.getById(sydney.getId()).getWorked(), "the lists show the saved times");
        assertEquals(Duration.ofHours(12), peg.sprintApi.getById(sydney.getId()).getRemaining());
        assertEquals(before.getTasks().size(), closed.getTasks().size());

        // The next sprint only has the rest
        Sprint next = load(zurich);
        assertEquals(List.of("Voice", "Code", "Documentation", "Nobody has planned this"), next.getTasks().stream().map(Task::getName).toList());
        assertEquals(Duration.ZERO, next.getWorked());
        assertEquals(Duration.ofHours(12), next.getRemaining());
        Task code = next.getTaskByName("Code");
        assertEquals(half.getKey(), code.getKey());
        assertEquals(Duration.ofHours(8), code.getMinEstimate());
        assertEquals(Duration.ofHours(16), code.getMaxEstimate());
        assertEquals(TaskStatus.IN_PROGRESS, code.getTaskStatus());
        assertEquals(next.getTaskByName("Voice").getId(), code.getParentTaskId());
        assertTrue(code.getPredecessors().isEmpty(), "Design is done");
        assertEquals(List.of(code.getId()), next.getTaskByName("Documentation").getPredecessors().stream().map(Relation::getPredecessorId).toList());
        assertEquals(code.getId(), closed.getTaskByName("Code").getMovedTo());
        assertNull(closed.getTaskByName("Design").getMovedTo());

        // The key leads to the place where the task is now
        assertEquals(List.of(code.getId()), searchService.search(half.getKey(), null).stream().filter(result -> half.getKey().equals(result.key()))
                .map(SearchResult::id).toList());
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void undoTakesBackEverythingInOneStep() {
        close(zurich.getId());
        undoRedoApi.undo(product.getId());
        Sprint open = load(sydney);
        assertEquals(Status.STARTED, open.getStatus());
        assertNull(open.getClosingResult());
        assertTrue(open.getTasks().stream().allMatch(task -> task.getMovedTo() == null));
        assertTrue(peg.taskApi.getAll(zurich.getId()).isEmpty());
        undoRedoApi.redo(product.getId());
        assertEquals(Status.CLOSED, peg.sprintApi.getById(sydney.getId()).getStatus());
        Sprint next = load(zurich);
        assertEquals(4, next.getTasks().size());
        assertEquals(half.getKey(), next.getTaskByName("Code").getKey());
        assertEquals(1, next.getTaskByName("Documentation").getPredecessors().size());
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void closingCanBeUndoneMoreThanOnce() {
        for (int round = 0; round < 3; round++) {
            close(zurich.getId());
            assertEquals(Status.CLOSED, peg.sprintApi.getById(sydney.getId()).getStatus());
            undoRedoApi.undo(product.getId());
            Sprint open = load(sydney);
            assertEquals(Status.STARTED, open.getStatus());
            assertNull(open.getClosingResult());
            assertTrue(open.getTasks().stream().allMatch(task -> task.getMovedTo() == null));
            assertEquals(5, open.getTasks().size());
            assertEquals(List.of(half.getId()), open.getTaskByName("Documentation").getPredecessors().stream().map(Relation::getPredecessorId).toList());
            assertTrue(peg.taskApi.getAll(zurich.getId()).isEmpty());
        }
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void openTasksGetANewKeyInTheBacklog() {
        Sprint backlog = peg.sprintApi.getBacklogSprint();
        int    before  = peg.taskApi.getAll(backlog.getId()).size();
        close(backlog.getId());
        List<Task> tasks = peg.taskApi.getAll(backlog.getId());
        assertEquals(before + 4, tasks.size());
        Task code = tasks.stream().filter(task -> task.getId().equals(load(sydney).getTaskByName("Code").getMovedTo())).findFirst().orElseThrow();
        assertTrue(code.getKey().startsWith("BL-"), code.getKey());
        assertTrue(searchService.search(half.getKey(), null).stream().anyMatch(result -> result.id().equals(half.getId())),
                "the old key still finds the closed sprint");
        undoRedoApi.undo(product.getId());
        assertEquals(before, peg.taskApi.getAll(backlog.getId()).size());
        assertEquals(half.getKey(), peg.taskApi.getById(half.getId()).getKey());
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void aSprintCanBeOpenedAndClosedAgain() {
        close(zurich.getId());
        Task code = load(zurich).getTaskByName("Code");
        peg.sprintApi.reopen(sydney.getId());
        Sprint open = load(sydney);
        assertEquals(Status.STARTED, open.getStatus());
        assertNull(open.getClosedAt());
        // The finished part stays, untouched tasks are only in the other sprint
        assertEquals(List.of("Voice", "Design", "Code"), open.getTasks().stream().map(Task::getName).toList());
        assertEquals(TaskStatus.DONE, open.getTaskByName("Code").getTaskStatus());
        assertEquals(Duration.ofHours(18), open.getWorked());
        assertEquals(Duration.ZERO, open.getRemaining());
        assertEquals(4, peg.taskApi.getAll(zurich.getId()).size());

        // A new task of the same story joins the story in the other sprint
        addTask("Review", sydney, story, 3);
        assertTrue(load(sydney).getTaskByName("Review").isAddedAfterStart());
        assertFalse(open.getTaskByName("Design").isAddedAfterStart());
        close(zurich.getId());
        Sprint next = load(zurich);
        assertEquals(5, next.getTasks().size());
        assertEquals(code.getParentTaskId(), next.getTaskByName("Review").getParentTaskId());
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void aTaskWithoutWorkLeftIsDone() {
        log(untouched, 4, 0);
        Task stored = peg.taskApi.getById(emptyStory.getId());
        stored.setTaskStatus(TaskStatus.DONE);
        peg.taskApi.update(stored);
        close(zurich.getId());
        Task documentation = load(sydney).getTaskByName("Documentation");
        assertEquals(TaskStatus.DONE, documentation.getTaskStatus());
        assertNull(documentation.getMovedTo());
        assertEquals(List.of("Voice", "Code"), load(zurich).getTasks().stream().map(Task::getName).toList());
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void onlyAPossibleTargetIsAccepted() {
        Product other = new Product();
        other.setName("Other product of the test");
        Sprint foreign = addSprint("Foreign", addFeature(peg.productApi.persist(other)), Status.CREATED);
        Sprint old     = addSprint("Old", feature, Status.CLOSED);
        for (UUID target : new UUID[]{null, sydney.getId(), foreign.getId(), old.getId(), UUID.randomUUID()}) {
            ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> close(target), "target " + target);
            assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
            assertFalse(error.getReason().contains("409"), "the dialog shows this: " + error.getReason());
        }
        assertThrows(Exception.class, () -> peg.sprintApi.reopen(sydney.getId()), "not closed");
        assertThrows(Exception.class, () -> peg.sprintApi.close(zurich.getId(), new CloseSprintRequest(null, null, null, null)), "not started");
        assertEquals(Status.STARTED, peg.sprintApi.getById(sydney.getId()).getStatus());
        assertTrue(peg.taskApi.getAll(zurich.getId()).isEmpty());

        // The record of a moved task must not leave the closed sprint
        close(zurich.getId());
        assertThrows(Exception.class, () -> close(zurich.getId()), "closed twice");
        Task moved = peg.taskApi.getById(half.getId());
        moved.setSprintId(zurich.getId());
        assertThrows(Exception.class, () -> peg.taskApi.update(moved));

        PersistingEntityGenerator.setUser(user.getEmail(), "ROLE_USER"); // has no access to the product
        assertThrows(AccessDeniedException.class, () -> peg.sprintApi.reopen(sydney.getId()));
        assertThrows(AccessDeniedException.class, () -> close(zurich.getId()));
    }
}
