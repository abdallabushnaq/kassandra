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

package de.bushnaq.abdalla.kassandra.service.insights.overrun;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.service.insights.ContributorUtil;
import de.bushnaq.abdalla.kassandra.service.insights.ContributorUtil.QualityBoardDelayMetrics;
import de.bushnaq.abdalla.kassandra.service.insights.TaskFinishShifts;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.AppliedReplay;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.ReplayResult;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.WorklogReplaySimulator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Measures the counterfactual impact of work exceeding task maximum estimates.
 */
@Component
@Slf4j
public class OverrunImpactContributor {
    /**
     * Replays work up to maximum estimates with the original calendars and compares sprint and task outcomes.
     * Task shifts are comparable only where both runs completed the task; incomplete tasks are counted separately.
     *
     * @param sprint sprint containing estimates, calendars and worklogs
     * @param now    exclusive replay cutoff and Quality Board reporting time
     * @return signed sprint metric differences, comparable task shifts and replay output
     * @throws IllegalArgumentException if the sprint lacks a start or end date
     * @throws IllegalStateException    if source worklogs or maximum estimates are invalid
     */
    public OverrunSimulationImpact evaluateWithSimulation(Sprint sprint, LocalDateTime now) {
        ContributorUtil.validateSprintForSimulation(sprint, now, "overrun");

        log.debug("Evaluating overrun replay for sprint {} at {}", sprint.getId(), now);
        // Capture the observed state before replay caps the work at each task's maximum estimate.
        QualityBoardDelayMetrics original = ContributorUtil.calculateQualityBoardDelayMetrics(sprint, now);
        ReplayResult             replay   = WorklogReplaySimulator.replayWithoutOverrun(sprint, now);
        TaskFinishShifts         shifts   = TaskFinishShifts.calculate(sprint, replay);
        // Recalculate with the same formulas and restore the original sprint on leaving the scope.
        QualityBoardDelayMetrics counterfactual;
        try (AppliedReplay ignored = ContributorUtil.applyOverrunReplayToSprint(sprint, replay, now)) {
            counterfactual = ContributorUtil.calculateQualityBoardDelayMetrics(sprint, now);
        }
        log.debug("Completed overrun replay for sprint {}", sprint.getId());
        return new OverrunSimulationImpact(original.effortDelay(), counterfactual.effortDelay(),
                ContributorUtil.difference(original.effortDelay(), counterfactual.effortDelay()),
                original.scheduleDelay(), counterfactual.scheduleDelay(),
                ContributorUtil.difference(original.scheduleDelay(), counterfactual.scheduleDelay()),
                shifts.taskDays(), shifts.effortDays(), shifts.scheduleDays(), shifts.unavailableTasks(), replay);
    }
}
