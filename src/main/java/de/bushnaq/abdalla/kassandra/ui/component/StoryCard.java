/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.ui.component;

import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A story on the board with its tasks.
 */
public class StoryCard extends BoardRow {
    /**
     * @param story   the story
     * @param tasks   tasks of the story that are shown
     * @param userMap the people, for the pictures on the cards
     * @param actions what the user can do with the cards
     */
    public StoryCard(Task story, List<Task> tasks, Map<UUID, User> userMap, BoardActions actions) {
        super(story.getName(), story.getKey() + ", " + formatWorkLeft(tasks), status -> VaadinUtil.generateStoryLaneId(story, status), actions);
        tasks.forEach(task -> addCard(task.getTaskStatus(), new TaskCard(task, userMap, actions)));
    }
}
