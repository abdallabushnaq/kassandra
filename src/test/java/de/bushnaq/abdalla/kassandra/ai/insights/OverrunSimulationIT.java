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

package de.bushnaq.abdalla.kassandra.ai.insights;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.service.GanttBurndownChartService;
import de.bushnaq.abdalla.kassandra.service.insights.ContributorUtil;
import de.bushnaq.abdalla.kassandra.service.insights.OverrunImpactContributor;
import de.bushnaq.abdalla.kassandra.service.insights.OverrunSimulationImpact;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.util.*;
import de.bushnaq.abdalla.util.date.DateUtil;
import de.bushnaq.abdalla.util.date.ReportUtil;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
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
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Compares an overrun-free replay with an independently generated maximum-capped snapshot.
 *
 * <p>Both snapshots use the same seed and plans, but the reference caps work at task maximum estimates. Unstarted
 * tasks keep their observed minimum estimates so the reference does not assume future information. Per-sprint
 * artifacts retain the original, reference and replay schedules for diagnosing comparison failures.
 */
@Tag("UnitTest")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {"server.port=${test.server.port:0}", "spring.profiles.active=test",
                "spring.security.basic.enabled=false"})
@AutoConfigureMockMvc
@AutoConfigureTestRestTemplate
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
public class OverrunSimulationIT extends AbstractKeycloakUiTestUtil {
    @Autowired
    private              H2DatabaseStateManager    databaseStateManager;
    @Autowired
    private              GanttBurndownChartService ganttBurndownChartService;
    @Autowired
    private              OverrunImpactContributor  overrunImpactContributor;
    @TempDir
    private              Path                      temporaryDirectory;

    private String describe(Sprint reference, Sprint actual, OverrunSimulationImpact impact) {
        Map<String, Task> referenceTasks = reference.getTasks().stream()
                .collect(Collectors.toMap(Task::getKey, task -> task));
        StringBuilder text = new StringBuilder();
        for (Task task : actual.getTasks()) {
            if (!task.isTask() || !task.isImpactOnCost()) {
                continue;
            }
            Task expected = referenceTasks.get(task.getKey());
            var  replay   = impact.replayResult().tasksById().get(task.getId());
            text.append("\n").append(task.getKey()).append(" max=").append(task.getMaxEstimate())
                    .append(" source=").append(task.getTimeSpent()).append("+").append(task.getRemainingEstimate())
                    .append(" reference=").append(expected.getTimeSpent()).append("+").append(expected.getRemainingEstimate())
                    .append(" replay=").append(replay.timeSpent()).append("+").append(replay.remainingEstimate());
        }
        return text.toString();
    }

    private Metrics metrics(Sprint sprint, LocalDateTime now) {
        sprint.recalculate(now);
        Duration estimation = DateUtil.add(sprint.getWorked(), sprint.getRemaining());
        Duration effort     = ReportUtil.calculateManDelay(sprint.getStart(), now, sprint.getEnd(), sprint.getWorked(), estimation);
        Duration schedule = sprint.isClosed() || (sprint.getRemaining() != null && sprint.getRemaining().isZero())
                ? ReportUtil.calculateCompletedSprintScheduleDelay(sprint.getEnd(), sprint.getReleaseDate())
                : ReportUtil.calculateWorkDaysMillisecondsDelay(sprint.getStart(), now, sprint.getEnd(), sprint.getWorked(),
                sprint.getOriginalEstimation(), estimation, sprint.getRemaining());
        return new Metrics(effort, schedule);
    }

    /**
     * Checks replayed delay metrics against the capped seeded reference.
     *
     * @param randomCase shared synthetic generation settings
     * @param testInfo   current test metadata
     * @throws Exception if snapshot creation or data loading fails
     */
    @ParameterizedTest
    @MethodSource("de.bushnaq.abdalla.kassandra.ui.RandomCases#listRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void replayMatchesMaximumCappedReference(RandomCase randomCase, TestInfo testInfo) throws Exception {
        String methodName = testInfo.getTestMethod().orElseThrow().getName() + "-overrun-" + randomCase.getTestCaseIndex();
        TestInfoUtil.setTestMethod(testInfo, methodName);
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(getClass().getName(), methodName);
        // Generate the observed and capped scenarios from the same clean database and random seed.
        Path initial = SimulatorUtil.createInitialDatabaseSnapshot(databaseStateManager, temporaryDirectory, "overrun-baseline-");
        SimulatorUtil.restoreInitialDatabaseSnapshot(databaseStateManager, entityManager, initial);

        RandomCase uncapped = randomCase.withProbabilities(builder -> builder.sickSprintProbability(0f)
                .overrunProbability(1f).capOverrunAtMaximum(false));
        generateProductsIfNeeded(testInfo, uncapped);
        Map<String, Sprint> actual = SimulatorUtil.loadStartedSprints(SecurityContextHolder.getContext().getAuthentication(),
                uncapped.getNow().toLocalDateTime(), peg.sprintApi, peg.userApi, peg.taskApi, peg.worklogApi);

        // An unstarted task still has its minimum estimate in the observed scenario; preserve that knowledge in the reference.
        Set<String> unstarted = actual.values().stream().flatMap(sprint -> sprint.getTasks().stream())
                .filter(task -> task.isTask() && task.isImpactOnCost() && task.getWorklogs().isEmpty())
                .map(Task::getKey).collect(Collectors.toSet());
        SimulatorUtil.restoreInitialDatabaseSnapshot(databaseStateManager, entityManager, initial);
        peg.eg.init();
        peg.nameGenerator = new NameGenerator();
        peg.getOffDays().clear();
        RandomCase capped = randomCase.withProbabilities(builder -> builder.sickSprintProbability(0f)
                .overrunProbability(1f).capOverrunAtMaximum(true).minimumEstimateTaskKeys(unstarted));
        generateProductsIfNeeded(testInfo, capped);
        Map<String, Sprint> reference = SimulatorUtil.loadStartedSprints(SecurityContextHolder.getContext().getAuthentication(),
                capped.getNow().toLocalDateTime(), peg.sprintApi, peg.userApi, peg.taskApi, peg.worklogApi);
        assertEquals(reference.keySet(), actual.keySet());
        LocalDateTime                        now             = randomCase.getNow().toLocalDateTime();
        Path                                 outputDirectory = Path.of("test-results", getClass().getSimpleName(), SimulatorUtil.safeFileName(methodName));
        Map<String, OverrunSimulationImpact> impacts         = new LinkedHashMap<>();
        // Write all diagnostics before comparing metrics, so a failed assertion leaves the schedules available.
        for (String name : reference.keySet().stream().sorted().toList()) {
            OverrunSimulationImpact impact = overrunImpactContributor.evaluateWithSimulation(actual.get(name), now);
            impacts.put(name, impact);
            Sprint original = actual.get(name);
            SimulatorUtil.writeSimulationReport(reference.get(name), original, impact, impact.replayResult(),
                    now, outputDirectory, ganttBurndownChartService, "maximum-capped-reference", "original-overrun",
                    () -> ContributorUtil.applyOverrunReplayToSprint(original, impact.replayResult(), now));
        }
        for (String name : reference.keySet().stream().sorted().toList()) {
            Metrics                 expected    = metrics(reference.get(name), now);
            OverrunSimulationImpact impact      = impacts.get(name);
            String                  diagnostics = describe(reference.get(name), actual.get(name), impact);
            assertEquals(expected.effort(), impact.effortDelayWithoutOverrun(), "effort delay: " + name + diagnostics);
            assertEquals(expected.schedule(), impact.scheduleDelayWithoutOverrun(), "schedule delay: " + name + diagnostics);
            assertEquals(impact.effortDelayWithOverrun().minus(impact.effortDelayWithoutOverrun()),
                    impact.overrunEffortDelay(), "effort contribution: " + name);
            if (impact.scheduleDelayWithOverrun() != null && impact.scheduleDelayWithoutOverrun() != null) {
                assertEquals(impact.scheduleDelayWithOverrun().minus(impact.scheduleDelayWithoutOverrun()),
                        impact.overrunScheduleDelay(), "schedule contribution: " + name);
            }
        }
    }

    private record Metrics(Duration effort, Duration schedule) {
    }
}
