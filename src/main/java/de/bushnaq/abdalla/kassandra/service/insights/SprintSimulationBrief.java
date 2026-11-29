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

import java.time.Duration;

/**
 * Quality Board sprint details combined with the requested sickness-free simulation metrics.
 *
 * @param sprintDetails formatted values displayed in the Quality Board sprint details layout
 * @param effortDelayWithoutSickLeave effort delay after replaying work without sick leave
 * @param scheduleDelayWithoutSickLeave schedule delay after replaying work without sick leave
 * @param sickLeaveEffortDelay signed effort-delay contribution of sick leave
 * @param sickLeaveScheduleDelay signed schedule-delay contribution of sick leave
 */
public record SprintSimulationBrief(QualityBoardUtil.SprintDetails sprintDetails, Duration effortDelayWithoutSickLeave,
                                    Duration scheduleDelayWithoutSickLeave, Duration sickLeaveEffortDelay,
                                    Duration sickLeaveScheduleDelay) {
}
