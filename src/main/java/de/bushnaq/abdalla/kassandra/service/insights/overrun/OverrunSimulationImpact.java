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

import de.bushnaq.abdalla.kassandra.service.insights.simulator.ReplayResult;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Original and maximum-capped replay metrics, completed-task finish shifts, and the replay itself.
 *
 * <p>Duration differences are original minus replayed delay. Task shifts instead count signed working dates on
 * each observed task calendar; their sums omit tasks without comparable completions and can therefore be partial.
 * Independent simulation contributions can overlap and should not be added as a breakdown of the sprint delay.
 *
 * @param effortDelayWithOverrun      original sprint overview effort delay
 * @param effortDelayWithoutOverrun   replayed sprint overview effort delay
 * @param overrunEffortDelay          signed difference of the sprint overview effort delays
 * @param scheduleDelayWithOverrun    original sprint overview schedule delay, possibly null
 * @param scheduleDelayWithoutOverrun replayed sprint overview schedule delay, possibly null
 * @param overrunScheduleDelay        signed difference of the sprint overview schedule delays, possibly null
 * @param taskDelayDays               signed working-day finish shifts for comparable completed tasks
 * @param taskEffortDelayDays         sum of the comparable task finish shifts
 * @param taskScheduleDelayDays       sum of comparable critical-task finish shifts
 * @param unavailableTasks            cost-impacting tasks whose completion dates cannot be compared
 * @param replayResult                replayed worklogs and task states
 */
public record OverrunSimulationImpact(Duration effortDelayWithOverrun, Duration effortDelayWithoutOverrun,
                                      Duration overrunEffortDelay, Duration scheduleDelayWithOverrun,
                                      Duration scheduleDelayWithoutOverrun, Duration overrunScheduleDelay,
                                      Map<UUID, Integer> taskDelayDays, int taskEffortDelayDays,
                                      int taskScheduleDelayDays, int unavailableTasks, ReplayResult replayResult) {
    /**
     * Copies the task shifts to preserve the result.
     *
     * @param effortDelayWithOverrun      original sprint overview effort delay
     * @param effortDelayWithoutOverrun   replayed sprint overview effort delay
     * @param overrunEffortDelay          signed difference of the sprint overview effort delays
     * @param scheduleDelayWithOverrun    original sprint overview schedule delay
     * @param scheduleDelayWithoutOverrun replayed sprint overview schedule delay
     * @param overrunScheduleDelay        signed difference of the sprint overview schedule delays
     * @param taskDelayDays               signed working-day finish shifts for comparable completed tasks
     * @param taskEffortDelayDays         sum of comparable task finish shifts
     * @param taskScheduleDelayDays       sum of comparable critical-task finish shifts
     * @param unavailableTasks            cost-impacting tasks whose completion dates cannot be compared
     * @param replayResult                replayed worklogs and task states
     */
    public OverrunSimulationImpact {
        taskDelayDays = Collections.unmodifiableMap(new LinkedHashMap<>(taskDelayDays));
    }
}
