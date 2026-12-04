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

import java.time.Duration;

/**
 * Aggregate counterfactual results without task identities or replay worklogs.
 *
 * @param effortDelayWithoutOverrun   replayed Quality Board effort delay
 * @param scheduleDelayWithoutOverrun replayed Quality Board schedule delay
 * @param overrunEffortDelay          signed Quality Board effort-delay difference
 * @param overrunScheduleDelay        signed Quality Board schedule-delay difference
 * @param taskEffortDelayDays         sum of comparable task finish shifts in working days
 * @param taskScheduleDelayDays       sum of comparable critical-task finish shifts in working days
 * @param unavailableTasks            tasks with no comparable completion dates
 * @param unavailableReason           reason the overrun simulation could not be calculated, or null
 */
public record OverrunSummary(Duration effortDelayWithoutOverrun, Duration scheduleDelayWithoutOverrun,
                             Duration overrunEffortDelay, Duration overrunScheduleDelay,
                             Integer taskEffortDelayDays, Integer taskScheduleDelayDays, Integer unavailableTasks,
                             String unavailableReason) {
}
