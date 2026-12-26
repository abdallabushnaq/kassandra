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

package de.bushnaq.abdalla.kassandra.ui.component;

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A sprint on the board, with the tasks of all its stories.
 */
public class SprintRow extends BoardRow {
    /** Prefix of a lane, followed by the sprint and the status. */
    public static final String LANE_ID_PREFIX = "sprint-lane-";

    /**
     * @param sprint  the sprint
     * @param tasks   the tasks that are shown
     * @param userMap the people, for the pictures on the cards
     * @param actions what the user can do with the cards
     */
    public SprintRow(Sprint sprint, List<Task> tasks, Map<UUID, User> userMap, BoardActions actions) {
        super(sprint.getName(), formatDates(sprint) + formatWorkLeft(tasks),
                status -> LANE_ID_PREFIX + sprint.getId() + "-" + status.name(), actions);
        for (TaskStatus status : TaskStatus.values()) {
            tasks.stream().filter(task -> task.getTaskStatus() == status).forEach(task -> addCard(status, new TaskCard(task, userMap, actions)));
        }
    }

    private static String formatDates(Sprint sprint) {
        if (sprint.getStart() == null || sprint.getEnd() == null) {
            return "";
        }
        LocalDateTime now = ParameterOptions.getLocalNow();
        return SprintKeyNumbers.formatDay(sprint.getStart(), now) + " to " + SprintKeyNumbers.formatDay(sprint.getEnd(), now) + ", ";
    }
}
