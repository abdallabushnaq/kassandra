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

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;

import java.util.*;

/**
 * A feature on the board. In each lane, the tasks are below the name of their story.
 */
public class FeatureCard extends BoardRow {
    /**
     * @param feature the feature
     * @param stories the stories with their tasks that are shown
     * @param userMap the people, for the pictures on the cards
     * @param actions what the user can do with the cards
     */
    public FeatureCard(Feature feature, Map<Task, List<Task>> stories, Map<UUID, User> userMap, BoardActions actions) {
        super(feature.getName(), stories.size() + (stories.size() == 1 ? " story, " : " stories, ")
                        + formatWorkLeft(stories.values().stream().flatMap(Collection::stream).toList()),
                status -> VaadinUtil.generateFeatureLaneId(feature, status), actions);
        stories.forEach((story, tasks) -> {
            for (TaskStatus status : TaskStatus.values()) {
                List<Task> cards = tasks.stream().filter(task -> task.getTaskStatus() == status).toList();
                if (!cards.isEmpty()) {
                    Span key = new Span(story.getKey());
                    key.addClassName("board-row-details");
                    Div group = new Div(new Div(new Span(story.getName()), key));
                    group.addClassName("board-story");
                    cards.forEach(task -> group.add(new TaskCard(task, userMap, actions)));
                    addCard(status, group);
                }
            }
        });
    }
}
