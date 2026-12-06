/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.service.insights.cascadingdelay.CascadingDelaySummary;
import de.bushnaq.abdalla.kassandra.service.insights.overrun.OverrunSummary;
import de.bushnaq.abdalla.kassandra.service.insights.sickleave.SickLeaveSummary;

/**
 * Quality Board sprint details combined with privacy-preserving aggregate simulation summaries.
 *
 * <p>Each summary compares the same observed sprint against a different counterfactual; their differences can
 * overlap. The cascading-delay scenario is an isolated-sprint comparison, not proof of another sprint's responsibility.
 *
 * @param sprintDetails        formatted values displayed in the Quality Board sprint details layout
 * @param sickLeaveImpact      aggregate sick-leave simulation metrics
 * @param overrunImpact        aggregate overrun-free simulation metrics
 * @param cascadingDelayImpact aggregate isolated-sprint simulation metrics
 */
public record SprintSimulationBrief(QualityBoardUtil.SprintDetails sprintDetails, SickLeaveSummary sickLeaveImpact,
                                    OverrunSummary overrunImpact, CascadingDelaySummary cascadingDelayImpact) {
}
