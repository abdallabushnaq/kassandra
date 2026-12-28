/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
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
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.value.ValueChangeMode;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.TaskMode;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.dto.Worklog;
import de.bushnaq.abdalla.kassandra.rest.api.PlanningOperationContext;
import de.bushnaq.abdalla.kassandra.rest.api.TaskApi;
import de.bushnaq.abdalla.kassandra.rest.api.WorklogApi;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;
import de.bushnaq.abdalla.kassandra.ui.component.BoardRow;
import de.bushnaq.abdalla.kassandra.ui.component.ButtonMenu;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import de.bushnaq.abdalla.util.ColorUtil;
import de.bushnaq.abdalla.util.date.DateUtil;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Shows a task. The values on the left can be changed, the values on the right are calculated from the plan and the
 * logged work. Logged work is saved at once, everything else with the button "Save".
 */
@Slf4j
public class TaskDialog extends FormDialog {
    /** Stable ID of calculated task values. */
    public static final String CALCULATIONS_ID              = "task-dialog-calculations";
    public static final String CANCEL_BUTTON                = "cancel-task-dialog-button";
    /** Stable ID of the estimate range. */
    public static final String ESTIMATES_ID                 = "task-dialog-estimates";
    /** Stable ID of the dialog help button. */
    public static final String HELP_BUTTON_ID               = "task-dialog-help-button";
    /** Stable ID of the Log work button. */
    public static final String LOG_WORK_BUTTON_ID           = "task-dialog-log-work";
    /** Stable ID of the manual-scheduling toggle. */
    public static final String MANUAL_SCHEDULING_ID         = "task-dialog-manual-scheduling";
    /** Stable ID of the largest expected work. */
    public static final String MAX_ESTIMATE_FIELD_ID        = "task-dialog-max-estimate";
    /** Stable ID of the smallest expected work. */
    public static final String MIN_ESTIMATE_FIELD_ID        = "task-dialog-min-estimate";
    /** Stable ID of the task name editor. */
    public static final String NAME_FIELD_ID                = "task-dialog-name";
    /** Stable ID of the task notes editor. */
    public static final String NOTES_FIELD_ID               = "task-dialog-notes";
    /** Stable ID of the assigned person. */
    public static final String PERSON_FIELD_ID              = "task-dialog-person";
    public static final String SAVE_TASK_BUTTON             = "save-task-button";
    /** Stable ID of the button that shows all logged work. */
    public static final String SHOW_ALL_WORKLOGS_ID         = "task-dialog-show-all-worklogs";
    /** Stable ID of the manually scheduled start. */
    public static final String START_FIELD_ID               = "task-dialog-start";
    public static final String TASK_DIALOG                  = "task-dialog";
    /** Stable ID of the worklog section. */
    public static final String WORKLOGS_ID                  = "task-dialog-worklogs";
    /** Prefix for the choice that deletes a worklog, followed by the worklog ID. */
    public static final String WORKLOG_DELETE_BUTTON_PREFIX = "task-dialog-worklog-delete-";
    /** Prefix for the choice that changes a worklog, followed by the worklog ID. */
    public static final String WORKLOG_EDIT_BUTTON_PREFIX   = "task-dialog-worklog-edit-";
    /** Prefix for the menu of a worklog, followed by the worklog ID. */
    public static final String WORKLOG_MENU_BUTTON_PREFIX   = "task-dialog-worklog-menu-";

    private static final int               SHOWN_WORKLOGS = 3;
    private static final DateTimeFormatter SHORT_DAY      = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
    private static final String            WRONG_TIME     = "Write a time such as 3h 45m";

    private final Binder<Task>    binder       = new Binder<>(Task.class);
    private final Div             calculations = new Div();
    private final UUID            currentUserId;
    private final Runnable        onRefresh;
    private       boolean         showAllWorklogs;
    private final Task            task;
    private final TaskApi         taskApi;
    private final Map<UUID, User> userMap;
    private final WorklogApi      worklogApi;
    private final Div             worklogRows  = new Div();

    /**
     * Creates a dialog for a task, a story or a milestone.
     *
     * @param task          the task with its sprint
     * @param taskApi       saves the task
     * @param worklogApi    saves logged work
     * @param userMap       the people
     * @param currentUserId ID of the logged-in user, may be {@code null}
     * @param onRefresh     called after each saved change
     */
    public TaskDialog(Task task, TaskApi taskApi, WorklogApi worklogApi,
                      Map<UUID, User> userMap, UUID currentUserId, Runnable onRefresh) {
        super(TASK_DIALOG, (task.isMilestone() ? "Milestone " : task.isStory() ? "Story " : "Task ") + task.getKey(), "help/task-dialog.md", HELP_BUTTON_ID);
        this.task          = task;
        this.taskApi       = taskApi;
        this.worklogApi    = worklogApi;
        this.userMap       = userMap;
        this.currentUserId = currentUserId;
        this.onRefresh     = onRefresh;
        addClassName("task-dialog");
        setWidth("920px");
        String context = Stream.of(task.getParentTask() == null ? null : task.getParentTask().getName(), task.getSprint() == null ? null : task.getSprint().getName())
                .filter(Objects::nonNull).collect(Collectors.joining(", "));
        if (!context.isEmpty()) {
            setContext(context);
        }

        Div values = new Div(calculations);
        values.addClassName("task-dialog-values");
        calculations.setId(CALCULATIONS_ID);
        if (task.isTask()) {
            values.add(createWorklogSection());
        }
        Div columns = new Div(createFields(), values);
        columns.addClassName("task-dialog-columns");
        addFields(columns);
        Button saveButton = setButtons("Save", SAVE_TASK_BUTTON, isSprintClosed() ? "Close" : "Cancel", CANCEL_BUTTON, this::save);
        showValues();
        binder.readBean(task);
        if (isSprintClosed()) {
            binder.setReadOnly(true);
            saveButton.setVisible(false);
            setSubtitle("The sprint is closed, so this task stays as it is.");
        }
    }

    /** A closed sprint is a record. */
    private boolean isSprintClosed() {
        return task.getSprint() != null && task.getSprint().isClosed();
    }

    // ---- the fields

    private Div createFields() {
        Div fields = new Div();
        fields.addClassName("task-dialog-fields");

        TextField nameField = new TextField("Name");
        nameField.setId(NAME_FIELD_ID);
        nameField.setValueChangeMode(ValueChangeMode.EAGER);
        binder.forField(nameField).asRequired("Give the task a name").withValidator(name -> !name.isBlank(), "Give the task a name")
                .bind(Task::getName, Task::setName);
        fields.add(nameField);
        if (task.isTask()) {
            fields.add(createPersonField(), createEstimateFields());
        }
        if (!task.isStory()) {
            fields.add(createStartFields()); // the start of a story comes from its tasks
        }

        TextArea notesField = new TextArea("Notes");
        notesField.setId(NOTES_FIELD_ID);
        notesField.setMinRows(4);
        notesField.setMaxRows(10);
        notesField.setValueChangeMode(ValueChangeMode.EAGER);
        binder.forField(notesField).bind(Task::getNotes, Task::setNotes);
        fields.add(notesField);
        return fields;
    }

    private ComboBox<User> createPersonField() {
        ComboBox<User> personField = new ComboBox<>("Person");
        personField.setId(PERSON_FIELD_ID);
        personField.setClearButtonVisible(true);
        personField.setPlaceholder("Nobody");
        personField.setItemLabelGenerator(User::getName);
        personField.setItems(userMap.values().stream().sorted(Comparator.comparing(User::getName, String.CASE_INSENSITIVE_ORDER)).toList());
        binder.forField(personField).bind(edited -> edited.getResourceId() == null ? null : userMap.get(edited.getResourceId()),
                (edited, person) -> edited.setResourceId(person == null ? null : person.getId()));
        return personField;
    }

    private Div createEstimateFields() {
        TextField minimumField = createTimeField("Minimum", MIN_ESTIMATE_FIELD_ID);
        TextField maximumField = createTimeField("Maximum", MAX_ESTIMATE_FIELD_ID);
        // Without a minimum, the task would become a story
        binder.forField(minimumField).withConverter(TaskDialog::parse, TaskDialog::formatEstimate, WRONG_TIME)
                .withValidator(minimum -> !minimum.isZero(), "Enter the least time you expect")
                .bind(Task::getMinEstimate, (edited, minimum) -> {
                    edited.setMinEstimate(minimum);
                    if (edited.getWorklogs().isEmpty()) {
                        edited.setRemainingEstimate(minimum); // nobody has worked on it yet
                    }
                });
        binder.forField(maximumField).withConverter(TaskDialog::parse, TaskDialog::formatEstimate, WRONG_TIME)
                .withValidator(maximum -> maximum.isZero() || !isLess(maximum, minimumField.getValue()), "The maximum is less than the minimum")
                .bind(Task::getMaxEstimate, Task::setMaxEstimate);
        Div row = createRow(minimumField, maximumField);
        row.setId(ESTIMATES_ID);
        return row;
    }

    private static TextField createTimeField(String label, String id) {
        TextField field = new TextField(label);
        field.setId(id);
        field.setPlaceholder("3h 45m");
        field.setValueChangeMode(ValueChangeMode.EAGER);
        return field;
    }

    private Div createStartFields() {
        Checkbox manualField = new Checkbox("Set the start by hand");
        manualField.setId(MANUAL_SCHEDULING_ID);
        if (task.getStart() != null && task.getTaskMode() != TaskMode.MANUALLY_SCHEDULED) {
            manualField.setHelperText("Now Kassandra plans the start: " + SprintKeyNumbers.formatDay(task.getStart(), ParameterOptions.getLocalNow()));
        }
        binder.forField(manualField).bind(edited -> edited.getTaskMode() == TaskMode.MANUALLY_SCHEDULED,
                (edited, manual) -> edited.setTaskMode(manual ? TaskMode.MANUALLY_SCHEDULED : TaskMode.AUTO_SCHEDULED));

        DateTimePicker startField = new DateTimePicker("Start");
        startField.setId(START_FIELD_ID);
        startField.setDatePickerI18n(createDateFormat());
        startField.setVisible(false);
        binder.forField(startField).withValidator(start -> start != null || !manualField.getValue(), "Choose the start")
                .bind(Task::getStart, (edited, start) -> {
                    if (manualField.getValue()) {
                        edited.setStart(start);
                    }
                });
        manualField.addValueChangeListener(event -> startField.setVisible(event.getValue()));
        Div group = new Div(manualField, startField);
        group.addClassName("form-dialog-group");
        return group;
    }

    private static String formatEstimate(Duration estimate) {
        return estimate == null || estimate.isZero() ? "" : DateUtil.createHoursString(estimate);
    }

    private static boolean isLess(Duration maximum, String minimum) {
        try {
            return maximum.compareTo(parse(minimum)) < 0;
        } catch (IllegalArgumentException e) {
            return false; // the minimum has its own message
        }
    }

    private static Duration parse(String text) {
        return text == null || text.isBlank() ? Duration.ZERO : DateUtil.parseWorkDayDurationString(text.strip());
    }

    private void save() {
        List<Object> plan = getPlan();
        if (!check(binder) || !binder.writeBeanIfValid(task)) {
            return;
        }
        PlanningOperationContext.begin(); // one step for undo
        try {
            taskApi.update(task);
            if (!plan.equals(getPlan())) {
                taskApi.schedule(task.getSprintId());
            }
            showSuccess("Task changed");
            refresh();
            close();
        } catch (Exception e) {
            log.error("Cannot save task {}", task.getId(), e);
            VaadinUtil.handleApiException(e, Map.of(), this::showDialogError);
        } finally {
            PlanningOperationContext.clear();
        }
    }

    /** The values that change the dates of the sprint. */
    private List<Object> getPlan() {
        return Arrays.asList(task.getMinEstimate(), task.getMaxEstimate(), task.getResourceId(), task.getTaskMode(),
                task.getTaskMode() == TaskMode.MANUALLY_SCHEDULED ? task.getStart() : null);
    }

    private void refresh() {
        if (onRefresh != null) {
            onRefresh.run();
        }
    }

    // ---- the calculated values

    private void showValues() {
        calculations.removeAll();
        LocalDateTime now    = ParameterOptions.getLocalNow();
        boolean       done   = task.getEffectiveStatus() == TaskStatus.DONE;
        Duration      worked = sum(Task::getTimeSpent);
        Duration      left   = sum(Task::getRemainingEstimate);
        if (!task.isMilestone()) {
            long percent = done ? 100 : worked.isZero() ? 0 : Math.round(100.0 * worked.toSeconds() / worked.plus(left).toSeconds());
            Span value   = new Span(done ? "Done" : DateUtil.createHoursString(left) + " left");
            value.addClassName("task-dialog-left");
            Span note = new Span(done ? "" : percent + "% done");
            note.addClassName("form-dialog-hint");
            Div line = new Div(value, note);
            line.addClassName("task-dialog-summary");

            Div  part   = new Div();
            User person = task.getResourceId() == null ? null : userMap.get(task.getResourceId());
            part.setWidth(Math.min(100, percent) + "%");
            if (person != null) {
                part.getStyle().set("background", ColorUtil.colorToHexString(person.getColor())); // the color of the person in the chart
            }
            Div bar = new Div(part);
            bar.addClassName("task-card-progress");
            calculations.add(line, bar);
            addValue("Status", BoardRow.getStatusName(task.getEffectiveStatus()), false);
            addValue("Worked", DateUtil.createHoursString(worked), false);
        }
        if (task.getStart() != null) {
            String start  = SHORT_DAY.format(task.getStart());
            String finish = task.getFinish() == null ? start : SHORT_DAY.format(task.getFinish());
            addValue("Planned", start.equals(finish) ? start : start + " to " + finish, false);
        }
        if (task.isTask() && task.getMaxEstimate() != null && !task.getMaxEstimate().isZero()) {
            Duration over = worked.plus(left).minus(task.getMaxEstimate());
            if (over.compareTo(Duration.ofMinutes(30)) >= 0) {
                addValue("Over the maximum", SprintKeyNumbers.formatHours(over), true);
            }
        }
        if (task.isCritical() && !done) {
            addValue("Critical path", "Yes", true);
        }
        String blocked = getBlockedTasks();
        if (!blocked.isEmpty()) {
            addValue("Blocks", blocked, false);
        }
    }

    private void addValue(String label, String value, boolean warning) {
        Span text = new Span(value);
        if (warning) {
            text.addClassName("task-dialog-warning");
        }
        Div row = new Div(new Span(label), text);
        row.addClassName("task-dialog-value");
        calculations.add(row);
    }

    /** Lists the tasks that wait for this one. */
    private String getBlockedTasks() {
        if (task.getSprint() == null) {
            return "";
        }
        return task.getSprint().getTasks().stream()
                .filter(other -> other.getPredecessors().stream().anyMatch(relation -> relation.isVisible() && task.getId().equals(relation.getPredecessorId())))
                .map(Task::getKey).sorted(Comparator.comparing(String::length).thenComparing(Comparator.naturalOrder())).collect(Collectors.joining(", "));
    }

    /** A story has no work of its own. */
    private Duration sum(Function<Task, Duration> value) {
        Stream<Task> tasks = task.isStory() ? task.getChildTasks().stream().filter(Task::isTask) : Stream.of(task);
        return tasks.map(value).filter(Objects::nonNull).reduce(Duration.ZERO, Duration::plus);
    }

    // ---- the logged work

    private Div createWorklogSection() {
        Button logWorkButton = new Button("Log work", VaadinIcon.CLOCK.create(), event -> openWorklogDialog(null));
        logWorkButton.setId(LOG_WORK_BUTTON_ID);
        logWorkButton.addThemeVariants(ButtonVariant.LUMO_SMALL);
        if (currentUserId == null || !currentUserId.equals(task.getResourceId())) {
            logWorkButton.setEnabled(false);
            logWorkButton.setTooltipText("Only the person of this task can log work");
        }
        logWorkButton.setVisible(!isSprintClosed());
        Div head = new Div(new H3("Work log"), logWorkButton);
        head.addClassName("task-dialog-worklog-head");
        Div section = new Div(head, worklogRows);
        section.setId(WORKLOGS_ID);
        worklogRows.addClassName("task-dialog-worklogs");
        showWorklogs();
        return section;
    }

    private void showWorklogs() {
        worklogRows.removeAll();
        List<Worklog> worklogs = task.getWorklogs().stream()
                .sorted(Comparator.comparing(Worklog::getStart, Comparator.nullsFirst(Comparator.naturalOrder())).reversed()).toList();
        if (worklogs.isEmpty()) {
            Span empty = new Span("Nobody has worked on this task yet.");
            empty.addClassName("form-dialog-hint");
            worklogRows.add(empty);
        }
        worklogs.stream().limit(showAllWorklogs ? worklogs.size() : SHOWN_WORKLOGS).map(this::createWorklogRow).forEach(worklogRows::add);
        if (worklogs.size() > SHOWN_WORKLOGS && !showAllWorklogs) {
            Button showAll = new Button("Show all " + worklogs.size() + " entries", event -> {
                showAllWorklogs = true;
                showWorklogs();
            });
            showAll.setId(SHOW_ALL_WORKLOGS_ID);
            showAll.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
            worklogRows.add(showAll);
        }
    }

    private Div createWorklogRow(Worklog worklog) {
        Div    text   = new Div(new Span(formatDay(worklog)));
        User   author = worklog.getAuthorId() == null || worklog.getAuthorId().equals(task.getResourceId()) ? null : userMap.get(worklog.getAuthorId());
        String note   = Stream.of(author == null ? null : author.getName(), worklog.getComment()).filter(part -> part != null && !part.isBlank())
                .collect(Collectors.joining(": "));
        if (!note.isEmpty()) {
            Span comment = new Span(note);
            comment.addClassName("form-dialog-hint");
            text.add(comment);
        }
        Div row = new Div(text, new Span(DateUtil.createHoursString(worklog.getTimeSpent())));
        row.addClassNames("task-dialog-value", "task-dialog-worklog");
        // Only the author and administrators can change logged work
        if (!isSprintClosed() && currentUserId != null && (currentUserId.equals(worklog.getAuthorId()) || SecurityUtils.isAdmin())) {
            Button menuButton = new Button(VaadinIcon.ELLIPSIS_DOTS_H.create());
            menuButton.setId(WORKLOG_MENU_BUTTON_PREFIX + worklog.getId());
            menuButton.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
            menuButton.setAriaLabel("More for the work on " + formatDay(worklog));
            menuButton.addClickListener(event -> {
                ButtonMenu menu = new ButtonMenu(menuButton, "Logged work");
                menu.addItem("Edit", WORKLOG_EDIT_BUTTON_PREFIX + worklog.getId(), () -> openWorklogDialog(worklog));
                menu.addItem("Delete", WORKLOG_DELETE_BUTTON_PREFIX + worklog.getId(), () -> confirmDelete(worklog));
                menu.openOnce();
            });
            row.add(menuButton);
        }
        return row;
    }

    private static String formatDay(Worklog worklog) {
        return worklog.getStart() == null ? "No day" : SprintKeyNumbers.formatDay(worklog.getStart(), ParameterOptions.getLocalNow());
    }

    /**
     * Opens the dialog for logged work. It changes the task too.
     *
     * @param worklog the entry to change, or {@code null} for new work
     */
    private void openWorklogDialog(Worklog worklog) {
        new WorklogDialog(worklog, task, taskApi, worklogApi, saved -> refreshWorklogs(), currentUserId).open();
    }

    private void confirmDelete(Worklog worklog) {
        new ConfirmDialog("Delete logged work", "Delete " + DateUtil.createHoursString(worklog.getTimeSpent()) + " of work on " + formatDay(worklog) + "?",
                "Delete", () -> delete(worklog)).open();
    }

    private void delete(Worklog worklog) {
        try {
            worklogApi.deleteById(worklog.getId());
            // The last entry that is left says how much work is left
            task.add(task.getWorklogs().stream().filter(other -> other != worklog).toList());
            task.recalculate();
            taskApi.update(task);
            refreshWorklogs();
            showSuccess("Logged work deleted");
        } catch (Exception e) {
            log.error("Cannot delete worklog {}", worklog.getId(), e);
            VaadinUtil.handleApiException(e, Map.of(), this::showDialogError);
        }
    }

    private void refreshWorklogs() {
        showWorklogs();
        showValues();
        refresh();
    }
}
