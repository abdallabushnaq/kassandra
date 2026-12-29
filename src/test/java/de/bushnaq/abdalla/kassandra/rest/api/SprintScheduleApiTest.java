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
import de.bushnaq.abdalla.kassandra.ai.filter.dto.sprint.SprintFilterDto;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.sprint.SprintTools;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.report.gantt.SprintDates;
import de.bushnaq.abdalla.kassandra.service.SprintTimeService;
import de.bushnaq.abdalla.kassandra.service.insights.SprintDelay;
import de.bushnaq.abdalla.kassandra.util.AbstractTestUtil;
import de.bushnaq.abdalla.kassandra.util.PersistingEntityGenerator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The dates of a sprint are calculated when the plan changes. All pages show the saved dates.
 */
@Tag("UnitTest")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
public class SprintScheduleApiTest extends AbstractTestUtil {
    private static final LocalDateTime        MONDAY = LocalDateTime.parse("2025-08-04T10:15");
    private Task                              code;
    private Task                              design;
    @Autowired
    private PersistingEntityGenerator         peg;
    private Product                           product;
    private Sprint                            sprint;
    @Autowired
    private SprintTimeService                 sprintTimeService;
    @Autowired
    private SprintTools                       sprintTools;
    private Task                              story;
    @Autowired
    private UndoRedoApi                       undoRedoApi;

    private Task addTask(String name, Task story, int hours, Task... predecessors) {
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

    private void assertDates(String start, String end) {
        Sprint saved = peg.sprintApi.getById(sprint.getId());
        assertEquals(LocalDate.parse(start), saved.getStart().toLocalDate(), "start in the lists");
        assertEquals(LocalDate.parse(end), saved.getEnd().toLocalDate(), "end in the lists");
        Sprint loaded = load();
        assertEquals(saved.getStart(), loaded.getStart(), "start on the board");
        assertEquals(saved.getEnd(), loaded.getEnd(), "end on the board");
    }

    @BeforeEach
    void createSprint(TestInfo testInfo) {
        ParameterOptions.setNow(toOffset(MONDAY));
        PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
        product = new Product();
        product.setName("Schedule " + testInfo.getTestMethod().orElseThrow().getName());
        product = peg.productApi.persist(product);
        Version version = new Version();
        version.setName("1.0.0");
        version.setProductId(product.getId());
        Feature feature = new Feature();
        feature.setName("Feature of " + product.getName());
        feature.setVersionId(peg.versionApi.persist(version).getId());
        sprint = new Sprint();
        sprint.setName("Sydney");
        sprint.setFeatureId(peg.featureApi.persist(feature).getId());
        sprint.setStatus(Status.CREATED);
        sprint = peg.sprintApi.persist(sprint);
        story  = addTask("Voice", null, 0);
        design = addTask("Design", story, 15);
        code   = addTask("Code", story, 15, design);
    }

    private Sprint load() {
        Sprint loaded = peg.sprintApi.getById(sprint.getId());
        loaded.initialize();
        loaded.initUserMap(peg.userApi.getAll(sprint.getId()));
        loaded.initTaskMap(peg.taskApi.getAll(sprint.getId()), peg.worklogApi.getAll(sprint.getId()));
        loaded.recalculate(ParameterOptions.getLocalNow());
        return loaded;
    }

    @AfterEach
    void resetClock() {
        ParameterOptions.setNow(null);
    }

    private void setNow(int days) {
        ParameterOptions.setNow(toOffset(MONDAY.plusDays(days)));
    }

    private void start() {
        peg.taskApi.schedule(sprint.getId());
        Sprint started = peg.sprintApi.getById(sprint.getId());
        started.setStatus(Status.STARTED);
        peg.sprintApi.update(started);
    }

    private static OffsetDateTime toOffset(LocalDateTime time) {
        return time.atZone(ZoneId.systemDefault()).toOffsetDateTime();
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void theCalculatedDatesAreSaved() {
        assertNull(peg.sprintApi.getById(sprint.getId()).getStart());
        peg.taskApi.schedule(sprint.getId());
        assertDates("2025-08-04", "2025-08-07"); // two days for each task
        assertEquals(LocalDate.parse("2025-08-06"), load().getTaskByName("Code").getStart().toLocalDate());
        assertTrue(load().getTaskByName("Code").isCritical());
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void aSprintInPlanningMovesOnlyWhenItIsCalculated() {
        peg.taskApi.schedule(sprint.getId());
        assertTrue(SprintDates.isCurrent(load(), MONDAY.withHour(15)), "the same day");
        setNow(2);
        assertDates("2025-08-04", "2025-08-07");
        Sprint loaded = load();
        assertFalse(SprintDates.isCurrent(loaded, ParameterOptions.getLocalNow()));
        assertEquals(LocalDate.parse("2025-08-07"), loaded.getEnd().toLocalDate(), "asking does not change the dates");
        peg.taskApi.schedule(sprint.getId());
        assertDates("2025-08-06", "2025-08-11");
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void theEndOfARunningSprintOnlyChangesWithThePlan() {
        start();
        setNow(3);
        peg.taskApi.updateTaskStatus(design.getId(), TaskStatus.IN_PROGRESS);
        assertDates("2025-08-04", "2025-08-07");
        peg.taskApi.schedule(sprint.getId());
        assertDates("2025-08-04", "2025-08-07"); // nothing was changed, so the time does not count

        addTask("Documentation", story, 15, code);
        peg.taskApi.schedule(sprint.getId());
        assertDates("2025-08-04", "2025-08-11");
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void aLateSprintIsLate() {
        start();
        setNow(4); // nobody has worked
        SprintDelay delay = SprintDelay.of(load(), ParameterOptions.getLocalNow());
        assertTrue(delay.schedule().isPositive(), "delay " + delay.schedule());
        setNow(1);
        assertTrue(SprintDelay.of(load(), ParameterOptions.getLocalNow()).schedule().compareTo(delay.schedule()) < 0);
    }

    /** The page of the sprint, the lists with their AI filter, and the agent. */
    private void assertSameForecast(Sprint page) {
        Sprint listed = peg.sprintApi.getAll().stream().filter(other -> other.getId().equals(sprint.getId())).findFirst().orElseThrow();
        sprintTimeService.refreshTimes(List.of(listed));
        assertEquals(page.getReleaseDate(), SprintFilterDto.from(listed).getReleaseDate(), "AI filter");
        var inList = sprintTools.getAllSprints().stream().filter(other -> other.getSprintId().equals(sprint.getId())).findFirst().orElseThrow();
        for (var answer : List.of(inList, sprintTools.getSprintById(sprint.getId()), sprintTools.getSprintByName(sprint.getFeatureId(), sprint.getName()))) {
            assertEquals(page.getReleaseDate(), answer.getReleaseDate(), "agent");
            assertEquals(page.getForecastProblem(), answer.getForecastProblem(), "agent");
            assertEquals(page.getRemaining(), answer.getRemaining(), "agent");
        }
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void theAgentAndTheListsGiveTheForecastOfThePage() {
        start();
        Sprint page = load();
        assertNotNull(page.getForecastProblem(), "nobody works on the tasks");
        assertSameForecast(page);

        User person = peg.addRandomUser(LocalDate.parse("2025-08-01"));
        for (Task task : List.of(design, code)) {
            Task stored = peg.taskApi.getById(task.getId());
            stored.setResourceId(person.getId());
            peg.taskApi.update(stored);
        }
        page = load();
        assertNotNull(page.getReleaseDate());
        assertSameForecast(page);
        LocalDateTime first = page.getReleaseDate();

        setNow(14); // the planned end is over, and only a little work is done
        Task stored = peg.taskApi.getById(design.getId());
        peg.addWorklog(stored, person, MONDAY.plusDays(1), Duration.ofHours(1), "slow start");
        page = load();
        assertTrue(page.getReleaseDate().isAfter(first));
        assertSameForecast(page);
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void theDatesOfAClosedSprintStay() {
        start();
        Sprint open = peg.sprintApi.getById(sprint.getId());
        for (Task task : List.of(design, code)) {
            Task stored = peg.taskApi.getById(task.getId());
            stored.setTaskStatus(TaskStatus.DONE);
            peg.taskApi.update(stored);
        }
        open.setStatus(Status.CLOSED);
        peg.sprintApi.update(open);
        setNow(20);
        peg.taskApi.schedule(sprint.getId());
        assertDates("2025-08-04", "2025-08-07");
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void undoTakesBackTheChangeAndItsDates() {
        peg.taskApi.schedule(sprint.getId());
        PlanningOperationContext.begin();
        try {
            addTask("Documentation", story, 15, code);
            peg.taskApi.schedule(sprint.getId());
        } finally {
            PlanningOperationContext.clear();
        }
        assertDates("2025-08-04", "2025-08-11");
        undoRedoApi.undo(product.getId());
        assertNull(load().getTaskByName("Documentation"));
        assertDates("2025-08-04", "2025-08-07");
        undoRedoApi.redo(product.getId());
        assertNotNull(load().getTaskByName("Documentation"));
        assertDates("2025-08-04", "2025-08-11");
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void aSprintWithoutWorkHasNoDates() {
        peg.taskApi.schedule(sprint.getId());
        peg.taskApi.deleteById(story.getId());
        peg.taskApi.schedule(sprint.getId());
        assertNull(peg.sprintApi.getById(sprint.getId()).getStart());
        assertNull(peg.sprintApi.getById(sprint.getId()).getEnd());
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void theBacklogHasNoDates() {
        Sprint backlog = peg.sprintApi.getBacklogSprint();
        peg.taskApi.schedule(backlog.getId());
        assertEquals(backlog.getStart(), peg.sprintApi.getBacklogSprint().getStart());
    }
}
