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

import java.time.Duration;

/**
 * Privacy-preserving aggregate of a sprint's maximum-estimate counterfactual for insight consumers.
 *
 * <p>The replay caps observed and remaining effort at each task's maximum estimate and keeps the original calendars.
 * Delay differences are original minus replayed sprint overview durations; positive values mean the original metric
 * was larger. Task-day sums measure signed finish-date shifts instead, so they are not interchangeable with sprint
 * durations. They include only completed comparable cost-impacting tasks and may be partial when tasks are unavailable.
 *
 * <p>A missing positive maximum makes the overrun scenario unavailable. In that case the metric fields are
 * {@code null} and {@code unavailableReason} explains why; an unavailable schedule delay may also be {@code null}
 * even when the scenario ran. The summary intentionally omits task identities and replayed worklogs.
 *
 * @param effortDelayWithoutOverrun   replayed sprint overview effort delay
 * @param scheduleDelayWithoutOverrun replayed sprint overview schedule delay
 * @param overrunEffortDelay          signed sprint overview effort-delay difference
 * @param overrunScheduleDelay        signed sprint overview schedule-delay difference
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
