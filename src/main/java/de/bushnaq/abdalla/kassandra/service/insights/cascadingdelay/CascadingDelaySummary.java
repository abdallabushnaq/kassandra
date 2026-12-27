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

import java.time.Duration;

/**
 * Privacy-preserving aggregate of the observed sprint and an isolated-sprint worklog replay.
 *
 * <p>The replay assumes the sprint can use its own capacity as soon as its plan and dependencies permit. The
 * comparison can expose a timing difference but cannot prove that another sprint caused it: interruptions and other
 * unmodeled constraints may produce the same result. Independent scenario differences can overlap and must not be
 * added as a decomposition of total delay.
 *
 * <p>Sprint overview differences are signed original-minus-replay durations. Task-day sums are distinct working-day
 * finish shifts for comparable completed tasks; {@code unavailableTasks} identifies excluded work, so sums may be
 * partial. The summary excludes task identities and replay worklogs.
 *
 * @param isolatedEffortDelay     replayed sprint overview effort delay
 * @param isolatedScheduleDelay   replayed sprint overview schedule delay
 * @param effortDelayDifference   original minus isolated effort delay
 * @param scheduleDelayDifference original minus isolated schedule delay
 * @param taskEffortDelayDays     sum of comparable task finish shifts
 * @param taskScheduleDelayDays   sum of comparable critical-task finish shifts
 * @param unavailableTasks        tasks without comparable completion dates
 */
public record CascadingDelaySummary(Duration isolatedEffortDelay, Duration isolatedScheduleDelay,
                                    Duration effortDelayDifference, Duration scheduleDelayDifference,
                                    int taskEffortDelayDays, int taskScheduleDelayDays, int unavailableTasks) {
}
