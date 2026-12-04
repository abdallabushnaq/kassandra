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
import de.bushnaq.abdalla.kassandra.service.insights.simulator.AppliedReplay;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.ReplayResult;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.SickLeaveWorklogSimulator;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.TaskReplay;
import net.sf.mpxj.ProjectCalendar;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Measures the counterfactual impact of work exceeding task maximum estimates.
 */
@Component
public class OverrunImpactContributor {
    /**
     * Replays work up to maximum estimates with the original calendars and compares sprint and task outcomes.
     * Task shifts are comparable only where both runs completed the task; incomplete tasks are counted separately.
     *
     * @param sprint sprint containing estimates, calendars and worklogs
     * @param now exclusive replay cutoff and Quality Board reporting time
     * @return signed sprint metric differences, comparable task shifts and replay output
     * @throws IllegalArgumentException if the sprint lacks a start or end date
     * @throws IllegalStateException if source worklogs or maximum estimates are invalid
     */
    public OverrunSimulationImpact evaluateWithSimulation(Sprint sprint, LocalDateTime now) {
        Objects.requireNonNull(sprint, "sprint");
        Objects.requireNonNull(now, "now");
        if (sprint.getStart() == null || sprint.getEnd() == null) {
            throw new IllegalArgumentException("Cannot simulate overrun impact for a sprint without start and end dates.");
        }

        var original = SickLeaveImpactContributor.calculateQualityBoardDelayMetrics(sprint, now);
        ReplayResult replay = SickLeaveWorklogSimulator.replayWithoutOverrun(sprint, now);
        Map<UUID, Integer> taskDelayDays = new LinkedHashMap<>();
        int effortDays = 0;
        int scheduleDays = 0;
        int unavailable = 0;
        for (Task task : sprint.getTasks()) {
            if (!task.isTask() || !task.isImpactOnCost()) {
                continue;
            }
            TaskReplay result = replay.tasksById().get(task.getId());
            LocalDate originalFinish = task.getWorklogs().stream()
                    .map(Worklog::getStart).filter(Objects::nonNull).map(LocalDateTime::toLocalDate)
                    .max(LocalDate::compareTo).orElse(null);
            ProjectCalendar calendar = task.getEffectiveCalendar();
            if (task.getRemainingEstimate() == null || !task.getRemainingEstimate().isZero()
                    || result == null || !result.remainingEstimate().isZero()
                    || originalFinish == null || result.lastWorklogDate() == null || calendar == null) {
                unavailable++;
                continue;
            }
            int days = workingDayDifference(calendar, result.lastWorklogDate(), originalFinish);
            taskDelayDays.put(task.getId(), days);
            effortDays = Math.addExact(effortDays, days);
            if (task.isCritical()) {
                scheduleDays = Math.addExact(scheduleDays, days);
            }
        }
        SickLeaveImpactContributor.QualityBoardDelayMetrics withoutOverrun;
        try (AppliedReplay ignored = SickLeaveWorklogSimulator.applyOverrunReplayToSprint(sprint, replay, now)) {
            withoutOverrun = SickLeaveImpactContributor.calculateQualityBoardDelayMetrics(sprint, now);
        }
        return new OverrunSimulationImpact(original.effortDelay(), withoutOverrun.effortDelay(),
                SickLeaveImpactContributor.difference(original.effortDelay(), withoutOverrun.effortDelay()),
                original.scheduleDelay(), withoutOverrun.scheduleDelay(),
                SickLeaveImpactContributor.difference(original.scheduleDelay(), withoutOverrun.scheduleDelay()),
                taskDelayDays, effortDays, scheduleDays, unavailable, replay);
    }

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
