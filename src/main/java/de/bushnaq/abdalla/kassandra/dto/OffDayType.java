/*
 *
 * Copyright (C) 2025-2025 Abdalla Bushnaq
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

package de.bushnaq.abdalla.kassandra.dto;

import java.util.List;

/**
 * Reason of an absence. The database stores the position, so new types are added at the end.
 */
public enum OffDayType {
    VACATION,
    SICK,
    TRIP,
    HOLIDAY,
    /** What colleagues see of a planned absence. Never stored. */
    AWAY,
    /** What colleagues see of an absence that the plan could not know. Never stored. */
    AWAY_UNPLANNED;

    /**
     * Lists the reasons that a person can choose and that are stored.
     *
     * @return the types without the neutral ones
     */
    public static List<OffDayType> reasons() {
        return List.of(VACATION, SICK, TRIP, HOLIDAY);
    }

    /**
     * Hides the reason. Only what the plan needs is left: whether the absence was planned.
     *
     * @return the type that colleagues see
     */
    public OffDayType hideReason() {
        return switch (this) {
            case HOLIDAY -> HOLIDAY; // not private
            case VACATION, TRIP, AWAY -> AWAY;
            case SICK, AWAY_UNPLANNED -> AWAY_UNPLANNED;
        };
    }

    /**
     * Checks if the plan leaves this absence out. The answer is the same with and without the reason, so that everybody
     * sees the same plan.
     *
     * @return {@code true} for sick leave and its neutral type
     */
    public boolean isUnplanned() {
        return hideReason() == AWAY_UNPLANNED;
    }
}
