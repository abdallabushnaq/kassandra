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

package de.bushnaq.abdalla.kassandra.service.insights.sickleave;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.service.insights.ContributorUtil;
import de.bushnaq.abdalla.kassandra.service.insights.ContributorUtil.QualityBoardDelayMetrics;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.AppliedReplay;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.ReplayResult;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.WorklogReplaySimulator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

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
@Slf4j
public class SickLeaveImpactContributor {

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
    public SickLeaveSimulationImpact evaluateWithSimulation(Sprint sprint, LocalDateTime now) {
        ContributorUtil.validateSprintForSimulation(sprint, now, "sick-leave");

        log.debug("Evaluating sick-leave replay for sprint {} at {}", sprint.getId(), now);
        // Measure the observed state before replay replaces worklogs and calendars.
        QualityBoardDelayMetrics original = ContributorUtil.calculateQualityBoardDelayMetrics(sprint, now);
        ReplayResult             replay   = WorklogReplaySimulator.replayWithoutSickLeave(sprint, now);

        // Measure with the same formulas, then restore the observed state even if measurement fails.
        QualityBoardDelayMetrics counterfactual;
        try (AppliedReplay ignored = ContributorUtil.applySickLeaveReplayToSprint(sprint, replay, now)) {
            counterfactual = ContributorUtil.calculateQualityBoardDelayMetrics(sprint, now);
        }

        log.debug("Completed sick-leave replay for sprint {}", sprint.getId());
        return new SickLeaveSimulationImpact(
                original.effortDelay(), counterfactual.effortDelay(),
                ContributorUtil.difference(original.effortDelay(), counterfactual.effortDelay()),
                original.scheduleDelay(), counterfactual.scheduleDelay(),
                ContributorUtil.difference(original.scheduleDelay(), counterfactual.scheduleDelay()), replay);
    }

}
