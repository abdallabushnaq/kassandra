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
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.service;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.service.insights.ContributorUtil;
import de.bushnaq.abdalla.kassandra.service.insights.cascadingdelay.CascadingDelayImpactContributor;
import de.bushnaq.abdalla.kassandra.service.insights.cascadingdelay.CascadingDelaySimulationImpact;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.util.*;
import net.sf.mpxj.ProjectCalendar;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Compares an isolated-sprint replay with an independently generated uncontended snapshot.
 *
 * <p>The seeded scenarios differ in whether users share capacity across sprints. The reference also uses minimum
 * estimates for tasks unstarted in the observed scenario, whose future workload is unknown to the replay. Actual
 * finish shifts ensure the fixture exercises contention rather than passing trivially. A production isolated-sprint
 * difference alone cannot establish what caused an observed interruption.
 */
@Tag("UnitTest")
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {"server.port=${test.server.port:0}", "spring.profiles.active=test",
                "spring.security.basic.enabled=false"})
@AutoConfigureMockMvc
@AutoConfigureTestRestTemplate
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
public class CascadingDelaySimulationIT extends AbstractKeycloakUiTestUtil {
    @Autowired
    private CascadingDelayImpactContributor cascadingDelayImpactContributor;
    @Autowired
    private H2DatabaseStateManager          databaseStateManager;
    @Autowired
    private GanttBurndownChartService       ganttBurndownChartService;
    @TempDir
    private Path                            temporaryDirectory;

    /**
     * Checks replay worklogs and delay metrics against the independent reference snapshot.
     *
     * @param randomCase shared synthetic generation settings
     * @param testInfo   current test metadata
     * @throws Exception if snapshot creation or data loading fails
     */
    @ParameterizedTest
    @MethodSource("de.bushnaq.abdalla.kassandra.ui.RandomCases#listRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void replayMatchesUncontendedSnapshot(RandomCase randomCase, TestInfo testInfo) throws Exception {
        String methodName = testInfo.getTestMethod().orElseThrow().getName() + "-cascading-delay-" + randomCase.getTestCaseIndex();
        TestInfoUtil.setTestMethod(testInfo, methodName);
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(getClass().getName(), methodName);
        // Generate the observed scenario first so the reference can use the estimates available to the replay.
        Path initial = SimulatorUtil.createInitialDatabaseSnapshot(databaseStateManager, temporaryDirectory, "cascading-delay-baseline-");
        SimulatorUtil.restoreInitialDatabaseSnapshot(databaseStateManager, entityManager, initial);
        RandomCase contention = randomCase.withProbabilities(builder -> builder.sickSprintProbability(0f)
                .overrunProbability(1f).capOverrunAtMaximum(false).resourceContention(true));
        generateProductsIfNeeded(testInfo, contention, true);
        Map<String, Sprint> actual = SimulatorUtil.loadStartedSprints(SecurityContextHolder.getContext().getAuthentication(),
                contention.getNow().toLocalDateTime(), peg.sprintApi, peg.userApi, peg.taskApi, peg.worklogApi);

        // Unstarted tasks have no observed overrun; match their minimum estimates in the uncontended reference.
        Set<String> unstarted = actual.values().stream().flatMap(sprint -> sprint.getTasks().stream())
                .filter(task -> task.isTask() && task.isImpactOnCost() && task.getWorklogs().isEmpty())
                .map(SimulatorUtil::planKey).collect(Collectors.toSet());
        SimulatorUtil.restoreInitialDatabaseSnapshot(databaseStateManager, entityManager, initial);
        peg.eg.init();
        peg.nameGenerator = new NameGenerator();
        peg.getOffDays().clear();
        RandomCase referenceSettings = contention.withProbabilities(builder -> builder.resourceContention(false)
                .minimumEstimateTaskKeys(unstarted));
        generateProductsIfNeeded(testInfo, referenceSettings, true);
        Map<String, Sprint> reference = SimulatorUtil.loadStartedSprints(SecurityContextHolder.getContext().getAuthentication(),
                referenceSettings.getNow().toLocalDateTime(), peg.sprintApi, peg.userApi, peg.taskApi, peg.worklogApi);
        assertEquals(reference.keySet(), actual.keySet());
        LocalDateTime                               now             = contention.getNow().toLocalDateTime();
        Path                                        outputDirectory = Path.of("test-results", getClass().getSimpleName(), SimulatorUtil.safeFileName(methodName));
        Map<String, CascadingDelaySimulationImpact> impacts         = new LinkedHashMap<>();
        // Preserve diagnostic artifacts for every sprint before the metric and task comparisons.
        for (String name : reference.keySet().stream().sorted().toList()) {
            CascadingDelaySimulationImpact impact = cascadingDelayImpactContributor.evaluateWithSimulation(actual.get(name), now);
            impacts.put(name, impact);
            Sprint original = actual.get(name);
            SimulatorUtil.writeSimulationReport(reference.get(name), original, impact, impact.replayResult(),
                    now, outputDirectory, ganttBurndownChartService, "uncontended-reference", "original-contention",
                    () -> ContributorUtil.applyCascadingDelayReplayToSprint(original, impact.replayResult(), now));
        }
        boolean observedShift = false;
        for (String name : reference.keySet()) {
            Sprint                         expected = reference.get(name);
            Sprint                         observed = actual.get(name);
            CascadingDelaySimulationImpact baseline = cascadingDelayImpactContributor.evaluateWithSimulation(expected, now);
            CascadingDelaySimulationImpact impact   = impacts.get(name);
            assertEquals(baseline.originalEffortDelay(), impact.isolatedEffortDelay(), name + " effort delay");
            assertEquals(baseline.originalScheduleDelay(), impact.isolatedScheduleDelay(), name + " schedule delay");
            assertEquals(impact.originalEffortDelay().minus(impact.isolatedEffortDelay()),
                    impact.effortDelayDifference(), name + " effort difference");
            if (impact.originalScheduleDelay() != null && impact.isolatedScheduleDelay() != null) {
                assertEquals(impact.originalScheduleDelay().minus(impact.isolatedScheduleDelay()),
                        impact.scheduleDelayDifference(), name + " schedule difference");
            }
            Map<String, Task> expectedTasks = expected.getTasks().stream()
                    .collect(Collectors.toMap(SimulatorUtil::planKey, Function.identity()));
            int effortDays       = 0;
            int scheduleDays     = 0;
            int unavailableTasks = 0;
            for (Task task : observed.getTasks()) {
                if (!task.isTask() || !task.isImpactOnCost()) {
                    continue;
                }
                Task expectedTask = expectedTasks.get(SimulatorUtil.planKey(task));
                assertNotNull(expectedTask, name + " task " + SimulatorUtil.planKey(task));
                var replay = impact.replayResult().tasksById().get(task.getId());
                assertEquals(expectedTask.getRemainingEstimate(), replay.remainingEstimate(), SimulatorUtil.planKey(task) + " remaining");
                assertEquals(expectedTask.getTimeSpent(), replay.timeSpent(), SimulatorUtil.planKey(task) + " worked");
                assertEquals(expectedTask.getWorklogs().stream()
                                .map(worklog -> worklog.getStart().toLocalDate() + ":" + worklog.getTimeSpent()).toList(),
                        replay.worklogs().stream()
                                .map(worklog -> worklog.start().toLocalDate() + ":" + worklog.timeSpent()).toList(),
                        SimulatorUtil.planKey(task) + " worklogs");
                if (task.getRemainingEstimate() == null || !task.getRemainingEstimate().isZero()
                        || !replay.remainingEstimate().isZero() || task.getWorklogs().isEmpty()
                        || replay.lastWorklogDate() == null || task.getEffectiveCalendar() == null) {
                    unavailableTasks++;
                    assertFalse(impact.taskDelayDays().containsKey(task.getId()), SimulatorUtil.planKey(task) + " unavailable shift");
                    continue;
                }
                LocalDate expectedFinish = replay.lastWorklogDate();
                LocalDate actualFinish   = task.getWorklogs().getLast().getStart().toLocalDate();
                int       shift          = workingDayDifference(task.getEffectiveCalendar(), expectedFinish, actualFinish);
                assertEquals(shift, impact.taskDelayDays().get(task.getId()), SimulatorUtil.planKey(task) + " task shift");
                effortDays += shift;
                if (task.isCritical()) {
                    scheduleDays += shift;
                }
                observedShift |= !actualFinish.equals(expectedFinish);
            }
            assertEquals(unavailableTasks, impact.unavailableTasks(), name + " completion coverage");
            assertEquals(effortDays, impact.taskEffortDelayDays(), name + " task effort days");
            assertEquals(scheduleDays, impact.taskScheduleDelayDays(), name + " critical task days");
        }
        assertTrue(observedShift, "The fixture must exercise actual cross-sprint contention");

        // An unfinished task cannot supply a comparable finish date, and replay must restore its original state.
        Sprint incompleteSprint = actual.values().iterator().next();
        Task incomplete = incompleteSprint.getTasks().stream()
                .filter(task -> task.isTask() && task.isImpactOnCost()).findFirst().orElseThrow();
        incomplete.setRemainingEstimate(Duration.ofMinutes(1));
        Duration                       originalSpent    = incomplete.getTimeSpent();
        var                            originalWorklogs = new ArrayList<>(incomplete.getWorklogs());
        CascadingDelaySimulationImpact incompleteImpact = cascadingDelayImpactContributor.evaluateWithSimulation(incompleteSprint, now);
        assertTrue(incompleteImpact.unavailableTasks() > 0);
        assertFalse(incompleteImpact.taskDelayDays().containsKey(incomplete.getId()));
        assertEquals(Duration.ofMinutes(1), incomplete.getRemainingEstimate());
        assertEquals(originalSpent, incomplete.getTimeSpent());
        assertEquals(originalWorklogs, incomplete.getWorklogs());
    }

    private int workingDayDifference(ProjectCalendar calendar, LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            return -workingDayDifference(calendar, to, from);
        }
        int days = 0;
        for (LocalDate day = from.plusDays(1); !day.isAfter(to); day = day.plusDays(1)) {
            if (calendar.isWorkingDate(day)) {
                days++;
            }
        }
        return days;
    }

}
