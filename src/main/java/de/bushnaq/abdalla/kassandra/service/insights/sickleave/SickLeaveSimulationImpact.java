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

import de.bushnaq.abdalla.kassandra.service.insights.simulator.ReplayResult;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

import java.time.Duration;

/**
 * Sprint overview delay metrics for a sprint before and after a sickness-free worklog replay.
 *
 * <p>Each contribution is calculated as the original delay with sick leave minus the replayed delay without sick leave.
 * A positive value therefore means sick leave increased the reported delay; a negative value means the counterfactual
 * replay produced a larger delay. Schedule values and their contribution may be {@code null} when the sprint overview
 * cannot calculate a schedule delay for the sprint.
 */
@Getter
@EqualsAndHashCode
@ToString
public final class SickLeaveSimulationImpact {
    private final Duration     effortDelayWithSickLeave;
    private final Duration     effortDelayWithoutSickLeave;
    private final ReplayResult replayResult;
    private final Duration     scheduleDelayWithSickLeave;
    private final Duration     scheduleDelayWithoutSickLeave;
    private final Duration     sickLeaveEffortDelay;
    private final Duration     sickLeaveScheduleDelay;

    /**
     * Creates the result of the original and sickness-free sprint delay calculations.
     *
     * @param effortDelayWithSickLeave      original effort delay reported for the sprint
     * @param effortDelayWithoutSickLeave   effort delay after replaying work without sick leave
     * @param sickLeaveEffortDelay          signed effort-delay contribution of sick leave
     * @param scheduleDelayWithSickLeave    original schedule delay reported for the sprint
     * @param scheduleDelayWithoutSickLeave schedule delay after replaying work without sick leave
     * @param sickLeaveScheduleDelay        signed schedule-delay contribution of sick leave
     * @param replayResult                  replay details available to callers such as tests and diagnostics
     */
    public SickLeaveSimulationImpact(Duration effortDelayWithSickLeave, Duration effortDelayWithoutSickLeave,
                                     Duration sickLeaveEffortDelay, Duration scheduleDelayWithSickLeave,
                                     Duration scheduleDelayWithoutSickLeave, Duration sickLeaveScheduleDelay,
                                     ReplayResult replayResult) {
        this.effortDelayWithSickLeave      = effortDelayWithSickLeave;
        this.effortDelayWithoutSickLeave   = effortDelayWithoutSickLeave;
        this.sickLeaveEffortDelay          = sickLeaveEffortDelay;
        this.scheduleDelayWithSickLeave    = scheduleDelayWithSickLeave;
        this.scheduleDelayWithoutSickLeave = scheduleDelayWithoutSickLeave;
        this.sickLeaveScheduleDelay        = sickLeaveScheduleDelay;
        this.replayResult                  = replayResult;
    }

    /**
     * @return original effort delay reported for the sprint
     */
    public Duration effortDelayWithSickLeave() {
        return effortDelayWithSickLeave;
    }

    /**
     * @return effort delay after replaying work without sick leave
     */
    public Duration effortDelayWithoutSickLeave() {
        return effortDelayWithoutSickLeave;
    }

    /**
     * @return replay details available to callers such as tests and diagnostics
     */
    public ReplayResult replayResult() {
        return replayResult;
    }

    /**
     * @return original schedule delay reported for the sprint
     */
    public Duration scheduleDelayWithSickLeave() {
        return scheduleDelayWithSickLeave;
    }

    /**
     * @return schedule delay after replaying work without sick leave
     */
    public Duration scheduleDelayWithoutSickLeave() {
        return scheduleDelayWithoutSickLeave;
    }

    /**
     * @return signed effort-delay contribution of sick leave
     */
    public Duration sickLeaveEffortDelay() {
        return sickLeaveEffortDelay;
    }

    /**
     * @return signed schedule-delay contribution of sick leave
     */
    public Duration sickLeaveScheduleDelay() {
        return sickLeaveScheduleDelay;
    }
}
