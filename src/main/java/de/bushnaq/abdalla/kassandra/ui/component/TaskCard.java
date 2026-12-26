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
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dnd.DragSource;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;
import de.bushnaq.abdalla.util.ColorUtil;
import lombok.Getter;

import java.util.Map;
import java.util.UUID;

/**
 * A task on the board. The card can be dragged to another lane. Its name opens the task, and a click on the card or on
 * the clock records work.
 */
public class TaskCard extends Div {
    /**
     * Prefix of the identifier of a card, followed by the ID of the task.
     */
    public static final String TASK_CARD_ID_PREFIX          = "task-card-";
    /**
     * Prefix of the identifier of the clock, followed by the key of the task.
     */
    public static final String TASK_CARD_LOG_WORK_ID_PREFIX = "task-card-log-work-";
    /**
     * Prefix of the identifier of the name, followed by the key of the task.
     */
    public static final String TASK_CARD_TITLE_ID_PREFIX    = "task-card-title-";
    @Getter
    private final       Task   task;

    /**
     * @param task    the task
     * @param userMap the people, for the picture of the assigned person
     * @param actions what the user can do with the card
     */
    public TaskCard(Task task, Map<UUID, User> userMap, BoardActions actions) {
        this.task = task;
        User person = task.getResourceId() == null ? null : userMap.get(task.getResourceId());
        addClassName("task-card");
        setId(TASK_CARD_ID_PREFIX + task.getId());

        Button title = new Button(task.getName());
        title.setId(TASK_CARD_TITLE_ID_PREFIX + task.getKey());
        title.addClassName("task-card-title");
        title.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        onClickInside(title, () -> actions.open().accept(task));
        Div top = new Div(title);
        if (actions.canLogWork().test(task)) {
            Button logWork = new Button(VaadinIcon.CLOCK.create());
            logWork.setId(TASK_CARD_LOG_WORK_ID_PREFIX + task.getKey());
            logWork.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON, ButtonVariant.LUMO_SMALL);
            logWork.setAriaLabel("Log work on " + task.getName());
            logWork.setTooltipText("Log work");
            onClickInside(logWork, () -> actions.logWork().accept(task));
            top.add(logWork);
        }
        top.add(createPerson(person));

        boolean done = task.getTaskStatus() == TaskStatus.DONE;
        Div     bottom = new Div(new Span(task.getKey()));
        bottom.addClassName("task-card-details");
        if (task.isCritical() && !done) {
            Span critical = new Span("Critical path");
            critical.addClassName("task-card-critical");
            bottom.add(critical);
        }
        Span left = new Span(done ? "Done" : task.getRemainingEstimate() == null ? "No estimate"
                : SprintKeyNumbers.formatHours(task.getRemainingEstimate()) + " left");
        left.addClassName("task-card-remaining");
        bottom.add(left);
        add(top, bottom);

        float progress = task.getProgress() == null ? 0 : task.getProgress().floatValue();
        if (progress > 0 && !done) {
            Div part = new Div();
            part.setWidth(Math.min(100, Math.round(100 * progress)) + "%");
            if (person != null) {
                part.getStyle().set("background", ColorUtil.colorToHexString(person.getColor())); // the color of the person in the chart
            }
            Div bar = new Div(part);
            bar.addClassName("task-card-progress");
            add(bar);
        }

        getElement().addEventListener("click", event -> actions.logWork().accept(task));
        if (actions.canChange().test(task)) {
            addClassName("task-card-movable");
            DragSource<TaskCard> dragSource = DragSource.create(this);
            dragSource.setDragData(task);
            dragSource.addDragStartListener(event -> addClassName("dragging"));
            dragSource.addDragEndListener(event -> removeClassName("dragging"));
        }
    }

    private static Component createPerson(User person) {
        if (person == null) {
            Span nobody = new Span("Nobody");
            nobody.addClassName("task-card-nobody");
            return nobody;
        }
        Image picture = new Image(person.getAvatarUrl(), person.getName());
        picture.addClassName("task-card-person");
        picture.setTitle(person.getName());
        return picture;
    }

    /**
     * Handles the click on a button of the card. The card itself does not get this click.
     */
    private static void onClickInside(Button button, Runnable action) {
        button.getElement().addEventListener("click", event -> action.run()).stopPropagation();
    }
}
