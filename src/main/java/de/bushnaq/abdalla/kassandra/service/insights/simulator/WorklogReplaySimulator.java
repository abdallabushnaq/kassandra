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

package de.bushnaq.abdalla.kassandra.service.insights.simulator;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.dto.Worklog;
import de.bushnaq.abdalla.util.TaskUtil;
import net.sf.mpxj.ProjectCalendar;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Replays worklogs under sickness-free, maximum-capped or isolated-sprint assumptions.
 *
 * <p>All scenarios share the same scheduling engine. They differ in which calendars and workloads are used, and the
 * original sprint state is restored after the replay; callers can apply the result separately for measurement.
 */
public final class WorklogReplaySimulator {
    private static final long SECONDS_PER_WORKING_DAY = 75L * 6L * 60L;

    private WorklogReplaySimulator() {
    }

    private static Duration minimum(Duration... durations) {
        return Arrays.stream(durations).min(Duration::compareTo).orElse(Duration.ZERO);
    }

    private static ReplayResult replay(Sprint sprint, LocalDateTime cutoff, boolean removeSickLeave, boolean capOverrun) {
        Objects.requireNonNull(sprint, "sprint");
        Objects.requireNonNull(cutoff, "cutoff");
        if (sprint.getStart() == null) {
            throw new IllegalArgumentException("Cannot replay worklogs for a sprint without a start date.");
        }

        Map<User, ProjectCalendar>     originalCalendars  = new LinkedHashMap<>();
        List<ProjectCalendar>          temporaryCalendars = new ArrayList<>();
        Map<Task, TaskState>           originalTaskStates = new LinkedHashMap<>();
        Map<UUID, Deque<Duration>>     pendingWorklogs    = new LinkedHashMap<>();
        Map<UUID, LocalDate>           firstWorklogDates  = new HashMap<>();
        Map<UUID, LocalDate>           lastWorklogDates   = new HashMap<>();
        Map<UUID, List<ReplayWorklog>> replayWorklogs     = new LinkedHashMap<>();
        boolean                        cappedAnyTask      = false;

        try {
            // Calendar and task mutations below are temporary; retain their source state for the finally block.
            // Replace each user's calendar only for the replay so the original sick-day records remain untouched.
            if (removeSickLeave) {
                for (User user : sprint.getUserMap().values()) {
                    ProjectCalendar originalCalendar = user.getCalendar();
                    originalCalendars.put(user, originalCalendar);
                    ProjectCalendar calendarWithoutSickLeave = user.createCalendarWithoutSickDays(sprint);
                    temporaryCalendars.add(calendarWithoutSickLeave);
                    user.setCalendar(calendarWithoutSickLeave);
                }
            }

            // Preserve each source worklog's duration and order, then reset task progress for the replay.
            for (Task task : sprint.getTasks()) {
                originalTaskStates.put(task, new TaskState(task.getRemainingEstimate(), task.getTimeSpent()));
                List<Worklog> worklogs = task.getWorklogs().stream()
                        .sorted(Comparator.comparing(Worklog::getStart, Comparator.nullsLast(Comparator.naturalOrder())))
                        .toList();
                Deque<Duration> taskWorklogs    = new ArrayDeque<>();
                Duration        totalLoggedWork = Duration.ZERO;
                for (Worklog worklog : worklogs) {
                    if (worklog.getStart() == null || worklog.getTimeSpent() == null
                            || worklog.getTimeSpent().isNegative()) {
                        throw new IllegalStateException("Invalid source worklog for task '" + task.getKey() + "'.");
                    }
                    if (!worklog.getTimeSpent().isZero()) {
                        taskWorklogs.addLast(worklog.getTimeSpent());
                        totalLoggedWork = totalLoggedWork.plus(worklog.getTimeSpent());
                    }
                }

                pendingWorklogs.put(task.getId(), taskWorklogs);
                replayWorklogs.put(task.getId(), new ArrayList<>());
                Duration remainingWork = task.getRemainingEstimate() == null
                        ? Duration.ZERO : task.getRemainingEstimate();
                Duration totalWork = totalLoggedWork.plus(remainingWork);
                if (capOverrun && task.isTask() && task.isImpactOnCost()) {
                    Duration maximum = task.getMaxEstimate();
                    if (task.getRemainingEstimate() == null || remainingWork.isNegative() || maximum == null || maximum.isNegative()
                            || (maximum.isZero() && totalWork.isPositive())) {
                        throw new IllegalStateException("Invalid maximum estimate or remaining work for task '" + task.getKey() + "'.");
                    }
                    if (totalWork.compareTo(maximum) > 0) {
                        totalWork     = maximum;
                        cappedAnyTask = true;
                    }
                    Duration        retained       = totalWork;
                    Deque<Duration> cappedWorklogs = new ArrayDeque<>();
                    for (Duration worklog : taskWorklogs) {
                        Duration work = minimum(worklog, retained);
                        if (work.isPositive()) {
                            cappedWorklogs.addLast(work);
                            retained = retained.minus(work);
                        }
                    }
                    pendingWorklogs.put(task.getId(), cappedWorklogs);
                }
                task.setRemainingEstimate(totalWork);
                task.setTimeSpent(Duration.ZERO);
            }

            // If no workload exceeds its maximum, changing work dates would invent an overrun contribution.
            if (capOverrun && !cappedAnyTask) {
                Map<UUID, TaskReplay> unchanged = new LinkedHashMap<>();
                for (Task task : sprint.getTasks()) {
                    List<ReplayWorklog> logs = task.getWorklogs().stream()
                            .sorted(Comparator.comparing(Worklog::getStart))
                            .map(worklog -> new ReplayWorklog(worklog.getStart(), worklog.getTimeSpent(),
                                    worklog.getTimeRemainingEstimate()))
                            .toList();
                    TaskState state = originalTaskStates.get(task);
                    LocalDate first = logs.isEmpty() ? null : logs.getFirst().start().toLocalDate();
                    LocalDate last  = logs.isEmpty() ? null : logs.getLast().start().toLocalDate();
                    unchanged.put(task.getId(), new TaskReplay(first, last, task.getProgress(), state.timeSpent(),
                            state.remainingEstimate(), logs, Duration.ZERO));
                }
                return new ReplayResult(unchanged);
            }

            // Replay logged work, then use available capacity to finish remaining estimates through the cutoff.
            LocalDate firstDay = sprint.getStart().toLocalDate();
            for (LocalDate day = firstDay; cutoff.toLocalDate().isAfter(day); day = day.plusDays(1)) {
                if (sprint.getTasks().stream()
                        .filter(task -> task.isTask() && task.isImpactOnCost())
                        .allMatch(task -> task.getRemainingEstimate().isZero())) {
                    break;
                }

                // Track daily totals separately so neither a task limit nor its assignee's capacity can be exceeded.
                Map<UUID, Duration> userWorkToday = new HashMap<>();
                Map<UUID, Duration> taskWorkToday = new HashMap<>();
                for (Task task : sprint.getTasks()) {
                    Deque<Duration> worklogs = pendingWorklogs.get(task.getId());
                    if (worklogs == null || !task.isTask() || !task.isImpactOnCost()
                            || task.getStart() == null || day.isBefore(task.getStart().toLocalDate())) {
                        continue;
                    }

                    ProjectCalendar calendar = task.getEffectiveCalendar();
                    if (calendar == null || !calendar.isWorkingDate(day)) {
                        continue;
                    }

                    // TaskUtil supplies the existing task-day limit and blocks work until predecessors are done.
                    Duration taskDailyLimit = TaskUtil.getTaskWorkPerDay(sprint, day, task, false)
                            .minus(taskWorkToday.getOrDefault(task.getId(), Duration.ZERO));
                    UUID userId = task.getResourceId();
                    Duration userDailyLimit = Duration.ofSeconds((long) (SECONDS_PER_WORKING_DAY * task.getAvailability()))
                            .minus(userWorkToday.getOrDefault(userId, Duration.ZERO));
                    while (taskDailyLimit.isPositive() && userDailyLimit.isPositive()
                            && !task.getRemainingEstimate().isZero()) {
                        // Once recorded work is exhausted, assume the task continues using its available daily capacity.
                        boolean hasSourceWorklog = !worklogs.isEmpty();
                        Duration worklogRemaining = hasSourceWorklog
                                ? worklogs.peekFirst() : task.getRemainingEstimate();
                        Duration work = minimum(worklogRemaining, taskDailyLimit, userDailyLimit,
                                task.getRemainingEstimate());
                        if (!work.isPositive()) {
                            break;
                        }

                        if (hasSourceWorklog) {
                            if (work.equals(worklogRemaining)) {
                                worklogs.removeFirst();
                            } else {
                                worklogs.removeFirst();
                                worklogs.addFirst(worklogRemaining.minus(work));
                            }
                        }
                        task.setRemainingEstimate(task.getRemainingEstimate().minus(work));
                        task.setTimeSpent(task.getTimeSpent().plus(work));
                        userWorkToday.merge(userId, work, Duration::plus);
                        taskWorkToday.merge(task.getId(), work, Duration::plus);
                        taskDailyLimit = taskDailyLimit.minus(work);
                        userDailyLimit = userDailyLimit.minus(work);
                        firstWorklogDates.putIfAbsent(task.getId(), day);
                        lastWorklogDates.put(task.getId(), day);
                    }
                }

                // Materialize each task's daily total as a chartable worklog with its resulting remaining estimate.
                for (Map.Entry<UUID, Duration> entry : taskWorkToday.entrySet()) {
                    Task task = sprint.getTaskById(entry.getKey());
                    LocalDateTime worklogStart = task.getStart().toLocalDate().equals(day)
                            ? task.getStart() : day.atTime(8, 0);
                    replayWorklogs.get(task.getId()).add(new ReplayWorklog(worklogStart, entry.getValue(),
                            task.getRemainingEstimate()));
                }
            }

            // Capture replay outcomes before the finally block restores the original task state and calendars.
            Map<UUID, TaskReplay> taskResults = new LinkedHashMap<>();
            for (Task task : sprint.getTasks()) {
                LocalDate firstWorklogDate = firstWorklogDates.get(task.getId());
                // Any source duration left here could not be replayed before the cutoff.
                Duration unreplayedWork = pendingWorklogs.get(task.getId()).stream()
                        .reduce(Duration.ZERO, Duration::plus);
                taskResults.put(task.getId(), new TaskReplay(firstWorklogDate, lastWorklogDates.get(task.getId()),
                        replayProgress(task), task.getTimeSpent(), task.getRemainingEstimate(),
                        replayWorklogs.get(task.getId()), unreplayedWork));
            }
            return new ReplayResult(taskResults);
        } finally {
            // Always return the loaded snapshot to its original state, including when replay fails.
            originalTaskStates.forEach((task, state) -> {
                task.setRemainingEstimate(state.remainingEstimate());
                task.setTimeSpent(state.timeSpent());
            });
            originalCalendars.forEach(User::setCalendar);
            for (ProjectCalendar calendar : temporaryCalendars) {
                sprint.getProjectFile().getCalendars().remove(calendar);
            }
        }
    }

    private static float replayProgress(Task task) {
        Duration timeSpent         = task.getTimeSpent();
        Duration remainingEstimate = task.getRemainingEstimate();
        if (timeSpent == null || remainingEstimate == null) {
            return task.getProgress();
        }
        Duration totalWork = timeSpent.plus(remainingEstimate);
        if (totalWork.isZero()) {
            return task.getProgress();
        }
        return (float) timeSpent.toSeconds() / totalWork.toSeconds();
    }

    /**
     * Replays a sprint in isolation while retaining its original calendars and workload.
     *
     * <p>Only in-sprint work competes for resource capacity. No external worklogs are loaded, so a changed result
     * alone does not establish that another sprint blocked this one.
     *
     * @param sprint sprint containing source worklogs and estimates
     * @param cutoff exclusive final date for replayed work
     * @return replayed task worklogs and resulting progress
     * @throws IllegalArgumentException if the sprint has no start date
     * @throws IllegalStateException    if a source worklog is invalid
     */
    public static ReplayResult replayWithoutExternalContention(Sprint sprint, LocalDateTime cutoff) {
        return replay(sprint, cutoff, false, false);
    }

    /**
     * Replays observed and remaining effort up to each task's maximum estimate, retaining all user calendars.
     *
     * @param sprint sprint containing source worklogs and estimates
     * @param cutoff exclusive final date for replayed work
     * @return replayed task worklogs and resulting task progress
     * @throws IllegalArgumentException if the sprint has no start date
     * @throws IllegalStateException    if a worklog, remaining estimate, or maximum estimate is invalid
     */
    public static ReplayResult replayWithoutOverrun(Sprint sprint, LocalDateTime cutoff) {
        return replay(sprint, cutoff, false, true);
    }

    /**
     * Replays a sprint's logged effort on sickness-free calendars through the supplied cutoff.
     *
     * <p>Source worklog durations and their chronological order are retained, but their dates are recalculated using
     * available task/user capacity and predecessor constraints. Remaining estimates are then worked down through the
     * cutoff. The loaded sprint is restored before this method returns.
     *
     * @param sprint sprint containing the sick-day records and source worklogs
     * @param cutoff exclusive date boundary for replayed work
     * @return replayed task worklogs and resulting task progress, indexed by task ID
     * @throws IllegalArgumentException if the sprint has no start date
     * @throws IllegalStateException    if a source worklog is invalid
     */
    public static ReplayResult replayWithoutSickLeave(Sprint sprint, LocalDateTime cutoff) {
        return replay(sprint, cutoff, true, false);
    }

}
