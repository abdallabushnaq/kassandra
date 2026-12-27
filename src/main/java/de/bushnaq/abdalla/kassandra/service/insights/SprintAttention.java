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

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.ui.component.SprintMenuGroup;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/**
 * A sprint that needs attention, with the reason. It uses the same rule as the side menu and the timeline.
 *
 * @param sprint the sprint
 * @param reason why it needs attention, for example {@code Should have ended 13 days ago}
 */
public record SprintAttention(Sprint sprint, String reason) {

    /**
     * Finds the sprints that need attention.
     *
     * @param sprints the sprints that the user may see
     * @param now     current time
     * @return the sprints, those with the earliest planned end first
     */
    public static List<SprintAttention> of(List<Sprint> sprints, LocalDateTime now) {
        return sprints.stream()
                .filter(sprint -> SprintMenuGroup.of(sprint, now).filter(group -> group == SprintMenuGroup.ATTENTION).isPresent())
                .sorted(Comparator.comparing(Sprint::getEnd).thenComparing(Sprint::getName))
                .map(sprint -> new SprintAttention(sprint, findReason(sprint, now)))
                .toList();
    }

    private static String findReason(Sprint sprint, LocalDateTime now) {
        long days = ChronoUnit.DAYS.between(now.toLocalDate(), sprint.getEnd().toLocalDate());
        if (sprint.getEnd().isBefore(now)) {
            return days == 0 ? "Should have ended today" : "Should have ended " + formatDays(-days) + " ago";
        }
        // Rounded like the number in the column "Done", so that both together are always 100
        long open = 100 - Math.round(100 * SprintMenuGroup.progress(sprint));
        if (SprintMenuGroup.isOverLimit(sprint.getPlanDelayFraction())) {
            return formatDays(Math.max(1, SprintKeyNumbers.toDays(sprint.getPlanDelay()))) + " behind its plan, " + open + "% of the work is open";
        }
        return (days == 0 ? "Ends today" : formatDays(days) + " left") + ", " + open + "% of the work is open";
    }

    private static String formatDays(long days) {
        return days + (days == 1 ? " day" : " days");
    }
}
