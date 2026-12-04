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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.dto.Worklog;
import de.bushnaq.abdalla.kassandra.service.GanttBurndownChartService;
import de.bushnaq.abdalla.kassandra.service.insights.OverrunImpactContributor;
import de.bushnaq.abdalla.kassandra.service.insights.OverrunSimulationImpact;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.AppliedReplay;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.SickLeaveWorklogSimulator;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.TaskReplay;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.util.H2DatabaseStateManager;
import de.bushnaq.abdalla.kassandra.util.NameGenerator;
import de.bushnaq.abdalla.kassandra.util.RandomCase;
import de.bushnaq.abdalla.kassandra.util.SimulatorUtil;
import de.bushnaq.abdalla.kassandra.util.TestInfoUtil;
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

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Compares a maximum-capped seeded reference with an overrun-free replay of the same generated sprints.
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
    private static final double CHART_VISUAL_SCALE = 2.0;
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(SerializationFeature.WRITE_DURATIONS_AS_TIMESTAMPS);
    @Autowired
    private H2DatabaseStateManager databaseStateManager;
    @Autowired
    private OverrunImpactContributor overrunImpactContributor;
    @Autowired
    private GanttBurndownChartService ganttBurndownChartService;
    @TempDir
    private Path temporaryDirectory;

    /**
     * Checks replayed delay metrics against the capped seeded reference.
     *
     * @param randomCase shared synthetic generation settings
     * @param testInfo current test metadata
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
        Path initial = SimulatorUtil.createInitialDatabaseSnapshot(databaseStateManager, temporaryDirectory, "overrun-baseline-");
        SimulatorUtil.restoreInitialDatabaseSnapshot(databaseStateManager, entityManager, initial);

        RandomCase uncapped = randomCase.withProbabilities(builder -> builder.sickSprintProbability(0f)
                .overrunProbability(1f).capOverrunAtMaximum(false));
        generateProductsIfNeeded(testInfo, uncapped);
        Map<String, Sprint> actual = loadSprints(uncapped.getNow().toLocalDateTime());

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
        Map<String, Sprint> reference = loadSprints(capped.getNow().toLocalDateTime());
        assertEquals(reference.keySet(), actual.keySet());
        LocalDateTime now = randomCase.getNow().toLocalDateTime();
        Path outputDirectory = Path.of("test-results", getClass().getSimpleName(), SimulatorUtil.safeFileName(methodName));
        Map<String, OverrunSimulationImpact> impacts = new LinkedHashMap<>();
        for (String name : reference.keySet().stream().sorted().toList()) {
            OverrunSimulationImpact impact = overrunImpactContributor.evaluateWithSimulation(actual.get(name), now);
            impacts.put(name, impact);
            writeSprintReport(reference.get(name), actual.get(name), impact, now, outputDirectory);
        }
        for (String name : reference.keySet().stream().sorted().toList()) {
            Metrics expected = metrics(reference.get(name), now);
            OverrunSimulationImpact impact = impacts.get(name);
            String diagnostics = describe(reference.get(name), actual.get(name), impact);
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

    private void writeSprintReport(Sprint reference, Sprint actual, OverrunSimulationImpact impact,
                                   LocalDateTime now, Path outputDirectory) throws Exception {
        String sprintName = actual.getName();
        Path sprintDirectory = outputDirectory.resolve(SimulatorUtil.safeFileName(sprintName));
        Files.createDirectories(sprintDirectory);
        Map<String, Task> referenceTasks = reference.getTasks().stream()
                .collect(Collectors.toMap(Task::getKey, task -> task));
        Map<String, Task> actualTasks = actual.getTasks().stream()
                .collect(Collectors.toMap(Task::getKey, task -> task));
        assertEquals(referenceTasks.keySet(), actualTasks.keySet(), "Task plans should match for sprint " + sprintName);
        StringBuilder referenceCsv = new StringBuilder();
        StringBuilder simulationCsv = new StringBuilder();
        Map<String, List<Worklog>> replayWorklogsByTaskKey = new LinkedHashMap<>();
        SimulatorUtil.appendCsvRow(referenceCsv, "sprint-id", "task-id", "start", "end", "progress",
                "current-effort-delay", "current-schedule-delay");
        SimulatorUtil.appendCsvRow(simulationCsv, "sprint-id", "task-id", "start", "end", "progress",
                "current-effort-delay", "current-schedule-delay");
        for (String key : actualTasks.keySet().stream().sorted().toList()) {
            Task referenceTask = referenceTasks.get(key);
            TaskReplay replay = impact.replayResult().tasksById().get(actualTasks.get(key).getId());
            if (replay == null) {
                throw new IllegalStateException("Replay did not return task '" + key + "' in sprint '" + sprintName + "'.");
            }
            SimulatorUtil.appendCsvRow(referenceCsv, sprintName, key, SimulatorUtil.firstWorklogDate(referenceTask),
                    SimulatorUtil.lastWorklogDate(referenceTask), progressPercent(referenceTask.getProgress()), "", "");
            SimulatorUtil.appendCsvRow(simulationCsv, sprintName, key, replay.firstWorklogDate(),
                    replay.lastWorklogDate(), progressPercent(replay.progress()), "", "");
            replayWorklogsByTaskKey.put(key, replay.worklogs().stream().map(row -> {
                Worklog worklog = new Worklog();
                worklog.setStart(row.start());
                worklog.setTimeSpent(row.timeSpent());
                worklog.setTimeRemainingEstimate(row.remainingEstimate());
                return worklog;
            }).toList());
        }
        Files.writeString(sprintDirectory.resolve("sprint-simulation-impact.json"),
                JSON_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(impact), StandardCharsets.UTF_8);
        SimulatorUtil.appendSprintSummaryRow(referenceCsv, reference, now);
        SimulatorUtil.generateScenarioCharts("maximum-capped-reference", List.of(reference),
                ganttBurndownChartService, sprintDirectory, CHART_VISUAL_SCALE);
        SimulatorUtil.generateScenarioCharts("original-overrun", List.of(actual),
                ganttBurndownChartService, sprintDirectory, CHART_VISUAL_SCALE);
        try (AppliedReplay ignored = SickLeaveWorklogSimulator.applyOverrunReplayToSprint(actual, impact.replayResult(), now)) {
            SimulatorUtil.appendSprintSummaryRow(simulationCsv, actual, now);
            SimulatorUtil.generateScenarioCharts("simulation", List.of(actual),
                    ganttBurndownChartService, sprintDirectory, CHART_VISUAL_SCALE);
        }
        Files.writeString(sprintDirectory.resolve("reference.csv"), referenceCsv, StandardCharsets.UTF_8);
        Files.writeString(sprintDirectory.resolve("simulation.csv"), simulationCsv, StandardCharsets.UTF_8);
        for (User user : actual.getUserMap().values().stream().sorted(Comparator.comparing(User::getName)).toList()) {
            SimulatorUtil.writeUserWorklogComparison(user, reference, actual, replayWorklogsByTaskKey, sprintDirectory);
            StringBuilder originalCsv = new StringBuilder();
            actual.getTasks().stream()
                    .filter(task -> task.getAssignedUser() != null
                            && Objects.equals(task.getAssignedUser().getName(), user.getName()))
                    .sorted(Comparator.comparing(Task::getKey))
                    .forEach(task -> task.getWorklogs().stream().sorted(Comparator.comparing(Worklog::getStart))
                            .forEach(worklog -> SimulatorUtil.appendCsvRow(originalCsv, "original", sprintName,
                                    user.getName(), task.getKey(), worklog.getStart(), worklog.getTimeSpent(),
                                    worklog.getTimeRemainingEstimate())));
            Path userFile = sprintDirectory.resolve(SimulatorUtil.safeFileName(sprintName) + "-"
                    + SimulatorUtil.safeFileName(user.getName()) + "-worklogs.csv");
            Files.writeString(userFile, originalCsv, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        }
    }

    private String progressPercent(Float progress) {
        return progress == null ? null : String.format(Locale.ROOT, "%.0f%%", progress * 100);
    }

    private String describe(Sprint reference, Sprint actual, OverrunSimulationImpact impact) {
        Map<String, Task> referenceTasks = reference.getTasks().stream()
                .collect(Collectors.toMap(Task::getKey, task -> task));
        StringBuilder text = new StringBuilder();
        for (Task task : actual.getTasks()) {
            if (!task.isTask() || !task.isImpactOnCost()) {
                continue;
            }
            Task expected = referenceTasks.get(task.getKey());
            var replay = impact.replayResult().tasksById().get(task.getId());
            text.append("\n").append(task.getKey()).append(" max=").append(task.getMaxEstimate())
                    .append(" source=").append(task.getTimeSpent()).append("+").append(task.getRemainingEstimate())
                    .append(" reference=").append(expected.getTimeSpent()).append("+").append(expected.getRemainingEstimate())
                    .append(" replay=").append(replay.timeSpent()).append("+").append(replay.remainingEstimate());
        }
        return text.toString();
    }

    private Map<String, Sprint> loadSprints(LocalDateTime now) throws Exception {
        List<Sprint> sprints = SimulatorUtil.loadSprints(SecurityContextHolder.getContext().getAuthentication(),
                peg.sprintApi, peg.userApi, peg.taskApi, peg.worklogApi);
        Map<String, Sprint> result = new LinkedHashMap<>();
        for (Sprint sprint : sprints) {
            if (sprint.getStart() != null && !sprint.getStart().isAfter(now)) {
                result.put(sprint.getName(), sprint);
            }
        }
        return result;
    }

    private Metrics metrics(Sprint sprint, LocalDateTime now) {
        sprint.recalculate(now);
        Duration estimation = DateUtil.add(sprint.getWorked(), sprint.getRemaining());
        Duration effort = ReportUtil.calculateManDelay(sprint.getStart(), now, sprint.getEnd(), sprint.getWorked(), estimation);
        Duration schedule = sprint.isClosed() || (sprint.getRemaining() != null && sprint.getRemaining().isZero())
                ? ReportUtil.calculateCompletedSprintScheduleDelay(sprint.getEnd(), sprint.getReleaseDate())
                : ReportUtil.calculateWorkDaysMillisecondsDelay(sprint.getStart(), now, sprint.getEnd(), sprint.getWorked(),
                sprint.getOriginalEstimation(), estimation, sprint.getRemaining());
        return new Metrics(effort, schedule);
    }

    private record Metrics(Duration effort, Duration schedule) {
    }
}
