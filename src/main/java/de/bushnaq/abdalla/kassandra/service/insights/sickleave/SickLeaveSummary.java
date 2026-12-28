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

import java.time.Duration;

/**
 * Aggregate sprint overview delay metrics before and after replaying work without sick leave.
 *
 * <p>The replay preserves observed work and normal task dependencies while replacing sick-day calendars.
 * Contributions are signed original-minus-replay durations, not sums of task-days. This compact form omits task
 * identities and worklogs, and its difference can overlap with other independently simulated factors.
 *
 * @param effortDelayWithSickLeave      original effort delay
 * @param effortDelayWithoutSickLeave   effort delay after replaying without sick leave
 * @param sickLeaveEffortDelay          signed effort-delay contribution of sick leave
 * @param scheduleDelayWithSickLeave    original schedule delay, possibly null
 * @param scheduleDelayWithoutSickLeave schedule delay after replaying without sick leave, possibly null
 * @param sickLeaveScheduleDelay        signed schedule-delay contribution of sick leave, possibly null
 */
public record SickLeaveSummary(Duration effortDelayWithSickLeave, Duration effortDelayWithoutSickLeave,
                               Duration sickLeaveEffortDelay, Duration scheduleDelayWithSickLeave,
                               Duration scheduleDelayWithoutSickLeave, Duration sickLeaveScheduleDelay) {
}
