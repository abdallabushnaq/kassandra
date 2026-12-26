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

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.dnd.DropTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;

import java.time.Duration;
import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * One group of the board, a story or a feature: a title that opens and closes it, and one lane for each status. Cards
 * can be dropped on the lanes.
 */
public abstract class BoardRow extends Div {
    private       boolean              expanded = true;
    private final Icon                 icon     = VaadinIcon.CHEVRON_DOWN_SMALL.create();
    private final Div                  lanes    = new Div();
    private final Map<TaskStatus, Div> laneMap  = new EnumMap<>(TaskStatus.class);
    private       Consumer<Boolean>    onToggle = open -> {
    };
    private final Span                 toggle;

    /**
     * @param name    name of the group
     * @param details more about the group, for example its key and the work left
     * @param laneId  gives each lane its identifier
     * @param actions what happens when a card is dropped
     */
    protected BoardRow(String name, String details, Function<TaskStatus, String> laneId, BoardActions actions) {
        addClassName("board-row");
        Span title = new Span(name);
        title.addClassName("board-row-title");
        Span info = new Span(details);
        info.addClassName("board-row-details");
        toggle = new Span(icon, title);
        toggle.addClassName("board-row-toggle");
        toggle.getElement().setAttribute("role", "button").setAttribute("tabindex", "0").setAttribute("aria-expanded", "true");
        toggle.addClickListener(event -> toggle());
        toggle.getElement().addEventListener("keydown", event -> toggle())
                .setFilter("event.key === 'Enter' || event.key === ' '").preventDefault();
        Div header = new Div(toggle, info);
        header.addClassName("board-row-header");
        lanes.addClassName("board-lanes");
        for (TaskStatus status : TaskStatus.values()) {
            Div lane = createLane(status, actions);
            lane.setId(laneId.apply(status));
            laneMap.put(status, lane);
            lanes.add(lane);
        }
        add(header, lanes);
    }

    /**
     * Adds a card to the lane of a status.
     */
    protected void addCard(TaskStatus status, Component card) {
        laneMap.get(status).add(card);
    }

    private static Div createLane(TaskStatus status, BoardActions actions) {
        Div lane = new Div();
        lane.addClassNames("board-lane", "task-lane");
        lane.getElement().setAttribute("aria-label", getStatusName(status));
        DropTarget.create(lane).addDropListener(event -> {
            lane.removeClassName("board-lane-over");
            event.getDragSourceComponent().filter(TaskCard.class::isInstance).map(TaskCard.class::cast).map(TaskCard::getTask)
                    .filter(task -> task.getTaskStatus() != status)
                    .ifPresent(task -> actions.changeStatus().accept(task, status));
        });
        lane.getElement().addEventListener("dragenter", event -> lane.addClassName("board-lane-over"));
        // Cards inside the lane also send this event
        lane.getElement().addEventListener("dragleave", event -> lane.removeClassName("board-lane-over"))
                .setFilter("!element.contains(event.relatedTarget)");
        return lane;
    }

    /**
     * Writes the work left of several tasks.
     *
     * @param tasks the tasks of the group
     * @return for example {@code 36h left}, or {@code done}
     */
    protected static String formatWorkLeft(Collection<Task> tasks) {
        if (tasks.stream().allMatch(task -> task.getTaskStatus() == TaskStatus.DONE)) {
            return "done";
        }
        Duration left = tasks.stream().map(Task::getRemainingEstimate).filter(Objects::nonNull).reduce(Duration.ZERO, Duration::plus);
        return SprintKeyNumbers.formatHours(left) + " left";
    }

    /**
     * Names a column of the board.
     *
     * @param status status of the tasks in the column
     * @return the name for the user
     */
    public static String getStatusName(TaskStatus status) {
        return switch (status) {
            case TODO -> "To do";
            case IN_PROGRESS -> "In progress";
            case DONE -> "Done";
        };
    }

    public boolean isExpanded() {
        return expanded;
    }

    private void toggle() {
        setExpanded(!expanded);
        onToggle.accept(expanded);
    }

    /**
     * @param onToggle is called when the user has opened or closed the group
     */
    public void setOnToggle(Consumer<Boolean> onToggle) {
        this.onToggle = onToggle;
    }

    public void setExpanded(boolean expanded) {
        this.expanded = expanded;
        lanes.setVisible(expanded);
        icon.getElement().setAttribute("icon", expanded ? "vaadin:chevron-down-small" : "vaadin:chevron-right-small");
        toggle.getElement().setAttribute("aria-expanded", String.valueOf(expanded));
    }
}
