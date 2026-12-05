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
import de.bushnaq.abdalla.kassandra.service.insights.SickLeaveImpactContributor;
import de.bushnaq.abdalla.kassandra.service.insights.SickLeaveSimulationImpact;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.AppliedReplay;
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

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

import static de.bushnaq.abdalla.kassandra.util.SimulatorUtil.safeFileName;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Compares a sickness-free replay with an independently generated no-sickness snapshot.
 *
 * <p>Both scenarios start from the same database and random seed; changing the sickness probability isolates the
 * modeled effect. Stable task keys match the separately generated IDs, and per-sprint artifacts show all three
 * schedules when a comparison fails.
 */
@Tag("UnitTest")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {
                "server.port=${test.server.port:0}",
                "spring.profiles.active=test",
                "spring.security.basic.enabled=false"// Disable basic authentication for these tests
        }
)
@AutoConfigureMockMvc
@AutoConfigureTestRestTemplate
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
public class SickLeaveSimulationIT extends AbstractKeycloakUiTestUtil {
    @Autowired
    private H2DatabaseStateManager     databaseStateManager;
    @Autowired
    private GanttBurndownChartService  ganttBurndownChartService;
    @Autowired
    private SickLeaveImpactContributor sickLeaveImpactContributor;
    @TempDir
    private Path                       temporaryDirectory;

    private void compareReplayWithReference(RandomCase randomCase, Map<String, Sprint> referenceSprints,
                                            Map<String, Sprint> sickLeaveSprints,
                                            Path outputDirectory) throws Exception {
        Files.createDirectories(outputDirectory);
        Map<String, SickLeaveSimulationImpact> simulationImpacts = new LinkedHashMap<>();

        // Generate every report before assertions so a mismatch does not hide another sprint's diagnostics.
        for (Sprint original : sickLeaveSprints.values().stream()
                .sorted(Comparator.comparing(Sprint::getName)).toList()) {
            String                    sprintName       = original.getName();
            LocalDateTime             now              = randomCase.getNow().toLocalDateTime();
            SickLeaveSimulationImpact simulationImpact = sickLeaveImpactContributor.evaluateWithSimulation(original, now);
            simulationImpacts.put(sprintName, simulationImpact);
            SimulatorUtil.writeSimulationReport(referenceSprints.get(sprintName), original,
                    simulationImpact, simulationImpact.replayResult(), now, outputDirectory, ganttBurndownChartService,
                    "0-percent-sick-leave", "100-percent-sick-leave",
                    () -> ContributorUtil.applySickLeaveReplayToSprint(original, simulationImpact.replayResult(), now));
        }

        // Independently recalculate metrics instead of reusing the contributor's calculations as the test oracle.
        boolean observedShift = false;
        for (String sprintName : sickLeaveSprints.keySet().stream().sorted().toList()) {
            Sprint                    reference           = referenceSprints.get(sprintName);
            Sprint                    original            = sickLeaveSprints.get(sprintName);
            SickLeaveSimulationImpact simulationImpact    = simulationImpacts.get(sprintName);
            LocalDateTime             now                 = randomCase.getNow().toLocalDateTime();
            Map<String, Task> referenceTasks = new HashMap<>();
            reference.getTasks().forEach(task -> referenceTasks.put(task.getKey(), task));
            for (Task task : original.getTasks()) {
                if (!task.isTask() || !task.isImpactOnCost()) {
                    continue;
                }
                Task expected = referenceTasks.get(task.getKey());
                assertNotNull(expected, sprintName + " task " + task.getKey());
                var replay = simulationImpact.replayResult().tasksById().get(task.getId());
                assertNotNull(replay, sprintName + " replay task " + task.getKey());
                assertEquals(expected.getTimeSpent(), replay.timeSpent(), task.getKey() + " worked");
                assertEquals(expected.getRemainingEstimate(), replay.remainingEstimate(), task.getKey() + " remaining");
                assertEquals(expected.getWorklogs().stream()
                                .map(worklog -> worklog.getStart().toLocalDate() + ":" + worklog.getTimeSpent()).toList(),
                        replay.worklogs().stream()
                                .map(worklog -> worklog.start().toLocalDate() + ":" + worklog.timeSpent()).toList(),
                        task.getKey() + " worklogs");
                if (!expected.getWorklogs().isEmpty() && !task.getWorklogs().isEmpty()) {
                    observedShift |= !expected.getWorklogs().getFirst().getStart().toLocalDate()
                            .equals(task.getWorklogs().getFirst().getStart().toLocalDate())
                            || !expected.getWorklogs().getLast().getStart().toLocalDate()
                            .equals(task.getWorklogs().getLast().getStart().toLocalDate());
                }
            }
            DelayMetrics originalMetrics = delayMetrics(original, now);
            assertEquals(originalMetrics.effortDelay(), simulationImpact.effortDelayWithSickLeave(), "Original effort delay should use the Quality Board calculation for sprint " + sprintName);
            assertEquals(originalMetrics.scheduleDelay(), simulationImpact.scheduleDelayWithSickLeave(), "Original schedule delay should use the active or completed sprint calculation for sprint " + sprintName);
            if ("Berlin".equals(sprintName)) {
                assertEquals(Duration.ZERO, simulationImpact.sickLeaveEffortDelay(),
                        "A completed sprint should retain zero effort-delay contribution");
                assertEquals(Duration.ofHours(60), simulationImpact.scheduleDelayWithSickLeave(),
                        "Berlin's sick-leave sprint should be eight working days late");
                assertEquals(Duration.ZERO, simulationImpact.scheduleDelayWithoutSickLeave(),
                        "Berlin's sickness-free replay should finish before the planned end");
                assertEquals(Duration.ofHours(60), simulationImpact.sickLeaveScheduleDelay(),
                        "Berlin's schedule-delay contribution should reflect its late completion");
            }
            DelayMetrics referenceMetrics = delayMetrics(reference, now);
            // Apply the replay again only to verify the reported metrics against the independent calculation.
            try (AppliedReplay ignored = ContributorUtil.applySickLeaveReplayToSprint(
                    original, simulationImpact.replayResult(), now)) {
                DelayMetrics replayMetrics = delayMetrics(original, now);
                assertEquals(simulationImpact.effortDelayWithoutSickLeave(), replayMetrics.effortDelay(),
                        "Replayed effort delay should use the Quality Board calculation for sprint " + sprintName);
                assertEquals(simulationImpact.scheduleDelayWithoutSickLeave(), replayMetrics.scheduleDelay(),
                        "Replayed schedule delay should use the Quality Board calculation for sprint " + sprintName);
                assertEquals(referenceMetrics.effortDelay(), replayMetrics.effortDelay(),
                        "Sickness-free replay should match reference effort delay for sprint " + sprintName);
                assertEquals(referenceMetrics.scheduleDelay(), replayMetrics.scheduleDelay(),
                        "Sickness-free replay should match reference schedule delay for sprint " + sprintName);
            }
            assertTrue(observedShift, "The fixture must exercise a sick-leave worklog shift");
            assertEquals(difference(simulationImpact.effortDelayWithSickLeave(),
                            simulationImpact.effortDelayWithoutSickLeave()),
                    simulationImpact.sickLeaveEffortDelay(),
                    "Effort-delay contribution should be original minus replay for sprint " + sprintName);
            assertEquals(difference(simulationImpact.scheduleDelayWithSickLeave(),
                            simulationImpact.scheduleDelayWithoutSickLeave()),
                    simulationImpact.sickLeaveScheduleDelay(),
                    "Schedule-delay contribution should be original minus replay for sprint " + sprintName);
        }
    }

    private DelayMetrics delayMetrics(Sprint sprint, LocalDateTime now) {
        sprint.recalculate(now);
        Duration estimation = DateUtil.add(sprint.getWorked(), sprint.getRemaining());
        Duration effortDelay = ReportUtil.calculateManDelay(sprint.getStart(), now, sprint.getEnd(),
                sprint.getWorked(), estimation);
        Duration scheduleDelay;
        if (sprint.isClosed() || (sprint.getRemaining() != null && sprint.getRemaining().isZero())) {
            scheduleDelay = ReportUtil.calculateCompletedSprintScheduleDelay(sprint.getEnd(), sprint.getReleaseDate());
        } else {
            scheduleDelay = ReportUtil.calculateWorkDaysMillisecondsDelay(sprint.getStart(), now, sprint.getEnd(),
                    sprint.getWorked(), sprint.getOriginalEstimation(), estimation, sprint.getRemaining());
        }
        return new DelayMetrics(effortDelay, scheduleDelay);
    }

    private Duration difference(Duration withSickLeave, Duration withoutSickLeave) {
        return withSickLeave == null || withoutSickLeave == null
                ? null : withSickLeave.minus(withoutSickLeave);
    }

    /**
     * Verifies sickness-free replay worklogs and delay metrics against a seeded no-sickness snapshot.
     *
     * @param randomCase synthetic sprint configuration used for both snapshots
     * @param testInfo   current test metadata used by the fixture generator
     * @throws Exception if snapshot creation or data loading fails
     */
    @ParameterizedTest
    @MethodSource("de.bushnaq.abdalla.kassandra.ui.RandomCases#listRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void replayMatchesSicknessFreeReference(RandomCase randomCase, TestInfo testInfo) throws Exception {
        //init
        // Keep the existing snapshot and report paths after harmonizing the test method's name.
        String testMethodName = "testSickLeaveImpactAgainstZeroUnderestimation-sick-leave-impact-" + randomCase.getTestCaseIndex();
        TestInfoUtil.setTestMethod(testInfo, testMethodName);
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(this.getClass().getName(), testMethodName);
        Path testOutputDirectory = Path.of("test-results", getClass().getSimpleName(),
                safeFileName(testMethodName));
        Files.createDirectories(testOutputDirectory);
        // Save the clean post-Keycloak fixture so each scenario starts without the other scenario's data.
        Path initialDatabaseSnapshot = SimulatorUtil.createInitialDatabaseSnapshot(databaseStateManager, temporaryDirectory, "sick-leave-impact-baseline-");

        SimulatorUtil.restoreInitialDatabaseSnapshot(databaseStateManager, entityManager, initialDatabaseSnapshot);

        // Generate the reference first without sick leave, keeping the original seed and all other data settings.
        RandomCase reference = randomCase.withProbabilities(builder -> builder.sickSprintProbability(0f).overrunProbability(0f));
        // Keep the actual sickness-free worklogs in memory as the expected replay result.
        generateProductsIfNeeded(testInfo, reference, true);
        Map<String, Sprint> referenceEvaluations = SimulatorUtil.loadStartedSprints(SecurityContextHolder.getContext().getAuthentication(),
                reference.getNow().toLocalDateTime(), peg.sprintApi, peg.userApi, peg.taskApi, peg.worklogApi);

        // Restore the clean database before generating the sick-leave scenario.
        SimulatorUtil.restoreInitialDatabaseSnapshot(databaseStateManager, entityManager, initialDatabaseSnapshot);
        peg.eg.init();
        peg.nameGenerator = new NameGenerator();
        peg.getOffDays().clear();

        // Generate the same seeded data with sick leave on every eligible sprint.
        RandomCase sickLeaveCase = randomCase.withProbabilities(builder -> builder.sickSprintProbability(1f).overrunProbability(0f));
        generateProductsIfNeeded(testInfo, sickLeaveCase, true);
        Map<String, Sprint> sickLeaveEvaluations = SimulatorUtil.loadStartedSprints(SecurityContextHolder.getContext().getAuthentication(),
                sickLeaveCase.getNow().toLocalDateTime(), peg.sprintApi, peg.userApi, peg.taskApi, peg.worklogApi);
        assertEquals(referenceEvaluations.keySet(), sickLeaveEvaluations.keySet(), "Both snapshots should contain the same sprints");
        // Replay sick-snapshot worklogs with sickness removed and emit paired diagnostics before asserting equality.
        compareReplayWithReference(sickLeaveCase, referenceEvaluations, sickLeaveEvaluations, testOutputDirectory);
    }

    private record DelayMetrics(Duration effortDelay, Duration scheduleDelay) {
    }

}
