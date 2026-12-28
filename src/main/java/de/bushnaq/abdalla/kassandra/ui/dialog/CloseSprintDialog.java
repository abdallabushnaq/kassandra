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

package de.bushnaq.abdalla.kassandra.ui.dialog;

import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.radiobutton.RadioGroupVariant;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.CloseSprintRequest;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;
import de.bushnaq.abdalla.kassandra.rest.api.PlanningOperationContext;
import de.bushnaq.abdalla.kassandra.rest.api.SprintApi;
import de.bushnaq.abdalla.kassandra.rest.api.TaskApi;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;
import de.bushnaq.abdalla.kassandra.service.insights.SprintResult;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Asks where the open tasks go, and closes the sprint.
 */
@Slf4j
public class CloseSprintDialog extends FormDialog {
    public static final String CANCEL_BUTTON       = "cancel-close-sprint-button";
    public static final String CLOSE_SPRINT_DIALOG = "close-sprint-dialog";
    public static final String CONFIRM_BUTTON      = "confirm-close-sprint-button";
    /** Stable ID of the dialog help button. */
    public static final String HELP_BUTTON_ID      = "close-sprint-dialog-help-button";
    /** The list of the open tasks. */
    public static final String OPEN_TASKS_ID       = "close-sprint-open-tasks";
    /** The field to choose another sprint. */
    public static final String SPRINT_FIELD        = "close-sprint-other-field";
    /** The question where the open tasks go. */
    public static final String TARGET_FIELD        = "close-sprint-target-field";

    private final Sprint                    backlog;
    private       Sprint                    nextSprint;
    private final ComboBox<Sprint>          otherSprint = new ComboBox<>("Sprint");
    private final Runnable                  onClosed;
    private final SprintResult              result;
    private final Sprint                    sprint;
    private final SprintApi                 sprintApi;
    private final TaskApi                   taskApi;
    private final RadioButtonGroup<Choice>  target      = new RadioButtonGroup<>("Where do the open tasks go?");

    /** One answer to the question where the tasks go. */
    private record Choice(Kind kind, String name, String hint) {
    }

    private enum Kind {NEXT, BACKLOG, OTHER}

    /**
     * Creates the dialog.
     *
     * @param sprint    the sprint with its planned tasks and work logs
     * @param targets   sprints that can get the open tasks. If the first one is in planning, it is suggested
     * @param backlog   the backlog, or {@code null}
     * @param sprintApi closes the sprint
     * @param taskApi   calculates the dates of the sprint that gets the open tasks
     * @param onClosed  is called after the sprint was closed
     */
    public CloseSprintDialog(Sprint sprint, List<Sprint> targets, Sprint backlog, SprintApi sprintApi, TaskApi taskApi, Runnable onClosed) {
        super(CLOSE_SPRINT_DIALOG, "Close " + sprint.getName() + "?", "help/close-sprint-dialog.md", HELP_BUTTON_ID);
        this.sprint    = sprint;
        this.backlog   = backlog;
        this.sprintApi = sprintApi;
        this.taskApi   = taskApi;
        this.onClosed  = onClosed;
        this.result    = SprintResult.of(sprint);
        setWidth("600px");
        List<Task> open  = new ArrayList<>(result.open());
        // Work that nobody has planned yet
        sprint.getTasks().stream().filter(CloseSprintDialog::isEmptyStory).forEach(open::add);
        LocalDateTime now = ParameterOptions.getLocalNow();

        SprintKeyNumbers.KeyNumber done = result.numbers(sprint, "", now).get(2);
        addFields(new Paragraph(open.isEmpty() ? done.value() + " of the work is done. No task is open."
                : done.value() + " of the work is done. " + (open.size() == 1 ? "1 task is still open:" : open.size() + " tasks are still open:")));
        if (!open.isEmpty()) {
            addFields(createTaskList(open));
            createTargets(targets, now);
        }
        addNote(open.isEmpty());
        setButtons("Close sprint", CONFIRM_BUTTON, "Cancel", CANCEL_BUTTON, this::closeSprint);
    }

    private static boolean isEmptyStory(Task task) {
        return task.isStory() && task.isImpactOnCost() && task.getChildTasks().isEmpty() && task.getMovedTo() == null
                && task.getTaskStatus() != TaskStatus.DONE;
    }

    private static Div createTaskList(List<Task> open) {
        Div list = new Div();
        list.setId(OPEN_TASKS_ID);
        list.addClassName("close-sprint-tasks");
        for (Task task : open) {
            Span key = new Span(task.getKey());
            key.addClassName("close-sprint-soft");
            Span rest = new Span(task.isStory() ? "no tasks yet" : SprintKeyNumbers.formatHours(task.getRemainingEstimate()) + " left");
            rest.addClassName("close-sprint-rest");
            list.add(new Div(key, new Span(task.getName()), rest));
        }
        return list;
    }

    private void createTargets(List<Sprint> targets, LocalDateTime now) {
        List<Choice>     choices = new ArrayList<>();
        Optional<Sprint> next    = targets.stream().findFirst().filter(first -> isInPlanning(first, now));
        nextSprint = next.orElse(null);
        next.ifPresent(first -> choices.add(new Choice(Kind.NEXT, first.getName(), "Next sprint"
                + (first.getStart() == null ? ", has no dates yet" : ", starts " + SprintKeyNumbers.formatDay(first.getStart(), now)))));
        if (backlog != null) {
            choices.add(new Choice(Kind.BACKLOG, "Backlog", "Decide later"));
        }
        List<Sprint> others = targets.stream().skip(next.isPresent() ? 1 : 0).toList();
        if (!others.isEmpty()) {
            choices.add(new Choice(Kind.OTHER, "Another sprint", "Choose"));
        }
        target.setId(TARGET_FIELD);
        target.addThemeVariants(RadioGroupVariant.LUMO_VERTICAL);
        target.addClassName("close-sprint-targets");
        target.setItems(choices);
        target.setRenderer(new ComponentRenderer<>(choice -> {
            Span hint = new Span(choice.hint());
            hint.addClassName("close-sprint-soft");
            Div text = new Div(new Span(choice.name()), hint);
            text.addClassName("close-sprint-target");
            return text;
        }));
        if (!choices.isEmpty()) {
            target.setValue(choices.getFirst());
        }
        otherSprint.setId(SPRINT_FIELD);
        otherSprint.setWidthFull();
        otherSprint.setItems(others);
        otherSprint.setItemLabelGenerator(other -> other.getName() + (isInPlanning(other, now) ? " (in planning)" : " (running)"));
        otherSprint.setVisible(isOther());
        target.addValueChangeListener(event -> {
            otherSprint.setVisible(isOther());
            if (isOther()) {
                otherSprint.focus();
            }
        });
        addFields(target, otherSprint);
    }

    private void addNote(boolean noOpenTasks) {
        String note = noOpenTasks ? "You can open the sprint again later."
                : "The hours that were worked stay in " + sprint.getName() + ". You can open the sprint again later.";
        long finished = sprint.getTasks().stream().filter(task -> task.isTask() && task.isImpactOnCost() && task.getMovedTo() == null
                && task.getTaskStatus() != TaskStatus.DONE && task.getRemainingEstimate().isZero()).count();
        if (finished > 0) {
            note = (finished == 1 ? "1 task has no work left. It is set to done. " : finished + " tasks have no work left. They are set to done. ") + note;
        }
        Paragraph text = new Paragraph(note);
        text.addClassName("close-sprint-soft");
        addFields(text);
    }

    private static boolean isInPlanning(Sprint sprint, LocalDateTime now) {
        return sprint.getStatus() == Status.CREATED || sprint.getStart() == null || sprint.getStart().isAfter(now);
    }

    private boolean isOther() {
        return target.getValue() != null && target.getValue().kind() == Kind.OTHER;
    }

    private void closeSprint() {
        Sprint chosen = null;
        if (target.getValue() != null) {
            chosen = switch (target.getValue().kind()) {
                case NEXT -> nextSprint;
                case BACKLOG -> backlog;
                case OTHER -> otherSprint.getValue();
            };
            if (chosen == null) {
                setFieldError(otherSprint, "Choose a sprint");
                return;
            }
        }
        PlanningOperationContext.begin(); // one step for undo
        try {
            sprintApi.close(sprint.getId(), new CloseSprintRequest(chosen == null ? null : chosen.getId(), sprint.getStart(), sprint.getEnd(),
                    result.describe(sprint.getName())));
            if (chosen != null) {
                planTarget(chosen);
            }
        } catch (Exception e) {
            log.warn("Cannot close sprint {}", sprint.getName(), e);
            VaadinUtil.handleApiException(e, "target", this::showDialogError, this::showDialogError);
            return;
        } finally {
            PlanningOperationContext.clear();
        }
        close();
        showSuccess(sprint.getName() + " is closed");
        onClosed.run();
    }

    /** The other sprint has more work now. */
    private void planTarget(Sprint chosen) {
        try {
            taskApi.schedule(chosen.getId());
        } catch (Exception e) {
            log.warn("Cannot calculate the dates of sprint {}", chosen.getName(), e); // the sprint is closed all the same
        }
    }
}
