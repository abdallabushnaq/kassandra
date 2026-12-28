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

package de.bushnaq.abdalla.kassandra.report.gantt;

import de.bushnaq.abdalla.kassandra.dto.Relation;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.util.GanttErrorHandler;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The planned dates of a sprint and its tasks.
 *
 * <p>The dates are calculated and saved when somebody changes the plan. All pages show the saved dates, so they agree on
 * when a sprint ends, and the planned end of a running sprint does not move with the work or with the calendar.
 */
public final class SprintDates {
    private static final LocalTime DAY_END   = LocalTime.of(16, 30);
    private static final LocalTime DAY_START = LocalTime.of(8, 0);

    private final List<TaskDates> dates;
    private final LocalDateTime   end;
    private final Sprint          sprint;
    private final LocalDateTime   start;

    private SprintDates(Sprint sprint) {
        this.sprint = sprint;
        this.start  = sprint.getStart();
        this.end    = sprint.getEnd();
        this.dates  = sprint.getTasks().stream().map(TaskDates::new).toList();
    }

    /**
     * Remembers the dates, so that they can be restored after a calculation.
     *
     * @param sprint sprint with its tasks
     * @return the dates as they are now
     */
    public static SprintDates remember(Sprint sprint) {
        return new SprintDates(sprint);
    }

    /** Sets the remembered dates again. */
    public void restore() {
        dates.forEach(TaskDates::restore);
        sprint.setStart(start);
        sprint.setEnd(end);
    }

    /**
     * Calculates the dates again. Sick days are no part of the plan. A sprint that was started keeps its start, the tasks
     * of any other sprint can start today. Tasks with a fixed start keep it.
     *
     * @param sprint sprint with its tasks and users
     * @param now    current time
     */
    public static void calculate(Sprint sprint, LocalDateTime now) {
        // The buffer is calculated from the other tasks. Its old length must not count.
        sprint.getTasks().stream().filter(Task::isDeliveryBufferTask).forEach(task -> task.setMinEstimate(Duration.ZERO));
        LocalDateTime first = now;
        if (sprint.getStatus() != Status.CREATED && sprint.getStart() != null) {
            first = sprint.getStart();
        } else if (now.toLocalTime().isBefore(DAY_END)) {
            first = now.toLocalDate().atTime(DAY_START); // the dates must not change during the day
        }
        new GanttUtil().levelResources(new GanttErrorHandler(), sprint, "", first, false);
    }

    /**
     * Calculates the dates only if some are missing, for example because the tasks were imported without dates.
     *
     * @param sprint sprint with its tasks and users
     * @param now    current time
     */
    public static void complete(Sprint sprint, LocalDateTime now) {
        if (hasWork(sprint) && !isComplete(sprint)) {
            calculate(sprint, now);
        }
    }

    /**
     * Tells if the sprint has something that takes time.
     *
     * @param sprint sprint with its tasks
     * @return false if it only has stories and milestones
     */
    public static boolean hasWork(Sprint sprint) {
        return sprint.getTasks().stream().anyMatch(task -> isWork(task) && task.getMinEstimate() != null && !task.getMinEstimate().isZero());
    }

    /**
     * Tells if all work has dates.
     *
     * @param sprint sprint with its tasks
     * @return false if dates are missing
     */
    public static boolean isComplete(Sprint sprint) {
        return sprint.getTasks().stream().filter(SprintDates::isWork)
                .allMatch(task -> task.getStart() != null && task.getFinish() != null && task.getDuration() != null);
    }

    /**
     * Tells if a calculation would give the same days. They are different when time has passed, or when somebody has new
     * days off.
     *
     * @param sprint sprint with its tasks and users; it is not changed
     * @param now    current time
     * @return false if the dates should be calculated again
     */
    public static boolean isCurrent(Sprint sprint, LocalDateTime now) {
        if (!hasWork(sprint)) {
            return true;
        }
        SprintDates saved = remember(sprint);
        try {
            calculate(sprint, now);
            return saved.dates.stream().filter(date -> isWork(date.task()))
                    .allMatch(date -> isSameDay(date.start(), date.task().getStart()) && isSameDay(date.finish(), date.task().getFinish()));
        } finally {
            saved.restore();
        }
    }

    private static boolean isSameDay(LocalDateTime first, LocalDateTime second) {
        return Objects.equals(toDay(first), toDay(second));
    }

    private static boolean isWork(Task task) {
        return !task.isMilestone() && task.getChildTasks().isEmpty();
    }

    private static LocalDate toDay(LocalDateTime time) {
        return time == null ? null : time.toLocalDate();
    }

    /** Everything that the calculation changes in a task. */
    private record TaskDates(Task task, LocalDateTime start, LocalDateTime finish, Duration duration, Duration minEstimate, boolean critical,
                             List<Relation> predecessors) {
        TaskDates(Task task) {
            this(task, task.getStart(), task.getFinish(), task.getDuration(), task.getMinEstimate(), task.isCritical(),
                    new ArrayList<>(task.getPredecessors()));
        }

        void restore() {
            task.setStart(start);
            task.setFinish(finish);
            task.setDuration(duration);
            task.setMinEstimate(minEstimate);
            task.setCritical(critical);
            task.getPredecessors().clear();
            task.getPredecessors().addAll(predecessors);
        }
    }
}
