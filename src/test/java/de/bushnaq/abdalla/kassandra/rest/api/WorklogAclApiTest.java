/*
 *
 * Copyright (C) 2025-2025 Abdalla Bushnaq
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
import de.bushnaq.abdalla.kassandra.repository.UserRepository;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractUiTestUtil;
import de.bushnaq.abdalla.kassandra.util.PersistingEntityGenerator;
import de.bushnaq.abdalla.kassandra.util.RandomCase;
import de.bushnaq.abdalla.kassandra.util.TestInfoUtil;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests that users can only read and change the work logs of products they have access to.
 */
@Tag("UnitTest")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
public class WorklogAclApiTest extends AbstractUiTestUtil {

    private User admin1;
    private User user1;
    private User user2;
    private User user3;

    @Autowired
    UserRepository userRepository;

    /**
     * Simple wrapper to add a task with just a sprint and name.
     * Uses default values for other parameters.
     *
     * @param sprint the sprint to add the task to
     * @param name   the name of the task
     * @return the created Task object
     */
    protected Task addTask(Sprint sprint, String name) {
        return peg.addTask(sprint, null, name, ParameterOptions.getLocalNow(), Duration.ofHours(1), Duration.ofHours(2), null, null, TaskMode.AUTO_SCHEDULED, false);
    }

    private void init(RandomCase randomCase, TestInfo testInfo) throws Exception {
        Authentication roleAdmin = PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
        TestInfoUtil.setTestMethod(testInfo, testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(this.getClass().getName(), testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        generateProductsIfNeeded(testInfo, randomCase);
        admin1 = peg.userApi.getByEmail("christopher.paul@kassandra.org").get();
        user1  = peg.userApi.getByEmail("kristen.hubbell@kassandra.org").get();
        user2  = peg.userApi.getByEmail("claudine.fick@kassandra.org").get();
        user3  = peg.userApi.getByEmail("randy.asmus@kassandra.org").get();

        PersistingEntityGenerator.setUser(roleAdmin);
    }

    private static List<RandomCase> listRandomCases() {
        RandomCase[] randomCases = new RandomCase[]{//
                RandomCase.builder()
                        .testCaseIndex(1)
                        .now(OffsetDateTime.parse("2025-08-11T08:00:00+01:00"))
                        .startDate(LocalDate.parse("2025-08-04"))
                        .numberOfProducts(0, 0)
                        .numberOfVersions(0, 0)
                        .numberOfFeatures(0, 0)
                        .numberOfSprints(0, 0)
                        .taskDurationPerDay(0, 0).numberOfStories(0, 0)
                        .numberOfUsers(1, 4).numberOfUsersPerSprint(1, 4)
                        .numberOfTasks(0, 0).seed(13)
                        .build()//
        };
        return Arrays.stream(randomCases).toList();
    }

    private static Worklog worklog(Task task, UUID sprintId, User author) {
        Worklog worklog = new Worklog();
        worklog.setTaskId(task.getId());
        worklog.setSprintId(sprintId);
        worklog.setAuthorId(author.getId());
        worklog.setStart(ParameterOptions.getLocalNow());
        worklog.setTimeSpent(Duration.ofHours(1));
        worklog.setTimeRemainingEstimate(Duration.ofHours(1));
        worklog.setComment("Work of " + author.getName());
        return worklog;
    }

    /**
     * A user has no access to the work logs of another product, in every way that they can be read or changed. With
     * access to the product, the same requests work.
     */
    @ParameterizedTest
    @MethodSource("listRandomCases")
    public void testUserCanOnlyAccessWorklogsOfOwnProducts(RandomCase randomCase, TestInfo testInfo) throws Exception {
        init(randomCase, testInfo);

        PersistingEntityGenerator.setUser(user1.getEmail(), "ROLE_USER");
        Product product1 = peg.addProduct("User1 Product");
        Sprint  sprint1  = peg.addSprint(peg.addFeature(peg.addVersion(product1, "Version 1.0"), "Feature 1"), "Sprint 1");
        Task    task1    = addTask(sprint1, "Task 1");
        Worklog own      = peg.worklogApi.persist(worklog(task1, sprint1.getId(), user1));

        PersistingEntityGenerator.setUser(user2.getEmail(), "ROLE_USER");
        Product product2 = peg.addProduct("User2 Product");
        Sprint  sprint2  = peg.addSprint(peg.addFeature(peg.addVersion(product2, "Version 2.0"), "Feature 2"), "Sprint 2");
        Task    task2    = addTask(sprint2, "Task 2");
        Worklog foreign  = peg.worklogApi.persist(worklog(task2, sprint2.getId(), user2));

        PersistingEntityGenerator.setUser(user1.getEmail(), "ROLE_USER");
        assertAll(
                () -> assertDenied("read one", () -> peg.worklogApi.getById(foreign.getId())),
                () -> assertDenied("read a sprint", () -> peg.worklogApi.getAll(sprint2.getId())),
                () -> assertEquals(List.of(own.getId()), peg.worklogApi.getAll().stream().map(Worklog::getId).toList(), "read all"),
                () -> assertDenied("create", () -> peg.worklogApi.persist(worklog(task2, sprint2.getId(), user1))),
                () -> assertDenied("create with an own sprint", () -> peg.worklogApi.persist(worklog(task2, sprint1.getId(), user1))),
                () -> assertDenied("create for an own task", () -> peg.worklogApi.persist(worklog(task1, sprint2.getId(), user1))),
                () -> assertDenied("create several", () -> peg.worklogApi.persistBatch(List.of(
                        worklog(task1, sprint1.getId(), user1), worklog(task2, sprint1.getId(), user1)))),
                () -> assertDenied("change", () -> {
                    Worklog changed = worklog(task2, sprint2.getId(), user1);
                    changed.setId(foreign.getId());
                    peg.worklogApi.update(changed);
                }),
                () -> assertDenied("take over", () -> {
                    Worklog changed = worklog(task1, sprint1.getId(), user1);
                    changed.setId(foreign.getId());
                    peg.worklogApi.update(changed);
                }),
                () -> assertDenied("give away", () -> {
                    Worklog changed = worklog(task2, sprint1.getId(), user1);
                    changed.setId(own.getId());
                    peg.worklogApi.update(changed);
                }),
                () -> assertDenied("delete", () -> peg.worklogApi.deleteById(foreign.getId())));

        // Nothing has changed, and with access everything works
        PersistingEntityGenerator.setUser(user2.getEmail(), "ROLE_USER");
        assertEquals(List.of(foreign.getId()), peg.worklogApi.getAll(sprint2.getId()).stream().map(Worklog::getId).toList());
        assertEquals(foreign.getComment(), peg.worklogApi.getById(foreign.getId()).getComment());
        peg.productAclApi.grantUserAccess(product2.getId(), user1.getId());

        PersistingEntityGenerator.setUser(user1.getEmail(), "ROLE_USER");
        assertEquals(1, peg.worklogApi.getAll(sprint1.getId()).size());
        assertEquals(2, peg.worklogApi.getAll().size());
        Worklog second = peg.worklogApi.persist(worklog(task2, sprint2.getId(), user1));
        peg.worklogApi.persistBatch(List.of(worklog(task2, sprint2.getId(), user1)));
        second.setComment("Changed");
        peg.worklogApi.update(second);
        assertEquals("Changed", peg.worklogApi.getById(second.getId()).getComment());
        peg.worklogApi.deleteById(second.getId());
        assertEquals(2, peg.worklogApi.getAll(sprint2.getId()).size());

        // The own work and the own tasks
        assertEquals(2, peg.worklogApi.getMine(ParameterOptions.getLocalNow().toLocalDate()).size(), "own work, not that of others");
        assertTrue(peg.worklogApi.getMine(ParameterOptions.getLocalNow().toLocalDate().plusDays(1)).isEmpty());
        assertTrue(peg.taskApi.getMine().isEmpty(), "nothing is assigned");
        for (Task task : List.of(task1, task2)) {
            Task assigned = peg.taskApi.getById(task.getId());
            assigned.setResourceId(user1.getId());
            peg.taskApi.update(assigned);
        }
        for (Status status : List.of(Status.CREATED, Status.STARTED)) {
            for (Sprint sprint : List.of(sprint1, sprint2)) {
                Sprint changed = peg.sprintApi.getById(sprint.getId());
                changed.setStatus(status);
                changed.setStart(ParameterOptions.getLocalNow().minusDays(1));
                peg.sprintApi.update(changed);
            }
            assertEquals(status == Status.STARTED ? 2 : 0, peg.taskApi.getMine().size(), "only running sprints count");
        }
        for (boolean started : List.of(false, true)) {
            Sprint changed = peg.sprintApi.getById(sprint1.getId());
            changed.setStart(ParameterOptions.getLocalNow().plusDays(started ? -1 : 1));
            peg.sprintApi.update(changed);
            assertEquals(started ? 2 : 1, peg.taskApi.getMine().size(), "a sprint that starts later is still planned");
        }
        assertEquals(Set.of(task1.getId(), task2.getId()), peg.taskApi.getMine().stream().map(Task::getId).collect(Collectors.toSet()));
        peg.productAclApi.revokeUserAccess(product2.getId(), user1.getId());
        assertEquals(List.of(task1.getId()), peg.taskApi.getMine().stream().map(Task::getId).toList(), "without access to the second product");
        Task finished = peg.taskApi.getById(task1.getId());
        finished.setTaskStatus(TaskStatus.DONE);
        peg.taskApi.update(finished);
        assertTrue(peg.taskApi.getMine().isEmpty(), "finished");

        // Administrators see everything
        PersistingEntityGenerator.setUser(admin1.getEmail(), "ROLE_ADMIN");
        assertEquals(3, peg.worklogApi.getAll().size());
    }

    private static void assertDenied(String what, Executable request) {
        assertThrows(AccessDeniedException.class, request, what);
    }
}
