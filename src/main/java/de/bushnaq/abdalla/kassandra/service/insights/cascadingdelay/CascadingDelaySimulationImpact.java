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

import de.bushnaq.abdalla.kassandra.service.insights.simulator.ReplayResult;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Original and isolated-sprint metrics, comparable task finish shifts, and the replay used to calculate them.
 *
 * <p>The isolated replay retains calendars, work and in-sprint constraints, but does not model competing work in
 * other sprints. A difference is therefore evidence of a scheduling gap, not proof of external contention.
 * Duration differences are original minus replay; task-day sums use only comparable completed tasks and can be
 * partial. These independent measurements should not be added to other scenario impacts.
 *
 * @param originalEffortDelay     original sprint overview effort delay
 * @param isolatedEffortDelay     isolated replay effort delay
 * @param effortDelayDifference   original minus isolated effort delay
 * @param originalScheduleDelay   original sprint overview schedule delay
 * @param isolatedScheduleDelay   isolated replay schedule delay
 * @param scheduleDelayDifference original minus isolated schedule delay
 * @param taskDelayDays           signed working-day finish shifts by task
 * @param taskEffortDelayDays     sum of comparable task shifts
 * @param taskScheduleDelayDays   sum of comparable critical-task shifts
 * @param unavailableTasks        tasks without comparable completion dates
 * @param replayResult            replayed worklogs and task states
 */
public record CascadingDelaySimulationImpact(Duration originalEffortDelay, Duration isolatedEffortDelay,
                                             Duration effortDelayDifference, Duration originalScheduleDelay,
                                             Duration isolatedScheduleDelay, Duration scheduleDelayDifference,
                                             Map<UUID, Integer> taskDelayDays, int taskEffortDelayDays,
                                             int taskScheduleDelayDays, int unavailableTasks,
                                             ReplayResult replayResult) {
    /**
     * Copies the task shifts.
     *
     * @param originalEffortDelay     original sprint overview effort delay
     * @param isolatedEffortDelay     isolated replay effort delay
     * @param effortDelayDifference   original minus isolated effort delay
     * @param originalScheduleDelay   original sprint overview schedule delay
     * @param isolatedScheduleDelay   isolated replay schedule delay
     * @param scheduleDelayDifference original minus isolated schedule delay
     * @param taskDelayDays           signed working-day finish shifts by task
     * @param taskEffortDelayDays     sum of comparable task shifts
     * @param taskScheduleDelayDays   sum of comparable critical-task shifts
     * @param unavailableTasks        tasks without comparable completion dates
     * @param replayResult            replayed worklogs and task states
     */
    public CascadingDelaySimulationImpact {
        taskDelayDays = Collections.unmodifiableMap(new LinkedHashMap<>(taskDelayDays));
    }
}
