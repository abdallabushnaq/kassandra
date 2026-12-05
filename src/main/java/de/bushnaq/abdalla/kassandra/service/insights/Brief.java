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

import java.util.List;

/**
 * Deterministic output combining chart comparison, task groups, aggregate capacity, and a separate forward outlook.
 *
 */
@Deprecated
public record Brief(CapacityOverlapContributor.Result capacity, BurndownEvidenceService.Evidence chart,
                    BurndownExplanationService.GapAttribution gapAttribution,
                    ReleaseForecastContributor.ForecastComparison outlook,
                    BurndownExplanationService.TaskCoverage taskCoverage,
                    List<BurndownExplanationService.TaskGroup> taskGroups) {
    /**
     * Freezes ranked task groups so downstream ranking or rendering cannot mutate the brief.
     *
     * @param chart          last-completed-day chart comparison, if available
     * @param gapAttribution indicates whether a positive comparison gap exists without assigning its cause
     * @param taskGroups     ranked task observations connected by explicit dependencies
     * @param taskCoverage   coverage for the historical task comparisons
     * @param capacity       aggregate sickness-overlap observation, independent of task groups
     * @param outlook        comparison with a forward remaining-work schedule
     */
    public Brief(BurndownEvidenceService.Evidence chart, BurndownExplanationService.GapAttribution gapAttribution, List<BurndownExplanationService.TaskGroup> taskGroups, BurndownExplanationService.TaskCoverage taskCoverage, CapacityOverlapContributor.Result capacity, ReleaseForecastContributor.ForecastComparison outlook) {
        taskGroups = List.copyOf(taskGroups);
        this(capacity, chart, gapAttribution, outlook, taskCoverage, taskGroups);
    }

    @Override
    public String toString() {
        return "Brief[" +
                "chart=" + chart + ", " +
                "gapAttribution=" + gapAttribution + ", " +
                "taskGroups=" + taskGroups + ", " +
                "taskCoverage=" + taskCoverage + ", " +
                "capacity=" + capacity + ", " +
                "outlook=" + outlook + ']';
    }

}
