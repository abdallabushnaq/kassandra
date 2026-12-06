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

package de.bushnaq.abdalla.kassandra.service.insights.cascadingdelay;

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
 * Compares a sprint with an isolated replay; differences do not prove external contention.
 */
@Component
@Slf4j
public class CascadingDelayImpactContributor {
    /**
     * Replays the sprint without external capacity competition while retaining its calendars and workload.
     *
     * @param sprint sprint containing source worklogs and estimates
     * @param now    exclusive replay cutoff and Quality Board reporting time
     * @return sprint metric differences, comparable task shifts and replay output
     * @throws IllegalArgumentException if the sprint lacks a start or end date
     * @throws IllegalStateException    if source worklogs are invalid
     */
    public CascadingDelaySimulationImpact evaluateWithSimulation(Sprint sprint, LocalDateTime now) {
        ContributorUtil.validateSprintForSimulation(sprint, now, "cascading delay");
        log.debug("Evaluating cascading-delay replay for sprint {} at {}", sprint.getId(), now);
        // Measure the observed state before replay removes modeled external capacity competition.
        QualityBoardDelayMetrics original = ContributorUtil.calculateQualityBoardDelayMetrics(sprint, now);
        ReplayResult             replay   = WorklogReplaySimulator.replayWithoutExternalContention(sprint, now);
        TaskFinishShifts         shifts   = TaskFinishShifts.calculate(sprint, replay);
        // Recalculate with the same formulas and restore the original sprint on leaving the scope.
        QualityBoardDelayMetrics counterfactual;
        try (AppliedReplay ignored = ContributorUtil.applyCascadingDelayReplayToSprint(sprint, replay, now)) {
            counterfactual = ContributorUtil.calculateQualityBoardDelayMetrics(sprint, now);
        }
        log.debug("Completed cascading-delay replay for sprint {}", sprint.getId());
        return new CascadingDelaySimulationImpact(original.effortDelay(), counterfactual.effortDelay(),
                ContributorUtil.difference(original.effortDelay(), counterfactual.effortDelay()),
                original.scheduleDelay(), counterfactual.scheduleDelay(),
                ContributorUtil.difference(original.scheduleDelay(), counterfactual.scheduleDelay()),
                shifts.taskDays(), shifts.effortDays(), shifts.scheduleDays(), shifts.unavailableTasks(), replay);
    }
}
