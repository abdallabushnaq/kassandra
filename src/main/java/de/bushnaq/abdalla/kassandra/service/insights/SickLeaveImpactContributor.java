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

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.AppliedReplay;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.ReplayResult;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.SickLeaveWorklogSimulator;
import de.bushnaq.abdalla.util.date.DateUtil;
import de.bushnaq.abdalla.util.date.ReportUtil;
import net.sf.mpxj.ProjectCalendar;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Estimates how unplanned sick leave affects a sprint's scheduled work and its dependent tasks.
 *
 * <p>A sick-day record alone does not say whether the sprint is delayed: it may fall on a weekend, a holiday, outside
 * the task's planned dates, or on work that does not affect the critical path. Conversely, an absence that delays
 * critical work can move dependent work onto a later sick day that was not relevant on the original schedule.
 *
 * <p>The evaluation therefore works in two passes. It first finds sick days that overlap working days of eligible
 * critical tasks, establishing the absences that can start a delay. It then simulates task finishes in dependency
 * order, using calendars without sick leave as the baseline. This lets the simulation distinguish ordinary
 * non-working days from absences, propagate a predecessor's shifted finish to its successors, and apply qualifying
 * sick-day dates to work that has consequently moved. The task DTOs are not rescheduled or edited; only temporary
 * calendars are attached to the project and those are removed before returning.
 *
 * <p>The returned schedule delay is the sum of simulated delays for critical tasks, while effort delay is the sum for
 * all tasks. These are accumulated task-days, not the difference between the sprint's original and simulated finish
 * dates.
 */
@Component
public class SickLeaveImpactContributor {

    /**
     * Calculates effort delay and schedule delay for the sprint's current state.
     *
     * <p>Effort delay and ongoing-sprint schedule delay use the Quality Board formulas. Once work is complete or the
     * sprint is closed, schedule delay is measured from the planned end to the actual release date instead; the
     * ongoing formula cannot capture a late completion because it treats all work as expected after the sprint end.
     *
     * @param sprint sprint state to measure
     * @param now    timestamp used by the Quality Board formulas
     * @return effort and schedule delay durations; schedule delay is {@code null} when it cannot be calculated
     */
    private static QualityBoardDelayMetrics calculateQualityBoardDelayMetrics(Sprint sprint, LocalDateTime now) {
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
        return new QualityBoardDelayMetrics(effortDelay, scheduleDelay);
    }

    /**
     * Counts working dates in a closed date range.
     *
     * @param calendar calendar defining which dates are working dates
     * @param firstDay first date to consider, inclusive
     * @param lastDay  last date to consider, inclusive
     * @return number of working dates in the range, or zero for an invalid range
     */
    private static int countWorkingDays(ProjectCalendar calendar, LocalDate firstDay, LocalDate lastDay) {
        if (firstDay == null || lastDay == null || lastDay.isBefore(firstDay)) {
            return 0;
        }
        int workingDays = 0;
        for (LocalDate day = firstDay; !day.isAfter(lastDay); day = day.plusDays(1)) {
            if (calendar.isWorkingDate(day)) {
                workingDays++;
            }
        }
        return workingDays;
    }

    /**
     * Counts working dates from a date through (but not including) a finish instant.
     *
     * @param calendar calendar defining which dates are working dates
     * @param firstDay first date to consider, inclusive
     * @param finish   exclusive upper time boundary
     * @return number of working dates before the finish instant
     */
    private static int countWorkingDays(ProjectCalendar calendar, LocalDate firstDay, LocalDateTime finish) {
        if (firstDay == null || finish == null || !finish.isAfter(firstDay.atStartOfDay())) {
            return 0;
        }
        int workingDays = 0;
        for (LocalDate day = firstDay; day.atStartOfDay().isBefore(finish); day = day.plusDays(1)) {
            if (calendar.isWorkingDate(day)) {
                workingDays++;
            }
        }
        return workingDays;
    }

    /**
     * Calculates the sick-leave contribution while preserving an undefined report metric.
     *
     * @param withSickLeave    delay measured before replay
     * @param withoutSickLeave delay measured after replay
     * @return signed difference, or {@code null} when either input is undefined
     */
    private static Duration difference(Duration withSickLeave, Duration withoutSickLeave) {
        return withSickLeave == null || withoutSickLeave == null ? null : withSickLeave.minus(withoutSickLeave);
    }

    /**
     * Evaluates one sprint's critical-path sick leave and simulates its effect on dependent tasks. Sick days
     * encountered while delayed work is being performed are included in the simulation.
     *
     * <p>The planned task intervals and dependency relations are treated as the baseline schedule. Recorded sick leave
     * is considered an initiating absence only when it overlaps a working date of eligible critical work. After that,
     * the simulation follows actual predecessor finishes; this allows an initially unaffected task to become affected
     * when it is pushed into a sick day by an upstream delay.
     *
     * <p>Evaluation proceeds by collecting the sprint tasks and temporary sickness-free calendars, identifying the
     * critical-work sick days, simulating all task finishes in dependency order, and aggregating each task's delay.
     * The temporary calendars are always removed, including when malformed dependencies cause evaluation to fail.
     *
     * @param sprint sprint with initialized tasks and user off-day records
     * @return detected sick days, per-task delays, and the total schedule and effort impact
     * @throws IllegalStateException if the sprint contains a cycle in its in-sprint dependencies
     */
    @Deprecated
    public SprintImpact evaluate(Sprint sprint) {
        Objects.requireNonNull(sprint, "sprint");
        // Keep task lookup local to this evaluation; all dependency traversal below is restricted to this sprint.
        Map<UUID, Task> tasksById = new LinkedHashMap<>();
        for (Task task : sprint.getTasks()) {
            tasksById.put(task.getId(), task);
        }

        // Use sickness-free calendars as the baseline, so only sick leave removes otherwise working days.
        Map<UUID, ProjectCalendar> baseCalendars = new HashMap<>();
        try {
            for (User user : sprint.getUserMap().values()) {
                // Preserve weekends, holidays, and other calendar rules while removing only sick-day effects.
                baseCalendars.put(user.getId(), user.createCalendarWithoutSickDays(sprint));
            }

            // First collect all recorded sick days, then retain only days that overlap eligible critical-path work.
            Map<UUID, Set<LocalDate>> sickDaysByUser          = findSickDaysByUser(sprint);
            Set<LocalDate>            sickDays                = new TreeSet<>();
            Map<UUID, Set<LocalDate>> unplannedSickDaysByUser = new HashMap<>();
            for (Task task : tasksById.values()) {
                if (!isEligibleCriticalTask(task)) {
                    continue;
                }
                ProjectCalendar calendar = getBaseCalendar(sprint, task, baseCalendars);
                for (LocalDate day : sickDaysByUser.getOrDefault(task.getResourceId(), Set.of())) {
                    if (isWithinTask(task, day) && calendar.isWorkingDate(day)) {
                        sickDays.add(day);
                        unplannedSickDaysByUser.computeIfAbsent(task.getResourceId(), ignored -> new TreeSet<>()).add(day);
                    }
                }
            }

            // Simulate in dependency order; delays from predecessors determine when dependent work can begin.
            Map<UUID, Integer> taskDelayDays = simulateDelays(sprint, tasksById, baseCalendars, sickDaysByUser,
                    unplannedSickDaysByUser, sickDays);

            // Effort sums the delay across every task, while schedule delay includes critical tasks only.
            int scheduleDelayDays = 0;
            int effortDelayDays   = 0;
            for (Task task : tasksById.values()) {
                int delayDays = taskDelayDays.get(task.getId());
                effortDelayDays = Math.addExact(effortDelayDays, delayDays);
                if (task.isCritical()) {
                    scheduleDelayDays = Math.addExact(scheduleDelayDays, delayDays);
                }
            }
            // SprintImpact copies its collections so callers cannot mutate this evaluation's results.
            return new SprintImpact(new ArrayList<>(sickDays), taskDelayDays, scheduleDelayDays, effortDelayDays);
        } finally {
            // These calendars are temporary project-file entries; remove them even if evaluation fails.
            for (ProjectCalendar calendar : baseCalendars.values()) {
                sprint.getProjectFile().getCalendars().remove(calendar);
            }
        }
    }

    /**
     * Measures this sprint's effort and schedule delay with sick leave against a sickness-free worklog replay.
     *
     * <p>The original metrics are captured before replay. The replay then uses the existing worklog durations and
     * ordering, but schedules them with sickness-free calendars and the normal task/user capacity and dependency
     * rules. The replay is temporarily applied to calculate the counterfactual metrics with the same formulas and
     * inputs used by the Quality Board. The sprint is restored before the result is returned.
     *
     * <p>Each contribution is {@code withSickLeave - withoutSickLeave}; a positive value means sick leave increased
     * the reported delay. The replay output is included so callers can inspect its task worklogs without running the
     * simulation a second time.
     *
     * @param sprint sprint with its original sick-day calendars and worklogs
     * @param now    timestamp at which Quality Board delay metrics should be evaluated
     * @return original and sickness-free delay metrics, their signed differences, and the replay output
     * @throws IllegalArgumentException if the sprint has no start or end date
     * @throws IllegalStateException    if a source worklog is invalid
     */
    public SprintSimulationImpact evaluateWithSimulation(Sprint sprint, LocalDateTime now) {
        Objects.requireNonNull(sprint, "sprint");
        Objects.requireNonNull(now, "now");
        if (sprint.getStart() == null || sprint.getEnd() == null) {
            throw new IllegalArgumentException("Cannot simulate sick-leave impact for a sprint without start and end dates.");
        }

        QualityBoardDelayMetrics withSickLeave = calculateQualityBoardDelayMetrics(sprint, now);
        ReplayResult replay =
                SickLeaveWorklogSimulator.replayWithoutSickLeave(sprint, now);

        QualityBoardDelayMetrics withoutSickLeave;
        try (AppliedReplay ignored =
                     SickLeaveWorklogSimulator.applyToSprint(sprint, replay, now)) {
            withoutSickLeave = calculateQualityBoardDelayMetrics(sprint, now);
        }

        return new SprintSimulationImpact(
                withSickLeave.effortDelay(),
                withoutSickLeave.effortDelay(),
                difference(withSickLeave.effortDelay(), withoutSickLeave.effortDelay()), withSickLeave.scheduleDelay(),
                withoutSickLeave.scheduleDelay(),
                difference(withSickLeave.scheduleDelay(), withoutSickLeave.scheduleDelay()), replay);
    }

    /**
     * Collects raw sick-day dates by user before deciding whether they affect this sprint.
     *
     * <p>Keeping extraction separate from task filtering gives the later simulation a simple assignee-to-absence
     * lookup. It also avoids treating a recorded absence as impact until it is checked against task dates and working
     * calendars.
     *
     * @param sprint sprint whose users' off-day records should be inspected
     * @return each sprint user's sick days, expanded from ranges and ordered without duplicates
     */
    private static Map<UUID, Set<LocalDate>> findSickDaysByUser(Sprint sprint) {
        Map<UUID, Set<LocalDate>> sickDaysByUser = new HashMap<>();
        for (User user : sprint.getUserMap().values()) {
            Set<LocalDate> sickDays = new TreeSet<>();
            if (user.getOffDays() != null) {
                for (OffDay offDay : user.getOffDays()) {
                    // This pass records candidates only; task dates and working calendars filter them later.
                    if (offDay.getType() != OffDayType.SICK || offDay.getFirstDay() == null || offDay.getLastDay() == null) {
                        continue;
                    }
                    for (LocalDate day = offDay.getFirstDay(); !day.isAfter(offDay.getLastDay()); day = day.plusDays(1)) {
                        sickDays.add(day);
                    }
                }
            }
            sickDaysByUser.put(user.getId(), sickDays);
        }
        return sickDaysByUser;
    }

    /**
     * Selects the calendar used to decide whether a date consumes task work time.
     *
     * <p>Assigned tasks use their assignee's sickness-free calendar. Unassigned tasks have no user calendar, so they
     * fall back to the sprint calendar and then the project default calendar.
     *
     * @param sprint        sprint providing fallback calendars
     * @param task          task whose resource determines the preferred calendar
     * @param baseCalendars sickness-free calendars indexed by user ID
     * @return the most specific available calendar for the task
     */
    private static ProjectCalendar getBaseCalendar(Sprint sprint, Task task, Map<UUID, ProjectCalendar> baseCalendars) {
        ProjectCalendar calendar = baseCalendars.get(task.getResourceId());
        if (calendar != null) {
            return calendar;
        }
        calendar = sprint.getCalendar();
        return calendar != null ? calendar : sprint.getProjectFile().getDefaultCalendar();
    }

    /**
     * Identifies leaf tasks whose sick leave can initiate a propagated delay.
     *
     * <p>Containers, non-cost-impacting work, unassigned tasks, and tasks without a positive scheduled interval cannot
     * provide a meaningful working-day overlap for this calculation.
     *
     * @param task task to classify
     * @return whether the task can provide an initial critical-path sick-day impact
     */
    private static boolean isEligibleCriticalTask(Task task) {
        return task.isCritical() && task.isTask() && task.getChildTasks().isEmpty() && task.isImpactOnCost()
                && task.getResourceId() != null && task.getStart() != null && task.getFinish() != null
                && task.getFinish().isAfter(task.getStart());
    }

    /**
     * Checks whether a local date intersects a task's scheduled interval.
     *
     * <p>The finish is an exclusive instant: a task finishing exactly at midnight does not occupy the new date.
     *
     * @param task task whose planned interval is checked
     * @param day  date to test
     * @return whether any part of the date falls within the task's planned interval
     */
    private static boolean isWithinTask(Task task, LocalDate day) {
        LocalDateTime taskStart  = task.getStart();
        LocalDateTime taskFinish = task.getFinish();
        return taskStart != null && taskFinish != null && !day.isBefore(taskStart.toLocalDate())
                && !day.isAfter(taskFinish.toLocalDate()) && day.atStartOfDay().isBefore(taskFinish);
    }

    /**
     * Builds the in-sprint dependency graph and simulates each task after its predecessors.
     *
     * <p>The sprint's collection order is not guaranteed to be dependency order, so this method uses a topological
     * traversal. For each task it supplies the latest simulated predecessor finish to {@link #simulateTask}; the
     * resulting finish can then delay downstream tasks. Only in-sprint relations participate because this evaluation
     * has no schedule data with which to simulate external predecessors.
     *
     * <p>{@code unplannedSickDaysByUser} contains dates that initially overlapped eligible critical work. Those
     * qualifying dates may also delay work moved onto them by an upstream task. A cycle prevents a valid traversal and
     * is reported rather than silently producing incomplete results.
     *
     * @param sprint                  sprint containing the tasks and fallback calendars
     * @param tasksById               all tasks being evaluated, keyed by ID
     * @param baseCalendars           sickness-free calendars indexed by user ID
     * @param sickDaysByUser          all recorded sick dates indexed by user ID
     * @param unplannedSickDaysByUser sick dates that qualified on the original critical-task schedule
     * @param detectedSickDays        mutable result set to which relevant sick dates are added
     * @return a delay value for every task ID in {@code tasksById}
     * @throws IllegalStateException if in-sprint dependencies contain a cycle
     */
    private static Map<UUID, Integer> simulateDelays(Sprint sprint, Map<UUID, Task> tasksById,
                                                     Map<UUID, ProjectCalendar> baseCalendars,
                                                     Map<UUID, Set<LocalDate>> sickDaysByUser,
                                                     Map<UUID, Set<LocalDate>> unplannedSickDaysByUser,
                                                     Set<LocalDate> detectedSickDays) {
        // Build only the in-sprint dependency graph; external predecessors have no simulated finish in this input.
        Map<UUID, Integer>    remainingPredecessors   = new HashMap<>();
        Map<UUID, List<UUID>> dependentsByPredecessor = new HashMap<>();
        for (Task task : tasksById.values()) {
            int inSprintPredecessors = 0;
            for (Relation relation : task.getPredecessors()) {
                UUID predecessorId = relation.getPredecessorId();
                if (tasksById.containsKey(predecessorId)) {
                    dependentsByPredecessor.computeIfAbsent(predecessorId, ignored -> new ArrayList<>()).add(task.getId());
                    inSprintPredecessors++;
                }
            }
            remainingPredecessors.put(task.getId(), inSprintPredecessors);
        }

        // Kahn's traversal is used rather than sprint list order because a dependent may appear before its predecessor.
        Deque<UUID> ready = new ArrayDeque<>();
        for (UUID taskId : tasksById.keySet()) {
            if (remainingPredecessors.get(taskId) == 0) {
                ready.addLast(taskId);
            }
        }

        Map<UUID, SimulatedTask> simulations = new LinkedHashMap<>();
        while (!ready.isEmpty()) {
            UUID      taskId                  = ready.removeFirst();
            Task      task                    = tasksById.get(taskId);
            LocalDate latestPredecessorFinish = null;
            for (Relation relation : task.getPredecessors()) {
                SimulatedTask predecessor = simulations.get(relation.getPredecessorId());
                if (predecessor != null && predecessor.actualFinish() != null
                        && (latestPredecessorFinish == null || predecessor.actualFinish().isAfter(latestPredecessorFinish))) {
                    latestPredecessorFinish = predecessor.actualFinish();
                }
            }

            // Pass the latest predecessor finish so this task starts no earlier than its dependency chain allows.
            SimulatedTask simulation = simulateTask(sprint, task, latestPredecessorFinish, baseCalendars, sickDaysByUser, unplannedSickDaysByUser, detectedSickDays);
            simulations.put(taskId, simulation);

            for (UUID dependentId : dependentsByPredecessor.getOrDefault(taskId, List.of())) {
                int remaining = remainingPredecessors.merge(dependentId, -1, Integer::sum);
                if (remaining == 0) {
                    ready.addLast(dependentId);
                }
            }
        }
        if (simulations.size() != tasksById.size()) {
            throw new IllegalStateException("Cannot evaluate sick-leave impact for a sprint with cyclic dependencies.");
        }

        // Preserve deterministic result order for consumers and make every task's delay (including zero) explicit.
        Map<UUID, Integer> taskDelayDays = new LinkedHashMap<>();
        simulations.forEach((taskId, simulation) -> taskDelayDays.put(taskId, simulation.delayDays()));
        return taskDelayDays;
    }

    /**
     * Computes one task's actual finish and delay without changing the task DTO.
     *
     * <p>The amount of work is represented by the number of working dates in the planned interval. The simulation
     * moves that work to the first date allowed by the plan and predecessor finishes, then advances across the task's
     * sickness-free calendar until all work dates are accounted for. A qualifying sick day consumes a simulated work
     * date when the task is critical or its start has already shifted; this avoids attributing unrelated sickness to
     * unaffected non-critical work while still allowing an existing delay to propagate.
     *
     * @param sprint                  sprint providing fallback calendars
     * @param task                    task whose planned work is simulated
     * @param latestPredecessorFinish latest actual finish date among simulated predecessors, or {@code null}
     * @param baseCalendars           sickness-free calendars indexed by user ID
     * @param sickDaysByUser          all recorded sick dates indexed by user ID
     * @param unplannedSickDaysByUser dates that qualified as initial critical-work absences
     * @param detectedSickDays        mutable set to which sick dates encountered during simulation are added
     * @return the simulated finish date and number of delayed working days
     */
    private static SimulatedTask simulateTask(Sprint sprint, Task task, LocalDate latestPredecessorFinish,
                                              Map<UUID, ProjectCalendar> baseCalendars,
                                              Map<UUID, Set<LocalDate>> sickDaysByUser,
                                              Map<UUID, Set<LocalDate>> unplannedSickDaysByUser,
                                              Set<LocalDate> detectedSickDays) {
        LocalDateTime plannedStart  = task.getStart();
        LocalDateTime plannedFinish = task.getFinish();
        if (plannedStart == null || plannedFinish == null) {
            // A task without a plan cannot contribute its own work duration, but its predecessor finish can propagate.
            return new SimulatedTask(latestPredecessorFinish, 0);
        }

        LocalDate plannedStartDate = plannedStart.toLocalDate();
        // The latest predecessor wins when several dependencies finish at different times.
        LocalDate actualStart = latestPredecessorFinish != null && latestPredecessorFinish.isAfter(plannedStartDate)
                ? latestPredecessorFinish : plannedStartDate;
        ProjectCalendar calendar = getBaseCalendar(sprint, task, baseCalendars);
        // Preserve the planned amount of work as working dates, rather than copying the original calendar-day span.
        int remainingWorkDays = task.isTask() && task.getChildTasks().isEmpty()
                ? countWorkingDays(calendar, plannedStartDate, plannedFinish) : 0;
        if (remainingWorkDays == 0) {
            // Containers and zero-duration milestones do not consume simulated work days, but still relay predecessor delay.
            LocalDate actualFinish = plannedFinish.toLocalDate();
            if (latestPredecessorFinish != null && latestPredecessorFinish.isAfter(actualFinish)) {
                actualFinish = latestPredecessorFinish;
            }
            return new SimulatedTask(actualFinish, countWorkingDays(calendar, plannedStartDate.plusDays(1), actualStart));
        }

        // Ignore unrelated sick leave on otherwise unaffected non-critical work. Once a predecessor moves work,
        // sickness can affect that task too, so delays can continue through the dependency chain.
        boolean        applySickLeave     = isEligibleCriticalTask(task) || actualStart.isAfter(plannedStartDate);
        Set<LocalDate> taskSickDays       = sickDaysByUser.getOrDefault(task.getResourceId(), Set.of());
        Set<LocalDate> unplannedSickDays  = unplannedSickDaysByUser.getOrDefault(task.getResourceId(), Set.of());
        LocalDate      firstActualWorkDay = null;
        LocalDate      actualFinish       = null;
        int            sickDaysAfterStart = 0;
        for (LocalDate day = actualStart; remainingWorkDays > 0; day = day.plusDays(1)) {
            if (!calendar.isWorkingDate(day)) {
                continue;
            }
            // Apply sick leave on critical work and on any work already shifted by a predecessor's delay.
            if (applySickLeave && taskSickDays.contains(day) && unplannedSickDays.contains(day)) {
                detectedSickDays.add(day);
                if (firstActualWorkDay != null) {
                    sickDaysAfterStart++;
                }
                continue;
            }
            if (firstActualWorkDay == null) {
                firstActualWorkDay = day;
            }
            actualFinish = day;
            remainingWorkDays--;
        }
        // Count the start offset separately; sick days after work begins are counted in sickDaysAfterStart above.
        int startDelay = countWorkingDays(calendar, plannedStartDate.plusDays(1), firstActualWorkDay);
        return new SimulatedTask(actualFinish, Math.addExact(startDelay, sickDaysAfterStart));
    }

    private record QualityBoardDelayMetrics(Duration effortDelay, Duration scheduleDelay) {
    }

    /**
     * Intermediate result needed to propagate one task's finish to its dependents.
     *
     * @param actualFinish simulated finish date, or {@code null} when no finish can be inferred
     * @param delayDays    simulated delay attributed to this task
     */
    private record SimulatedTask(LocalDate actualFinish, int delayDays) {
    }

}
