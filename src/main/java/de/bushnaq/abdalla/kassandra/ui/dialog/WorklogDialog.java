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

package de.bushnaq.abdalla.kassandra.ui.dialog;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.Availability;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.dto.UserWorkWeek;
import de.bushnaq.abdalla.kassandra.dto.WorkDaySchedule;
import de.bushnaq.abdalla.kassandra.dto.Worklog;
import de.bushnaq.abdalla.kassandra.rest.api.PlanningOperationContext;
import de.bushnaq.abdalla.kassandra.rest.api.TaskApi;
import de.bushnaq.abdalla.kassandra.rest.api.WorklogApi;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import de.bushnaq.abdalla.util.date.DateUtil;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Saves the time a person worked on a task. The work that is left is calculated and can be corrected.
 */
@Slf4j
public class WorklogDialog extends FormDialog {
    public static final  String CANCEL_BUTTON        = "cancel-worklog-button";
    public static final  String COMMENT_FIELD        = "worklog-comment-field";
    /** ID of the field for the day of the work. */
    public static final  String DAY_FIELD            = "worklog-day-field";
    /** Checkbox that finishes the task. */
    public static final  String DONE_FIELD           = "worklog-done-field";
    /** ID of the button that enters a full working day. */
    public static final  String FULL_DAY_BUTTON      = "worklog-full-day-button";
    /** ID of the button that enters half a working day. */
    public static final  String HALF_DAY_BUTTON      = "worklog-half-day-button";
    /** Stable ID of the dialog help button. */
    public static final  String HELP_BUTTON_ID       = "worklog-dialog-help-button";
    /** ID of the button that enters one hour. */
    public static final  String ONE_HOUR_BUTTON      = "worklog-one-hour-button";
    public static final  String SAVE_BUTTON          = "save-worklog-button";
    public static final  String TIME_REMAINING_FIELD = "worklog-time-remaining-field";
    public static final  String TIME_SPENT_FIELD     = "worklog-time-spent-field";
    public static final  String WORKLOG_DIALOG       = "worklog-dialog";
    public static final  String TITLE_ID             = WORKLOG_DIALOG + TITLE_SUFFIX;
    private static final String TASK_IS_DONE         = "The task is done";
    private static final String WRONG_TIME           = "Write a time such as 3h 45m";

    private final TextArea              commentField       = new TextArea("Comment, optional");
    private final UUID                  currentUserId;
    private final DatePicker            dayField           = new DatePicker("Day");
    private final Checkbox              doneField          = new Checkbox(TASK_IS_DONE);
    private final Worklog               existingWorklog;
    /** The work left without the time of this entry, or null without an estimate. */
    private final Duration              leftBefore;
    private final Consumer<Worklog>     onSave;
    private final Map<Button, Duration> suggestions        = new LinkedHashMap<>();
    private final Task                  task;
    private final TaskApi               taskApi;
    private final TextField             timeRemainingField = new TextField("Left after that");
    private final TextField             timeSpentField     = new TextField("Worked");
    private final WorklogApi            worklogApi;

    /**
     * Creates a dialog for new work on a task.
     *
     * @param task          the task
     * @param taskApi       saves the task
     * @param worklogApi    saves the work
     * @param onSave        gets the saved work
     * @param currentUserId ID of the logged-in user
     */
    public WorklogDialog(Task task, TaskApi taskApi, WorklogApi worklogApi, Consumer<Worklog> onSave, UUID currentUserId) {
        this(null, task, taskApi, worklogApi, onSave, currentUserId);
    }

    /**
     * Creates a dialog for work on a task.
     *
     * @param existingWorklog the entry to change, or {@code null} for new work
     * @param task            the task
     * @param taskApi         saves the task
     * @param worklogApi      saves the work
     * @param onSave          gets the saved work
     * @param currentUserId   ID of the logged-in user
     */
    public WorklogDialog(Worklog existingWorklog, Task task, TaskApi taskApi, WorklogApi worklogApi, Consumer<Worklog> onSave, UUID currentUserId) {
        super(WORKLOG_DIALOG, existingWorklog != null ? "Edit logged work" : "Log work", "help/worklog-dialog.md", HELP_BUTTON_ID);
        this.existingWorklog = existingWorklog;
        this.task            = task;
        this.taskApi         = taskApi;
        this.worklogApi      = worklogApi;
        this.onSave          = onSave;
        this.currentUserId   = currentUserId;
        this.leftBefore      = calculateLeftBefore(existingWorklog, task);
        setSubtitle(task.getKey() + " " + task.getName());

        timeSpentField.setId(TIME_SPENT_FIELD);
        timeSpentField.setPlaceholder("3h 45m");
        timeSpentField.setValueChangeMode(ValueChangeMode.EAGER);
        timeSpentField.addValueChangeListener(event -> {
            timeSpentField.setInvalid(false);
            showSuggestions();
            subtract();
        });

        Div suggestionRow = new Div();
        suggestionRow.addClassName("form-dialog-suggestions");
        Duration fullDay = getFullDay(task, ParameterOptions.getLocalNow().toLocalDate());
        suggestionRow.add(createSuggestion("Full day", FULL_DAY_BUTTON, fullDay),
                createSuggestion("Half day", HALF_DAY_BUTTON, Duration.ofMinutes(fullDay.toMinutes() / 2)),
                createSuggestion("1h", ONE_HOUR_BUTTON, Duration.ofHours(1)));

        timeRemainingField.setId(TIME_REMAINING_FIELD);
        timeRemainingField.setPlaceholder("2h 30m");
        timeRemainingField.setValueChangeMode(ValueChangeMode.EAGER);
        timeRemainingField.addValueChangeListener(event -> {
            timeRemainingField.setInvalid(false);
            Duration left = parse(event.getValue());
            doneField.setLabel(left != null && left.isZero() ? "Nothing is left. The task is done" : TASK_IS_DONE);
        });
        if (leftBefore != null) {
            timeRemainingField.setValue(DateUtil.createHoursString(leftBefore));
            timeRemainingField.setHelperText("Kassandra subtracts the time from " + DateUtil.createHoursString(leftBefore) + ". Change it if you know better.");
        }

        Div worked = new Div(timeSpentField, suggestionRow);
        worked.addClassName("form-dialog-group");
        timeSpentField.setWidthFull();
        addFields(worked, timeRemainingField);
        if (existingWorklog == null) {
            doneField.setId(DONE_FIELD);
            doneField.addValueChangeListener(event -> timeRemainingField.setEnabled(!event.getValue()));
            addFields(doneField);
        }

        dayField.setId(DAY_FIELD);
        dayField.setI18n(createDateFormat());
        commentField.setId(COMMENT_FIELD);
        commentField.setMinRows(1);
        commentField.setValueChangeMode(ValueChangeMode.EAGER);
        addFields(createRow(dayField, commentField));

        if (existingWorklog != null) {
            timeSpentField.setValue(DateUtil.createHoursString(existingWorklog.getTimeSpent()));
            if (existingWorklog.getTimeRemainingEstimate() != null) {
                timeRemainingField.setValue(DateUtil.createHoursString(existingWorklog.getTimeRemainingEstimate()));
            }
            commentField.setValue(existingWorklog.getComment() != null ? existingWorklog.getComment() : "");
        }
        dayField.setValue(getStart().toLocalDate());
        setButtons("Save", SAVE_BUTTON, "Cancel", CANCEL_BUTTON, this::save);
        setFirstField(timeSpentField);
    }

    /**
     * Calculates the work that was left before an entry.
     */
    static Duration calculateLeftBefore(Worklog worklog, Task task) {
        if (worklog != null && worklog.getTimeRemainingEstimate() != null) {
            return worklog.getTimeRemainingEstimate().plus(worklog.getTimeSpent());
        }
        return task.getRemainingEstimate();
    }

    private Button createSuggestion(String text, String id, Duration duration) {
        Button button = new Button(text, event -> {
            timeSpentField.setValue(DateUtil.createHoursString(duration));
            timeSpentField.focus();
        });
        button.setId(id);
        button.addThemeVariants(ButtonVariant.LUMO_SMALL);
        button.setTooltipText(DateUtil.createHoursString(duration));
        suggestions.put(button, duration);
        return button;
    }

    /**
     * Calculates how long the assigned person works on a day. Someone who works half of the time has a shorter full day.
     */
    static Duration getFullDay(Task task, LocalDate day) {
        User         person   = task.getSprint() == null ? null : task.getAssignedUser();
        UserWorkWeek workWeek = person == null ? null : person.getEffectiveUserWorkWeek(day);
        double       minutes  = 450;
        if (workWeek != null && workWeek.getWorkWeek() != null) {
            WorkDaySchedule schedule = workWeek.getWorkWeek().getScheduleForDay(day.getDayOfWeek());
            minutes = schedule != null && schedule.isWorkingDay() ? workWeek.getWorkWeek().computeMinutesForSchedule(schedule)
                    : workWeek.getWorkWeek().computeMinutesPerDay();
        }
        double part = person == null ? 1 : person.getAvailabilities().stream().filter(availability -> !availability.getStart().isAfter(day))
                .max(Comparator.comparing(Availability::getStart)).map(availability -> (double) availability.getAvailability()).orElse(1.0);
        long total = Math.round(minutes * part);
        return Duration.ofMinutes(total > 0 ? total : Math.round(minutes));
    }

    /** The time of the entry. New work was done just now. */
    private LocalDateTime getStart() {
        return existingWorklog != null && existingWorklog.getStart() != null ? existingWorklog.getStart() : ParameterOptions.getLocalNow();
    }

    /**
     * An entry that is not the last one does not change what is left now.
     */
    private boolean isLatest() {
        return task.getWorklogs().stream().filter(worklog -> worklog != existingWorklog && worklog.getStart() != null)
                .noneMatch(worklog -> worklog.getStart().isAfter(existingWorklog.getStart()));
    }

    /**
     * Reads a time.
     *
     * @return the time, or {@code null} if it is missing or wrong
     */
    private static Duration parse(String text) {
        try {
            return text == null || text.isBlank() ? null : DateUtil.parseWorkDayDurationString(text.strip());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void save() {
        Duration timeSpent     = parse(timeSpentField.getValue());
        boolean  done          = doneField.getValue();
        Duration timeRemaining = done ? Duration.ZERO : parse(timeRemainingField.getValue()); // a finished task has no work left
        setFieldError(dayField, dayField.getValue() == null ? "Choose a day" : null);
        setFieldError(timeRemainingField, timeRemaining == null ? WRONG_TIME : null);
        setFieldError(timeSpentField, timeSpent == null ? WRONG_TIME : timeSpent.isZero() ? "Enter more than 0h" : null);
        if (timeSpentField.isInvalid() || timeRemainingField.isInvalid() || dayField.isInvalid()) {
            return;
        }
        LocalDateTime start = dayField.getValue().atTime(getStart().toLocalTime());
        PlanningOperationContext.begin();
        try {
            Worklog worklog = existingWorklog != null ? change(timeSpent, timeRemaining, start) : create(timeSpent, timeRemaining, start, done);
            showSuccess(done ? "Work logged, " + task.getKey() + " is done" : existingWorklog != null ? "Logged work changed" : "Work logged");
            if (onSave != null) {
                onSave.accept(worklog);
            }
            close();
        } catch (Exception e) {
            log.error("Cannot save the work on task {}", task.getId(), e);
            VaadinUtil.handleApiException(e, Map.of(), this::showDialogError);
        } finally {
            PlanningOperationContext.clear();
        }
    }

    private Worklog create(Duration timeSpent, Duration timeRemaining, LocalDateTime start, boolean done) {
        Worklog worklog = new Worklog();
        worklog.setTaskId(task.getId());
        worklog.setSprintId(task.getSprintId());
        worklog.setTimeSpent(timeSpent);
        worklog.setTimeRemainingEstimate(timeRemaining);
        worklog.setComment(commentField.getValue());
        worklog.setAuthorId(currentUserId);
        worklog.setUpdateAuthorId(currentUserId);
        worklog.setStart(start);
        Worklog saved = worklogApi.persist(worklog);

        task.addWorklog(saved);
        task.setRemainingEstimate(timeRemaining);
        if (done) {
            task.setTaskStatus(TaskStatus.DONE);
        } else if (task.getTaskStatus() == TaskStatus.TODO) {
            task.setTaskStatus(TaskStatus.IN_PROGRESS); // the first work starts the task
        }
        taskApi.update(task);
        return saved;
    }

    private Worklog change(Duration timeSpent, Duration timeRemaining, LocalDateTime start) {
        Duration total = task.getTimeSpent().minus(existingWorklog.getTimeSpent()).plus(timeSpent);
        // The task has the same object in its list
        existingWorklog.setTimeSpent(timeSpent);
        existingWorklog.setTimeRemainingEstimate(timeRemaining);
        existingWorklog.setComment(commentField.getValue());
        existingWorklog.setStart(start);
        existingWorklog.setUpdateAuthorId(currentUserId);

        task.setTimeSpent(total.isNegative() ? Duration.ZERO : total);
        if (isLatest()) {
            task.setRemainingEstimate(timeRemaining);
        }
        task.recalculate();
        worklogApi.update(existingWorklog);
        taskApi.update(task);
        return existingWorklog;
    }

    /** Marks the button with the entered time. */
    private void showSuggestions() {
        Duration timeSpent = parse(timeSpentField.getValue());
        suggestions.forEach((button, duration) -> {
            button.setClassName("selected", duration.equals(timeSpent));
            button.getElement().setAttribute("aria-pressed", String.valueOf(duration.equals(timeSpent)));
        });
    }

    /** Subtracts the entered time from the work left. While the user is still typing, nothing changes. */
    private void subtract() {
        Duration timeSpent = timeSpentField.isEmpty() ? Duration.ZERO : parse(timeSpentField.getValue());
        if (leftBefore != null && timeSpent != null) {
            Duration left = leftBefore.minus(timeSpent);
            timeRemainingField.setValue(DateUtil.createHoursString(left.isNegative() ? Duration.ZERO : left));
        }
    }
}
