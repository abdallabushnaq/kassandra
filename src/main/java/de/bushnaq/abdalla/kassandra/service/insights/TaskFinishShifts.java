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

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.Worklog;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.ReplayResult;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.TaskReplay;
import net.sf.mpxj.ProjectCalendar;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Compares completion dates of observed and replayed cost-impacting tasks, independently of sprint-level delays.
 *
 * <p>Each signed shift counts working dates on the observed task's effective calendar between the earlier finish
 * (exclusive) and the later finish (inclusive), negative when the observed finish is earlier. Summing all comparable
 * shifts yields effort task-days; summing
 * the original critical tasks yields schedule task-days. These sums are not elapsed sprint delay and can be partial.
 * A task is unavailable when either run is unfinished or a finish date, replay result or calendar is missing.
 *
 * @param taskDays         signed working-day shifts keyed by comparable task ID
 * @param effortDays       sum of comparable task shifts
 * @param scheduleDays     sum of comparable shifts for tasks on the original critical path
 * @param unavailableTasks cost-impacting tasks that cannot be compared
 */
public record TaskFinishShifts(Map<UUID, Integer> taskDays, int effortDays, int scheduleDays, int unavailableTasks) {
    /**
     * Compares the still-original sprint with its replay before the replay is applied to the sprint.
     *
     * @param sprint observed sprint with original task worklogs and calendars
     * @param replay counterfactual task outcomes
     * @return comparable shifts and the number of tasks excluded from the sums
     * @throws ArithmeticException if a sum exceeds the integer range
     */
    public static TaskFinishShifts calculate(Sprint sprint, ReplayResult replay) {
        Map<UUID, Integer> taskDays     = new LinkedHashMap<>();
        int                effortDays   = 0;
        int                scheduleDays = 0;
        int                unavailable  = 0;
        for (Task task : sprint.getTasks()) {
            if (!task.isTask() || !task.isImpactOnCost()) {
                continue;
            }
            TaskReplay result = replay.tasksById().get(task.getId());
            LocalDate originalFinish = task.getWorklogs().stream()
                    .map(Worklog::getStart).filter(Objects::nonNull).map(LocalDateTime::toLocalDate)
                    .max(LocalDate::compareTo).orElse(null);
            ProjectCalendar calendar = task.getEffectiveCalendar();
            // A last worklog is not a finish date unless the task is complete in both scenarios.
            if (task.getRemainingEstimate() == null || !task.getRemainingEstimate().isZero()
                    || result == null || !result.remainingEstimate().isZero()
                    || originalFinish == null || result.lastWorklogDate() == null || calendar == null) {
                unavailable++;
                continue;
            }
            int days = workingDayDifference(calendar, result.lastWorklogDate(), originalFinish);
            taskDays.put(task.getId(), days);
            effortDays = Math.addExact(effortDays, days);
            // Use the observed critical path rather than silently changing the membership after replay.
            if (task.isCritical()) {
                scheduleDays = Math.addExact(scheduleDays, days);
            }
        }
        return new TaskFinishShifts(taskDays, effortDays, scheduleDays, unavailable);
    }

    /**
     * Counts working dates in (from, to], reversing the sign when the observed finish is earlier.
     */
    private static int workingDayDifference(ProjectCalendar calendar, LocalDate from, LocalDate to) {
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
