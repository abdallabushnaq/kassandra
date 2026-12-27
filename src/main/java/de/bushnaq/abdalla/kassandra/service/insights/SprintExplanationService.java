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
import de.bushnaq.abdalla.kassandra.service.insights.cascadingdelay.CascadingDelayImpactContributor;
import de.bushnaq.abdalla.kassandra.service.insights.cascadingdelay.CascadingDelaySimulationImpact;
import de.bushnaq.abdalla.kassandra.service.insights.cascadingdelay.CascadingDelaySummary;
import de.bushnaq.abdalla.kassandra.service.insights.overrun.OverrunImpactContributor;
import de.bushnaq.abdalla.kassandra.service.insights.overrun.OverrunSimulationImpact;
import de.bushnaq.abdalla.kassandra.service.insights.overrun.OverrunSummary;
import de.bushnaq.abdalla.kassandra.service.insights.sickleave.SickLeaveImpactContributor;
import de.bushnaq.abdalla.kassandra.service.insights.sickleave.SickLeaveSimulationImpact;
import de.bushnaq.abdalla.kassandra.service.insights.sickleave.SickLeaveSummary;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * Assembles independent counterfactual simulations for a selected sprint.
 */
@Service
public class SprintExplanationService {

    @Autowired
    private CascadingDelayImpactContributor cascadingDelayImpactContributor;
    @Autowired
    private OverrunImpactContributor        overrunImpactContributor;
    @Autowired
    private SickLeaveImpactContributor      sickLeaveImpactContributor;

    /**
     * Measures sick-leave, overrun and isolated-sprint impacts using independent worklog replays.
     *
     * @param sprint sprint whose impact should be simulated
     * @param now    timestamp at which sprint overview delay metrics should be evaluated
     * @return original and counterfactual delay metrics and their signed differences
     */
    public SprintSimulationBrief explainWithSimulation(Sprint sprint, LocalDateTime now) {
        SickLeaveSimulationImpact      impact        = sickLeaveImpactContributor.evaluateWithSimulation(sprint, now);
        SprintDetailsUtil.SprintDetails sprintDetails = SprintDetailsUtil.calculateSprintDetails(sprint, now);
        boolean missingMaximum = sprint.getTasks().stream().anyMatch(task -> task.isTask() && task.isImpactOnCost()
                && (task.getMaxEstimate() == null || !task.getMaxEstimate().isPositive()));
        OverrunSummary overrunSummary;
        if (missingMaximum) {
            overrunSummary = new OverrunSummary(null, null, null, null, null, null, null,
                    "One or more tasks lack a positive maximum estimate.");
        } else {
            OverrunSimulationImpact overrun = overrunImpactContributor.evaluateWithSimulation(sprint, now);
            overrunSummary = new OverrunSummary(overrun.effortDelayWithoutOverrun(),
                    overrun.scheduleDelayWithoutOverrun(), overrun.overrunEffortDelay(), overrun.overrunScheduleDelay(),
                    overrun.taskEffortDelayDays(), overrun.taskScheduleDelayDays(), overrun.unavailableTasks(), null);
        }
        SickLeaveSummary sickLeaveSummary = new SickLeaveSummary(impact.effortDelayWithSickLeave(),
                impact.effortDelayWithoutSickLeave(), impact.sickLeaveEffortDelay(),
                impact.scheduleDelayWithSickLeave(), impact.scheduleDelayWithoutSickLeave(),
                impact.sickLeaveScheduleDelay());
        CascadingDelaySimulationImpact cascadingDelay = cascadingDelayImpactContributor.evaluateWithSimulation(sprint, now);
        CascadingDelaySummary cascadingDelaySummary = new CascadingDelaySummary(cascadingDelay.isolatedEffortDelay(),
                cascadingDelay.isolatedScheduleDelay(), cascadingDelay.effortDelayDifference(), cascadingDelay.scheduleDelayDifference(),
                cascadingDelay.taskEffortDelayDays(), cascadingDelay.taskScheduleDelayDays(), cascadingDelay.unavailableTasks());
        return new SprintSimulationBrief(sprintDetails, sickLeaveSummary, overrunSummary, cascadingDelaySummary);
    }

}
