/*
 *
 * Copyright (C) 2026 Abdalla Bushnaq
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

package de.bushnaq.abdalla.kassandra.ui.component;

import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.config.KassandraProperties;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.util.date.ReportUtil;
import lombok.Getter;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Groups of sprints below the entries of the side menu.
 */
public enum SprintMenuGroup {
    /** Started, but the planned end has passed, or the sprint or its forecast is far behind the plan. */
    ATTENTION("Needs attention"),
    /** Started and more or less on time. */
    RUNNING("Running"),
    /** Not started yet, or the start date is in the future. */
    PLANNING("In planning");

    @Getter
    private final String title;

    SprintMenuGroup(String title) {
        this.title = title;
    }

    /**
     * Finds the group of a sprint.
     *
     * @param sprint the sprint
     * @param now    the current time
     * @return the group, or empty for closed sprints and the internal backlog sprint
     */
    public static Optional<SprintMenuGroup> of(Sprint sprint, LocalDateTime now) {
        if (sprint.getStatus() == Status.CLOSED || DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME.equals(sprint.getName())) {
            return Optional.empty();
        }
        if (sprint.getStatus() == Status.CREATED || sprint.getStart() == null || sprint.getStart().isAfter(now)) {
            return Optional.of(PLANNING);
        }
        return Optional.of(isLate(sprint, now) ? ATTENTION : RUNNING);
    }

    /**
     * Calculates how much of the work is done.
     *
     * @param sprint the sprint
     * @return a number from 0 to 1
     */
    public static double progress(Sprint sprint) {
        Duration worked = sprint.getWorked() == null ? Duration.ZERO : sprint.getWorked();
        Duration total  = worked.plus(sprint.getRemaining() == null ? Duration.ZERO : sprint.getRemaining());
        return total.isZero() ? 0 : (double) worked.toMinutes() / total.toMinutes();
    }

    private static boolean isLate(Sprint sprint, LocalDateTime now) {
        if (sprint.getEnd() == null) {
            return false;
        }
        if (sprint.getEnd().isBefore(now)) {
            return true;
        }
        if (sprint.getRemaining() == null || sprint.getRemaining().isZero()) {
            return false;
        }
        Duration worked = sprint.getWorked() == null ? Duration.ZERO : sprint.getWorked();
        if (isOverLimit(sprint.getPlanDelayFraction())) {
            return true;
        }
        // The saved release date can be old, so the forecast is calculated here
        return isOverLimit(ReportUtil.calculateExtrapolatedScheduleDelayFraction(sprint.getStart(), now, sprint.getEnd(),
                worked, worked.plus(sprint.getRemaining())));
    }

    /**
     * Compares a delay with the limit in the server settings.
     *
     * @param delayFraction delay as part of the planned working days, may be null
     * @return true if the delay needs attention
     */
    public static boolean isOverLimit(Double delayFraction) {
        return delayFraction != null && 100 * delayFraction > KassandraProperties.getAttentionDelayPercent();
    }
}
