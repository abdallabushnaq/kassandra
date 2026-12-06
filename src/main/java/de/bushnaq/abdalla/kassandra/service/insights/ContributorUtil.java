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
import de.bushnaq.abdalla.kassandra.service.insights.simulator.AppliedReplay;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.ReplayResult;
import de.bushnaq.abdalla.util.date.DateUtil;
import de.bushnaq.abdalla.util.date.ReportUtil;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Shared operations for measuring and temporarily applying contributor counterfactuals.
 *
 * <p>Every contributor measures the same sprint twice, using the same reporting time and formulas. An applied replay
 * is scoped so that even a failed calculation restores the original task, calendar and sprint state.
 */
public final class ContributorUtil {
    private ContributorUtil() {
    }

    /**
     * Applies an isolated-sprint replay with the original calendars until the returned handle is closed.
     *
     * @param sprint sprint to modify temporarily
     * @param replay replayed worklogs and task state
     * @param now    reporting timestamp used to recalculate the sprint
     * @return handle that restores the original state when closed
     */
    public static AppliedReplay applyCascadingDelayReplayToSprint(Sprint sprint, ReplayResult replay, LocalDateTime now) {
        return AppliedReplay.create(sprint, replay, now, false, "Isolated-sprint replay");
    }

    /**
     * Applies an overrun-free replay with the original calendars until the returned handle is closed.
     *
     * @param sprint sprint to modify temporarily
     * @param replay replayed worklogs and task state
     * @param now    reporting timestamp used to recalculate the sprint
     * @return handle that restores the original state when closed
     */
    public static AppliedReplay applyOverrunReplayToSprint(Sprint sprint, ReplayResult replay, LocalDateTime now) {
        return AppliedReplay.create(sprint, replay, now, false, "Overrun-free replay");
    }

    /**
     * Applies a sickness-free replay with sickness-free calendars until the returned handle is closed.
     *
     * @param sprint sprint to modify temporarily
     * @param replay replayed worklogs and task state
     * @param now    reporting timestamp used to recalculate the sprint
     * @return handle that restores the original state when closed
     */
    public static AppliedReplay applySickLeaveReplayToSprint(Sprint sprint, ReplayResult replay, LocalDateTime now) {
        return AppliedReplay.create(sprint, replay, now, true, "Sickness-free replay");
    }

    /**
     * Calculates delay metrics from the sprint's current state.
     *
     * <p>Completed or closed sprints use actual release-date lateness for schedule delay; ongoing sprints use the
     * Quality Board's progress-based calculation. Both original and replayed states must use this same distinction.
     *
     * @param sprint sprint state to measure; its derived totals are recalculated
     * @param now    reporting timestamp
     * @return effort and schedule delays; schedule delay can be {@code null}
     */
    public static QualityBoardDelayMetrics calculateQualityBoardDelayMetrics(Sprint sprint, LocalDateTime now) {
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
     * Subtracts the counterfactual delay from the original without inventing a value for an unavailable metric.
     *
     * @param original       delay before replay
     * @param counterfactual delay after replay
     * @return signed original-minus-counterfactual difference, or {@code null} if either value is unavailable
     */
    public static Duration difference(Duration original, Duration counterfactual) {
        return original == null || counterfactual == null ? null : original.minus(counterfactual);
    }

    /**
     * Checks inputs shared by all three simulations before any sprint state is changed.
     *
     * @param sprint   sprint to simulate
     * @param now      reporting timestamp and exclusive replay cutoff
     * @param scenario scenario name used in the error message
     * @throws NullPointerException     if the sprint or timestamp is null
     * @throws IllegalArgumentException if either sprint date is missing
     */
    public static void validateSprintForSimulation(Sprint sprint, LocalDateTime now, String scenario) {
        Objects.requireNonNull(sprint, "sprint");
        Objects.requireNonNull(now, "now");
        if (sprint.getStart() == null || sprint.getEnd() == null) {
            throw new IllegalArgumentException("Cannot simulate " + scenario
                    + " impact for a sprint without start and end dates.");
        }
    }

    /**
     * Delay metrics for one measured sprint state.
     *
     * @param effortDelay   effort delay calculated from the reporting state
     * @param scheduleDelay schedule delay, or {@code null} if it cannot be calculated
     */
    public record QualityBoardDelayMetrics(Duration effortDelay, Duration scheduleDelay) {
    }
}
