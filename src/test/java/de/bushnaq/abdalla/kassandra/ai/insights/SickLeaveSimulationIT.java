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
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.dto.Worklog;
import de.bushnaq.abdalla.kassandra.service.GanttBurndownChartService;
import de.bushnaq.abdalla.kassandra.service.SickLeaveImpactContributor;
import de.bushnaq.abdalla.kassandra.service.SprintImpact;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.util.*;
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

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static de.bushnaq.abdalla.kassandra.util.SimulatorUtil.appendCsvRow;
import static de.bushnaq.abdalla.kassandra.util.SimulatorUtil.appendSprintSummaryRow;
import static de.bushnaq.abdalla.kassandra.util.SimulatorUtil.firstWorklogDate;
import static de.bushnaq.abdalla.kassandra.util.SimulatorUtil.lastWorklogDate;
import static de.bushnaq.abdalla.kassandra.util.SimulatorUtil.safeFileName;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Test class for SprintInsightsGenerator.
 * Demonstrates how to use the AI-powered sprint analysis functionality.
 */
@Tag("AiUnitTest")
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
    private static final double                     CHART_VISUAL_SCALE = 2.0;
    @Autowired
    private              H2DatabaseStateManager     databaseStateManager;
    @Autowired
    private              GanttBurndownChartService  ganttBurndownChartService;
    @Autowired
    private              SickLeaveImpactContributor sickLeaveImpactContributor;
    @Autowired
    private              SprintInsightsGenerator    sprintInsightsGenerator;
    @TempDir
    private              Path                       temporaryDirectory;

    private void compareReplayWithReference(RandomCase randomCase, Map<String, SprintEvaluation> referenceEvaluations,
                                            Map<String, SprintEvaluation> sickLeaveEvaluations,
                                            Path outputDirectory) throws Exception {
        Files.createDirectories(outputDirectory);
        Map<String, SickLeaveWorklogSimulator.ReplayResult> replayResults        = new LinkedHashMap<>();

        // Recreate each sick-leave sprint without sickness; task keys align independently generated snapshots.
        for (SprintEvaluation sickEvaluation : sickLeaveEvaluations.values().stream()
                .sorted(Comparator.comparing(evaluation -> evaluation.sprint().getName())).toList()) {
            String           sprintName          = sickEvaluation.sprint().getName();
            SprintEvaluation referenceEvaluation = referenceEvaluations.get(sprintName);
            assertEquals(referenceEvaluation.tasksByKey().keySet(), sickEvaluation.tasksByKey().keySet(),
                    "Task plans should match for sprint " + sprintName);

            SickLeaveWorklogSimulator.ReplayResult replay = SickLeaveWorklogSimulator.replayWithoutSickLeave(
                    sickEvaluation.sprint(), randomCase.getNow().toLocalDateTime());
            replayResults.put(sprintName, replay);
        }

        // Emit a paired per-sprint comparison, keeping task rows in the same stable-key order in both CSVs.
        for (String sprintName : sickLeaveEvaluations.keySet().stream().sorted().toList()) {
            SprintEvaluation referenceEvaluation = referenceEvaluations.get(sprintName);
            SprintEvaluation sickLeaveEvaluation = sickLeaveEvaluations.get(sprintName);
            SickLeaveWorklogSimulator.ReplayResult replay = replayResults.get(sprintName);
            StringBuilder referenceCsv = new StringBuilder();
            StringBuilder simulationCsv = new StringBuilder();
            Map<String, List<Worklog>> replayWorklogsByTaskKey = new LinkedHashMap<>();
            appendCsvRow(referenceCsv, "sprint-id", "task-id", "start", "end", "progress",
                    "current-effort-delay", "current-schedule-delay");
            appendCsvRow(simulationCsv, "sprint-id", "task-id", "start", "end", "progress",
                    "current-effort-delay", "current-schedule-delay");
            for (Map.Entry<String, Task> entry : sickLeaveEvaluation.tasksByKey().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey()).toList()) {
                String taskKey = entry.getKey();
                Task sickTask = entry.getValue();
                Task referenceTask = referenceEvaluation.tasksByKey().get(taskKey);
                SickLeaveWorklogSimulator.TaskReplay taskReplay = replay.tasksById().get(sickTask.getId());
                if (taskReplay == null) {
                    throw new IllegalStateException("Replay did not return task '" + taskKey + "' in sprint '"
                            + sprintName + "'.");
                }
                appendCsvRow(referenceCsv, sprintName, taskKey, firstWorklogDate(referenceTask),
                        lastWorklogDate(referenceTask), progressPercent(referenceTask.getProgress()), "", "");
                appendCsvRow(simulationCsv, sprintName, taskKey, taskReplay.firstWorklogDate(),
                        taskReplay.lastWorklogDate(), progressPercent(taskReplay.progress()), "", "");
                List<Worklog> replayWorklogs = taskReplay.worklogs().stream().map(replayWorklog -> {
                    Worklog worklog = new Worklog();
                    worklog.setStart(replayWorklog.start());
                    worklog.setTimeSpent(replayWorklog.timeSpent());
                    worklog.setTimeRemainingEstimate(replayWorklog.remainingEstimate());
                    return worklog;
                }).toList();
                replayWorklogsByTaskKey.put(entry.getKey(), replayWorklogs);
            }

            Path sprintOutputDirectory = outputDirectory.resolve(safeFileName(sprintName));
            Files.createDirectories(sprintOutputDirectory);
            appendSprintSummaryRow(referenceCsv, referenceEvaluation.sprint(),
                    randomCase.getNow().toLocalDateTime());
            // The summary reads derived sprint totals, so temporarily apply replay state and restore it immediately.
            try (SickLeaveWorklogSimulator.AppliedReplay ignored = SickLeaveWorklogSimulator.applyToSprint(
                    sickLeaveEvaluation.sprint(), replay, randomCase.getNow().toLocalDateTime())) {
                appendSprintSummaryRow(simulationCsv, sickLeaveEvaluation.sprint(),
                        randomCase.getNow().toLocalDateTime());
            }
            Files.writeString(sprintOutputDirectory.resolve("reference.csv"), referenceCsv, StandardCharsets.UTF_8);
            Files.writeString(sprintOutputDirectory.resolve("simulation.csv"), simulationCsv, StandardCharsets.UTF_8);
            // Keep individual comparisons limited to users whose sick leave overlaps this sprint.
            for (User user : sickLeaveEvaluation.sprint().getUserMap().values().stream()
                    .sorted(Comparator.comparing(User::getName)).toList()) {
                if (SimulatorUtil.hasSickLeaveDuringSprint(user, sickLeaveEvaluation.sprint())) {
                    SimulatorUtil.writeUserWorklogComparison(user, referenceEvaluation.sprint(),
                            sickLeaveEvaluation.sprint(),
                            replayWorklogsByTaskKey, sprintOutputDirectory);
                }
            }
        }

        GanttGenerator chartGenerator = new GanttGenerator(ganttBurndownChartService);
        // Generate charts from the replayed state, with try-with-resources restoring the sick snapshot afterwards.
        for (Map.Entry<String, SickLeaveWorklogSimulator.ReplayResult> entry : replayResults.entrySet()) {
            SprintEvaluation evaluation = sickLeaveEvaluations.get(entry.getKey());
            Path sprintOutputDirectory = outputDirectory.resolve(safeFileName(entry.getKey()));
            Files.createDirectories(sprintOutputDirectory);
            try (SickLeaveWorklogSimulator.AppliedReplay ignored = SickLeaveWorklogSimulator.applyToSprint(
                    evaluation.sprint(), entry.getValue(), randomCase.getNow().toLocalDateTime())) {
                String chartName = safeFileName(entry.getKey()) + "-simulation";
                chartGenerator.generateGanttBurndownChart(evaluation.sprint(), sprintOutputDirectory.toString(),
                        chartName, CHART_VISUAL_SCALE, false);
            }
        }
    }

    private String progressPercent(Float progress) {
        return progress == null ? null : String.format(Locale.ROOT, "%.0f%%", progress * 100);
    }

    private void generateChartsForSprints(String scenarioFolder, Collection<Sprint> sprints,
                                          Path outputDirectory) throws Exception {
        for (Sprint sprint : sprints.stream().sorted(Comparator.comparing(Sprint::getName)).toList()) {
            Path sprintOutputDirectory = outputDirectory.resolve(safeFileName(sprint.getName()));
            SimulatorUtil.generateScenarioCharts(scenarioFolder, List.of(sprint), ganttBurndownChartService,
                    sprintOutputDirectory, CHART_VISUAL_SCALE);
        }
    }

    private Map<String, SprintEvaluation> evaluateSprints(RandomCase randomCase) throws Exception {
        SnapshotLogGenerator          snapshotLogGenerator = new SnapshotLogGenerator(Path.of("test-database-snapshots", randomCase.generateName() + ".log"));
        Map<String, SprintEvaluation> evaluations          = new HashMap<>();
        List<Sprint>                  sprints              = SimulatorUtil.loadSprints(SecurityContextHolder.getContext().getAuthentication(), peg.sprintApi, peg.userApi, peg.taskApi, peg.worklogApi);
        for (Sprint sprint : sprints) {
            // Future sprints have not started by the comparison cutoff and therefore have no observed work to evaluate.
            if (sprint.getStart() == null || sprint.getStart().isAfter(randomCase.getNow().toLocalDateTime())) {
                continue;
            }
            SprintImpact impact = sickLeaveImpactContributor.evaluate(sprint);
            assertEquals(snapshotLogGenerator.getSickDays(sprint.getName()), impact.sickDays(),
                    "Detected sick leave should match the snapshot log for sprint " + sprint.getName());
            // Stable task keys allow reference and sick-leave runs to be compared despite different generated IDs.
            Map<String, Task> tasksByKey = new HashMap<>();
            for (Task task : sprint.getTasks()) {
                tasksByKey.put(task.getKey(), task);
            }
            evaluations.put(sprint.getName(), new SprintEvaluation(sprint, impact, tasksByKey));
        }
        return evaluations;
    }

    /**
     * Verifies detected critical-path absences and propagated delays against the same seeded no-sickness snapshot.
     *
     * @param randomCase synthetic sprint configuration used for both snapshots
     * @param testInfo   current test metadata used by the fixture generator
     * @throws Exception if snapshot creation or data loading fails
     */
    @ParameterizedTest
    @MethodSource("de.bushnaq.abdalla.kassandra.ui.RandomCases#listRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testSickLeaveImpactAgainstZeroUnderestimation(RandomCase randomCase, TestInfo testInfo) throws Exception {
        //init
        String testMethodName = testInfo.getTestMethod().orElseThrow().getName() + "-sick-leave-impact-" + randomCase.getTestCaseIndex();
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
        RandomCase reference = randomCase.withProbabilities(builder -> builder.sickSprintProbability(0f).worklogDelayProbability(0f));
        // Keep the actual sickness-free worklogs in memory as the expected replay result.
        generateProductsIfNeeded(testInfo, reference, true);
        Map<String, SprintEvaluation> referenceEvaluations = evaluateSprints(reference);

        generateChartsForSprints("0-percent-sick-leave",
                referenceEvaluations.values().stream().map(SprintEvaluation::sprint).toList(), testOutputDirectory);

        // Restore the clean database before generating the sick-leave scenario.
        SimulatorUtil.restoreInitialDatabaseSnapshot(databaseStateManager, entityManager, initialDatabaseSnapshot);
        peg.eg.init();
        peg.nameGenerator = new NameGenerator();
        peg.getOffDays().clear();

        // Generate the same seeded data with sick leave on every eligible sprint.
        RandomCase sickLeaveCase = randomCase.withProbabilities(builder -> builder.sickSprintProbability(1f).worklogDelayProbability(0f));
        generateProductsIfNeeded(testInfo, sickLeaveCase, true);
        Map<String, SprintEvaluation> sickLeaveEvaluations = evaluateSprints(sickLeaveCase);
        assertEquals(referenceEvaluations.keySet(), sickLeaveEvaluations.keySet(), "Both snapshots should contain the same sprints");
        generateChartsForSprints("100-percent-sick-leave",
                sickLeaveEvaluations.values().stream().map(SprintEvaluation::sprint).toList(), testOutputDirectory);

        // Replay sick-snapshot worklogs with sickness removed and emit paired diagnostics before asserting equality.
        compareReplayWithReference(sickLeaveCase, referenceEvaluations, sickLeaveEvaluations, testOutputDirectory);
    }

}
