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

package de.bushnaq.abdalla.kassandra.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.rest.api.SprintApi;
import de.bushnaq.abdalla.kassandra.rest.api.TaskApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.rest.api.WorklogApi;
import de.bushnaq.abdalla.kassandra.service.GanttBurndownChartService;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.AppliedReplay;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.ReplayResult;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.TaskReplay;
import de.bushnaq.abdalla.util.date.DateUtil;
import de.bushnaq.abdalla.util.date.ReportUtil;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Slf4j
public final class SimulatorUtil {
    private static final double       CHART_VISUAL_SCALE = 2.0;
    private static final ObjectMapper JSON_MAPPER        = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(SerializationFeature.WRITE_DURATIONS_AS_TIMESTAMPS);

    private SimulatorUtil() {
    }

    /**
     * Exports a database snapshot and moves it into the supplied temporary directory.
     *
     * @param databaseStateManager database snapshot exporter
     * @param temporaryDirectory   directory for the retained snapshot
     * @param snapshotNamePrefix   prefix used to identify the exported snapshot
     * @return the path to the retained snapshot
     * @throws IOException if the snapshot cannot be moved into the temporary directory
     */
    public static Path createInitialDatabaseSnapshot(H2DatabaseStateManager databaseStateManager,
                                                     Path temporaryDirectory, String snapshotNamePrefix)
            throws IOException {
        Files.createDirectories(temporaryDirectory);
        String snapshotName = snapshotNamePrefix + UUID.randomUUID();
        Path exported = Path.of(databaseStateManager.exportDatabaseSnapshot(snapshotName));
        Path temporary = temporaryDirectory.resolve(exported.getFileName());
        return Files.move(exported, temporary, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Restores a database snapshot after clearing the persistence context.
     *
     * @param databaseStateManager database snapshot importer
     * @param entityManager         persistence context to clear before and after import
     * @param snapshot              snapshot file to import
     * @throws IllegalStateException if the snapshot cannot be restored
     */
    public static void restoreInitialDatabaseSnapshot(H2DatabaseStateManager databaseStateManager,
                                                       EntityManager entityManager, Path snapshot) {
        entityManager.clear();
        if (!databaseStateManager.importDatabaseSnapshot(snapshot.toString())) {
            throw new IllegalStateException("Could not restore database snapshot from: " + snapshot);
        }
        entityManager.clear();
    }

    /**
     * Appends a CSV row with every value escaped and quoted.
     *
     * @param csv    destination buffer
     * @param values values to append as columns
     */
    public static void appendCsvRow(StringBuilder csv, Object... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                csv.append(',');
            }
            csv.append('"');
            if (values[i] != null) {
                csv.append(values[i].toString().replace("\"", "\"\""));
            }
            csv.append('"');
        }
        csv.append(System.lineSeparator());
    }

    /**
     * Appends a summary row containing the sprint's current effort and schedule delays.
     *
     * @param csv    destination buffer
     * @param sprint sprint to summarize
     * @param now    timestamp at which to calculate the delays
     */
    public static void appendSprintSummaryRow(StringBuilder csv, Sprint sprint, LocalDateTime now) {
        sprint.recalculate(now);
        Duration estimation = DateUtil.add(sprint.getWorked(), sprint.getRemaining());
        String currentEffortDelay = ReportUtil.calcualteManDelayString(sprint.getStart(), now, sprint.getEnd(),
                sprint.getWorked(), estimation);
        Duration scheduleDelay;
        if (sprint.isClosed() || (sprint.getRemaining() != null && sprint.getRemaining().isZero())) {
            scheduleDelay = ReportUtil.calculateCompletedSprintScheduleDelay(sprint.getEnd(), sprint.getReleaseDate());
        } else {
            scheduleDelay = ReportUtil.calculateWorkDaysMillisecondsDelay(sprint.getStart(), now, sprint.getEnd(),
                    sprint.getWorked(), sprint.getOriginalEstimation(), estimation, sprint.getRemaining());
        }
        String currentScheduleDelay = DateUtil.createDurationString(scheduleDelay, false, true, false);
        appendCsvRow(csv, sprint.getName(), "NA", sprint.getStart(), sprint.getEnd(), "",
                currentEffortDelay, currentScheduleDelay);
    }

    /**
     * Returns the first non-null worklog date for a task.
     *
     * @param task task whose worklogs are inspected
     * @return the first date, or {@code null} if the task has no dated worklogs
     */
    public static LocalDate firstWorklogDate(Task task) {
        return task.getWorklogs().stream()
                .map(Worklog::getStart)
                .filter(Objects::nonNull)
                .map(LocalDateTime::toLocalDate)
                .min(LocalDate::compareTo)
                .orElse(null);
    }

    /**
     * Generates one chart for each sprint in name order.
     *
     * @param scenarioFolder  scenario label appended to each chart filename
     * @param sprints         sprints to render
     * @param service         chart service used by the generator
     * @param outputDirectory directory for generated chart files
     * @param visualScale     chart rendering scale
     * @throws Exception if the output directory cannot be created or chart generation fails
     */
    public static void generateScenarioCharts(String scenarioFolder, Collection<Sprint> sprints,
                                              GanttBurndownChartService service, Path outputDirectory,
                                              double visualScale) throws Exception {
        Files.createDirectories(outputDirectory);
        GanttGenerator chartGenerator = new GanttGenerator(service);
        for (Sprint sprint : sprints.stream().sorted(Comparator.comparing(Sprint::getName)).toList()) {
            String chartName = safeFileName(sprint.getName()) + "-" + scenarioFolder;
            chartGenerator.generateGanttBurndownChart(sprint, outputDirectory.toString(), chartName,
                    visualScale, false);
        }
    }

    /**
     * Writes the same per-sprint diagnostics for each counterfactual simulation.
     *
     * <p>Independently generated snapshots have different IDs, so stable task keys align reference and replay rows.
     * Charts and the replay summary temporarily apply the replay; closing the handle restores the observed sprint.
     * The original, reference and replay worklogs remain separate to reveal where the schedules diverge.
     *
     * @param reference         independently generated reference sprint
     * @param original          observed sprint used as replay input
     * @param impact            scenario-specific result to serialize
     * @param replay            replay worklogs and task states
     * @param now               reporting timestamp
     * @param outputDirectory   parent directory containing one directory per sprint
     * @param chartService      service used to generate Gantt/burndown charts
     * @param referenceScenario reference chart filename suffix
     * @param originalScenario  observed chart filename suffix
     * @param applyReplay       applies the scenario's replay and returns its restoration handle
     * @throws Exception if the plans differ, replay data is missing, or a report cannot be generated
     */
    public static void writeSimulationReport(Sprint reference, Sprint original, Object impact, ReplayResult replay,
                                             LocalDateTime now, Path outputDirectory,
                                             GanttBurndownChartService chartService, String referenceScenario,
                                             String originalScenario, Supplier<AppliedReplay> applyReplay) throws Exception {
        String sprintName      = original.getName();
        Path   sprintDirectory = outputDirectory.resolve(safeFileName(sprintName));
        Files.createDirectories(sprintDirectory);
        Map<String, Task> referenceTasks = reference.getTasks().stream()
                .collect(Collectors.toMap(Task::getKey, Function.identity()));
        Map<String, Task> originalTasks = original.getTasks().stream()
                .collect(Collectors.toMap(Task::getKey, Function.identity()));
        if (!referenceTasks.keySet().equals(originalTasks.keySet())) {
            throw new IllegalStateException("Task plans differ for sprint '" + sprintName + "'.");
        }

        StringBuilder              referenceCsv            = new StringBuilder();
        StringBuilder              simulationCsv           = new StringBuilder();
        Map<String, List<Worklog>> replayWorklogsByTaskKey = new LinkedHashMap<>();
        appendCsvRow(referenceCsv, "sprint-id", "task-id", "start", "end", "progress",
                "current-effort-delay", "current-schedule-delay");
        appendCsvRow(simulationCsv, "sprint-id", "task-id", "start", "end", "progress",
                "current-effort-delay", "current-schedule-delay");
        for (String key : originalTasks.keySet().stream().sorted().toList()) {
            Task       referenceTask = referenceTasks.get(key);
            TaskReplay taskReplay    = replay.tasksById().get(originalTasks.get(key).getId());
            if (taskReplay == null) {
                throw new IllegalStateException("Replay did not return task '" + key + "' in sprint '" + sprintName + "'.");
            }
            appendCsvRow(referenceCsv, sprintName, key, firstWorklogDate(referenceTask),
                    lastWorklogDate(referenceTask), progressPercent(referenceTask.getProgress()), "", "");
            appendCsvRow(simulationCsv, sprintName, key, taskReplay.firstWorklogDate(),
                    taskReplay.lastWorklogDate(), progressPercent(taskReplay.progress()), "", "");
            replayWorklogsByTaskKey.put(key, taskReplay.worklogs().stream().map(row -> {
                Worklog worklog = new Worklog();
                worklog.setStart(row.start());
                worklog.setTimeSpent(row.timeSpent());
                worklog.setTimeRemainingEstimate(row.remainingEstimate());
                return worklog;
            }).toList());
        }

        Files.writeString(sprintDirectory.resolve("sprint-simulation-impact.json"),
                JSON_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(impact), StandardCharsets.UTF_8);
        appendSprintSummaryRow(referenceCsv, reference, now);
        generateScenarioCharts(referenceScenario, List.of(reference), chartService, sprintDirectory, CHART_VISUAL_SCALE);
        generateScenarioCharts(originalScenario, List.of(original), chartService, sprintDirectory, CHART_VISUAL_SCALE);
        try (AppliedReplay ignored = applyReplay.get()) {
            appendSprintSummaryRow(simulationCsv, original, now);
            generateScenarioCharts("simulation", List.of(original), chartService, sprintDirectory, CHART_VISUAL_SCALE);
        }
        Files.writeString(sprintDirectory.resolve("reference.csv"), referenceCsv, StandardCharsets.UTF_8);
        Files.writeString(sprintDirectory.resolve("simulation.csv"), simulationCsv, StandardCharsets.UTF_8);

        for (User user : original.getUserMap().values().stream().sorted(Comparator.comparing(User::getName)).toList()) {
            writeUserWorklogComparison(user, reference, original, replayWorklogsByTaskKey, sprintDirectory);
            StringBuilder originalCsv = new StringBuilder();
            original.getTasks().stream().filter(task -> isAssignedTo(task, user.getName()))
                    .sorted(Comparator.comparing(Task::getKey))
                    .forEach(task -> task.getWorklogs().stream().sorted(Comparator.comparing(Worklog::getStart))
                            .forEach(worklog -> appendCsvRow(originalCsv, "original", sprintName, user.getName(),
                                    task.getKey(), worklog.getStart(), worklog.getTimeSpent(),
                                    worklog.getTimeRemainingEstimate())));
            Path userFile = sprintDirectory.resolve(safeFileName(sprintName) + "-" + safeFileName(user.getName())
                    + "-worklogs.csv");
            Files.writeString(userFile, originalCsv, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        }
        log.info("Wrote simulation diagnostics for sprint '{}' to {}", sprintName, sprintDirectory.toAbsolutePath());
    }

    private static String progressPercent(Float progress) {
        return progress == null ? null : String.format(Locale.ROOT, "%.0f%%", progress * 100);
    }

    /**
     * Returns the last non-null worklog date for a task.
     *
     * @param task task whose worklogs are inspected
     * @return the last date, or {@code null} if the task has no dated worklogs
     */
    public static LocalDate lastWorklogDate(Task task) {
        return task.getWorklogs().stream()
                .map(Worklog::getStart)
                .filter(Objects::nonNull)
                .map(LocalDateTime::toLocalDate)
                .max(LocalDate::compareTo)
                .orElse(null);
    }

    /**
     * Checks whether a user has a sick leave day overlapping a sprint's scheduled date range.
     *
     * @param user   user whose off days are checked
     * @param sprint sprint whose date range is checked
     * @return {@code true} if a sick leave overlaps the sprint
     */
    public static boolean hasSickLeaveDuringSprint(User user, Sprint sprint) {
        Objects.requireNonNull(user, "user");
        Objects.requireNonNull(sprint, "sprint");
        if (sprint.getStart() == null || sprint.getEnd() == null || user.getOffDays() == null) {
            return false;
        }

        LocalDate sprintStart = sprint.getStart().toLocalDate();
        LocalDate sprintEnd = sprint.getEnd().toLocalDate();
        return user.getOffDays().stream()
                .filter(Objects::nonNull)
                .filter(offDay -> offDay.getType() == OffDayType.SICK)
                .filter(offDay -> offDay.getFirstDay() != null && offDay.getLastDay() != null)
                .anyMatch(offDay -> !offDay.getLastDay().isBefore(sprintStart)
                        && !offDay.getFirstDay().isAfter(sprintEnd));
    }

    /**
     * Writes a reference-versus-replay worklog CSV for one user in one sprint.
     *
     * @param user                    user whose worklogs are written
     * @param referenceSprint         independently generated reference sprint
     * @param originalSprint          sprint used as replay input
     * @param replayWorklogsByTaskKey replay worklogs keyed by task key
     * @param outputDirectory         destination directory
     * @throws IOException           if the output directory or CSV file cannot be written
     * @throws IllegalStateException if replay data is missing for a matching task
     */
    public static void writeUserWorklogComparison(User user, Sprint referenceSprint, Sprint originalSprint,
                                                  Map<String, List<Worklog>> replayWorklogsByTaskKey,
                                                  Path outputDirectory) throws IOException {
        String        userName   = user.getName();
        String        sprintName = originalSprint.getName();
        StringBuilder csv        = new StringBuilder();
        appendCsvRow(csv, "version", "sprint-id", "user", "task-id", "worklog-start", "time-spent",
                "remaining-estimate");

        referenceSprint.getTasks().stream()
                .filter(task -> isAssignedTo(task, userName))
                .sorted(Comparator.comparing(Task::getKey))
                .forEach(task -> task.getWorklogs().stream()
                        .sorted(Comparator.comparing(Worklog::getStart))
                        .forEach(worklog -> appendCsvRow(csv, "reference", sprintName, userName, task.getKey(),
                                worklog.getStart(), worklog.getTimeSpent(), worklog.getTimeRemainingEstimate())));

        for (Task task : originalSprint.getTasks().stream()
                .filter(candidate -> isAssignedTo(candidate, userName))
                .sorted(Comparator.comparing(Task::getKey)).toList()) {
            List<Worklog> replayWorklogs = replayWorklogsByTaskKey.get(task.getKey());
            if (replayWorklogs == null) {
                throw new IllegalStateException("Replay did not return task '" + task.getKey() + "' in sprint '"
                        + sprintName + "'.");
            }
            replayWorklogs.stream()
                    .sorted(Comparator.comparing(Worklog::getStart))
                    .forEach(worklog -> appendCsvRow(csv, "simulation", sprintName, userName, task.getKey(),
                            worklog.getStart(), worklog.getTimeSpent(), worklog.getTimeRemainingEstimate()));
        }

        Files.createDirectories(outputDirectory);
        Path outputFile = outputDirectory.resolve(safeFileName(sprintName) + "-" + safeFileName(userName)
                + "-worklogs.csv");
        Files.writeString(outputFile, csv, StandardCharsets.UTF_8);
        log.info("Wrote {} reference/simulation worklogs for sprint '{}' to {}", userName, sprintName,
                outputFile.toAbsolutePath());
    }

    /**
     * Loads and initializes all data required to work with a sprint.
     *
     * @param authentication authentication propagated to asynchronous API requests
     * @param sprintId       ID of the sprint to load
     * @param sprintApi      API used to load the sprint
     * @param userApi        API used to load sprint users
     * @param taskApi        API used to load sprint tasks
     * @param worklogApi     API used to load sprint worklogs
     * @return the initialized sprint
     * @throws InterruptedException if loading is interrupted
     * @throws ExecutionException   if an asynchronous API request fails
     */
    public static Sprint loadSprintData(Authentication authentication, UUID sprintId, SprintApi sprintApi,
                                        UserApi userApi, TaskApi taskApi, WorklogApi worklogApi)
            throws InterruptedException, ExecutionException {
        long time = System.currentTimeMillis();
        CompletableFuture<Sprint> sprintFuture = supplyWithAuthentication(authentication, () -> {
            Sprint sprint = sprintApi.getById(sprintId);
            sprint.initialize();
            return sprint;
        });
        CompletableFuture<List<User>> usersFuture = supplyWithAuthentication(authentication,
                () -> userApi.getAll(sprintId));
        CompletableFuture<List<Task>> tasksFuture = supplyWithAuthentication(authentication,
                () -> taskApi.getAll(sprintId));
        CompletableFuture<List<Worklog>> worklogsFuture = supplyWithAuthentication(authentication,
                () -> worklogApi.getAll(sprintId));

        Sprint sprint = sprintFuture.get();
        log.info("sprint loaded and initialized in {} ms", System.currentTimeMillis() - time);
        time = System.currentTimeMillis();
        sprint.initUserMap(usersFuture.get());
        sprint.initTaskMap(tasksFuture.get(), worklogsFuture.get());
        log.info("sprint user, task and worklog maps initialized in {} ms", System.currentTimeMillis() - time);
        sprint.recalculate(ParameterOptions.getLocalNow());
        return sprint;
    }

    /**
     * Loads every sprint except the backlog and initializes each sprint's task and user data.
     *
     * @param authentication authentication propagated to asynchronous API requests
     * @param sprintApi      API used to list sprints
     * @param userApi        API used to load sprint users
     * @param taskApi        API used to load sprint tasks
     * @param worklogApi     API used to load sprint worklogs
     * @return the loaded, initialized sprints
     * @throws InterruptedException if loading is interrupted
     * @throws ExecutionException   if an asynchronous API request fails
     */
    public static List<Sprint> loadSprints(Authentication authentication, SprintApi sprintApi, UserApi userApi,
                                           TaskApi taskApi, WorklogApi worklogApi)
            throws InterruptedException, ExecutionException {
        List<Sprint> sprints = new ArrayList<>();
        for (Sprint sprint : sprintApi.getAll()) {
            if (!sprint.getName().equals(DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME)) {
                sprints.add(loadSprintData(authentication, sprint.getId(), sprintApi, userApi, taskApi, worklogApi));
            }
        }
        return sprints;
    }

    /**
     * Loads initialized non-backlog sprints that have started by the comparison cutoff, indexed by name.
     *
     * @param authentication authentication propagated to asynchronous API requests
     * @param now comparison cutoff
     * @param sprintApi API used to list sprints
     * @param userApi API used to load sprint users
     * @param taskApi API used to load sprint tasks
     * @param worklogApi API used to load sprint worklogs
     * @return started sprints indexed by name
     * @throws InterruptedException if loading is interrupted
     * @throws ExecutionException if an asynchronous API request fails
     */
    public static Map<String, Sprint> loadStartedSprints(Authentication authentication, LocalDateTime now,
                                                          SprintApi sprintApi, UserApi userApi, TaskApi taskApi,
                                                          WorklogApi worklogApi)
            throws InterruptedException, ExecutionException {
        Map<String, Sprint> result = new LinkedHashMap<>();
        for (Sprint sprint : loadSprints(authentication, sprintApi, userApi, taskApi, worklogApi)) {
            if (sprint.getStart() != null && !sprint.getStart().isAfter(now)) {
                result.put(sprint.getName(), sprint);
            }
        }
        return result;
    }

    /**
     * Replaces characters that are unsafe or unsuitable in filenames with underscores.
     *
     * @param name filename value to sanitize
     * @return a filename-safe value
     */
    public static String safeFileName(String name) {
        return name.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static boolean isAssignedTo(Task task, String userName) {
        return task.getAssignedUser() != null && Objects.equals(task.getAssignedUser().getName(), userName);
    }

    private static <T> CompletableFuture<T> supplyWithAuthentication(Authentication authentication,
                                                                     Supplier<T> supplier) {
        return CompletableFuture.supplyAsync(() -> {
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            try {
                return supplier.get();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }
}
