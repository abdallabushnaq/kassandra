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

import com.vaadin.flow.component.ClientCallable;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Focusable;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.ComboBoxVariant;
import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.component.datetimepicker.DateTimePickerVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.grid.dnd.GridDropLocation;
import com.vaadin.flow.component.grid.dnd.GridDropMode;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.textfield.TextFieldVariant;
import com.vaadin.flow.component.treegrid.TreeGrid;
import com.vaadin.flow.data.provider.hierarchy.TreeData;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.service.insights.PlanCheck;
import de.bushnaq.abdalla.kassandra.ui.dialog.DependencyDialog;
import de.bushnaq.abdalla.util.date.DateUtil;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Log4j2
public class TaskGrid extends TreeGrid<Task> {
    public static final String                            DRAG_MODE_DEPENDENCY                = "dependency";
    public static final String                            DRAG_MODE_REORDER                   = "reorder";
    public static final String                            TASK_GRID_ADD_PREFIX                = "task-grid-add-";
    public static final String                            TASK_GRID_ASSIGNED_PREFIX           = "task-grid-assigned-";
    public static final String                            TASK_GRID_DELETE_BUTTON_PREFIX      = "task-grid-delete-button-prefix-";
    public static final String                            TASK_GRID_DEPENDENCY_PREFIX         = "task-grid-dependency-";
    public static final String                            TASK_GRID_KEY_PREFIX                = "task-grid-key-";
    public static final String                            TASK_GRID_MANUALLY_SCHEDULED_PREFIX = "task-grid-manually-scheduled-";
    public static final String                            TASK_GRID_MAX_EST_PREFIX            = "task-grid-max-est-";
    public static final String                            TASK_GRID_MENU_PREFIX               = "task-grid-menu-";
    public static final String                            TASK_GRID_MIN_EST_PREFIX            = "task-grid-min-est-";
    public static final String                            TASK_GRID_MOVE_PREFIX               = "task-grid-move-";
    public static final String                            TASK_GRID_NAME_PREFIX               = "task-grid-name-";
    public static final String                            TASK_GRID_START_PREFIX              = "task-grid-start-";
    private static final DateTimeFormatter                DAY                                 = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
    private static final DateTimeFormatter                DAY_AND_TIME                        = DateTimeFormatter.ofPattern("MMMM d, yyyy, HH:mm", Locale.ENGLISH);
    private             Grid.Column<Task>                 actionColumn;
    private             Grid.Column<Task>                 afterColumn;
    private final       List<User>                        allUsers                            = new ArrayList<>();
    private             boolean                           backlog;              // Table of the tasks without a sprint
    private final       TaskClipboardHandler              clipboardHandler;
    private final       Clock                             clock;
    @Setter
    private             CrossGridDragDropCoordinator      dragDropCoordinator; // Coordinator for cross-grid drag & drop
    private             String                            dragMode;
    private             Task                              draggedTask;          // Track the currently dragged task
    /**
     * -- SETTER --
     * Set whether items should be expanded initially when data is loaded.
     * Must be called before updateData() to take effect.
     *
     * @param expandInitially true to expand all items initially, false to keep them collapsed
     */
    @Setter
    private             boolean                           expandInitially                     = true; // Control whether to expand all items on first load
    private final       Set<UUID>                         expandedTaskIds                     = new HashSet<>(); // Track expanded task IDs for state preservation
    private             String                            externalDragMode;     // Drag mode from external grid
    private             TaskGrid                          externalDragSource;   // Source grid for cross-grid drags
    private             Task                              externalDraggedTask;  // Task being dragged from another grid
    private             String                            focusFieldId;         // Field to focus when the edit mode opens
    private             boolean                           isCtrlKeyPressed                    = false; // Track if Ctrl key is pressed during drop
    @Getter
    private             boolean                           isEditMode                          = false;// Edit mode state management
    private             boolean                           isFirstLoad                         = true; // Track if this is the first data load for current sprint
    private final       JsonMapper                        jsonMapper;
    private final       Locale                            locale;
    @Getter
    private final       Set<Task>                         modifiedTasks                       = new HashSet<>();
    @Getter
    private final       Set<Task>                         newTasks                            = new HashSet<>();
    @Setter
    private             java.util.function.Consumer<Task> onDeleteTask;
    @Setter
    private             Runnable                          onEdit                              = () -> { };
    /** Moves a task between the plan and the backlog. */
    @Setter
    private             java.util.function.Consumer<Task> onMoveTask;
    @Setter
    private             Runnable                          onSaveAllChangesAndRefresh;
    private             Grid.Column<Task>                 maximumColumn;
    private             Grid.Column<Task>                 minimumColumn;
    private             Grid.Column<Task>                 nameColumn;
    private             Grid.Column<Task>                 personColumn;
    private             Grid.Column<Task>                 startColumn;
    @Getter
    private             Sprint                            sprint;
    @Getter
    private             List<Task>                        taskOrder                           = new ArrayList<>(); // Track current order in memory


    public TaskGrid(Clock clock, Locale locale, JsonMapper jsonMapper) {
        this.clock            = clock;
        this.locale           = locale;
        this.jsonMapper       = jsonMapper;
        this.clipboardHandler = new TaskClipboardHandler(
                this,
                jsonMapper
        );

        setSelectionMode(SelectionMode.SINGLE);
        addClassName("task-grid"); // Add CSS class for styling
        addThemeVariants(GridVariant.LUMO_NO_BORDER);
        createGridColumns();
        setupDragAndDrop();
        setupKeyboardNavigation();
        setupExpansionListeners();

        // Set height to auto instead of 100% to allow grid to take only needed space
        setHeight("auto");
        setAllRowsVisible(true);


    }

    /**
     * Add expansion state for a task being received from another grid.
     *
     * @param taskId The ID of the task being received
     */
    public void addExpansionState(UUID taskId) {
        expandedTaskIds.add(taskId);
    }

    public void addTask(Task task) {
        task.setSprint(sprint);
        task.setSprintId(sprint.getId());
        sprint.addTask(task);
        if (!taskOrder.contains(task)) {
            taskOrder.add(task);
        }
        newTasks.add(task);
        if (!task.isStory()) {
            indentTask(task);
        } else {
            markTaskAsModified(task);
        }
        onSaveAllChangesAndRefresh.run();
    }

    /**
     * Recursively add a task and its children to a flat list.
     */
    private void addTaskAndChildren(List<Task> list, Task task) {
        list.add(task);
        for (Task child : task.getChildTasks()) {
            addTaskAndChildren(list, child);
        }
    }

    /**
     * Assign a user to a newly created task.
     * First tries to find a task above in the ordered list with an assigned user.
     * If not found, assigns the currently logged-in user.
     */
    private void assignUserToNewTask(Task newTask, User loggedInUser) {
        UUID assignedUserId = null;

        // Find the index of the new task in the ordered list
        int newTaskIndex = taskOrder.indexOf(newTask);

        // Look for a task above with an assigned user
        if (newTaskIndex > 0) {
            for (int i = newTaskIndex - 1; i >= 0; i--) {
                Task previousTask = taskOrder.get(i);
                if (previousTask.getResourceId() != null) {
                    assignedUserId = previousTask.getResourceId();
                    break;
                }
            }
        }

        // If no user found above, use the currently logged-in user
        if (assignedUserId == null) {
            if (loggedInUser != null) {
                assignedUserId = loggedInUser.getId();
            }
        }

        // Assign the user to the new task
        if (assignedUserId != null) {
            newTask.setResourceId(assignedUserId);
        }
    }

    /**
     * Rebuild the flat taskOrder list from the hierarchical tree structure in depth-first order.
     * This ensures taskOrder matches the visual tree order.
     */
    private List<Task> buildFlatOrderFromTree() {
        List<Task> flatList = new ArrayList<>();
        List<Task> rootTasks = taskOrder.stream()
                .filter(t -> t.getParentTask() == null)
                .sorted(Comparator.comparingInt(Task::getOrderId))
                .collect(Collectors.toList());

        for (Task root : rootTasks) {
            addTaskAndChildren(flatList, root);
        }
        return flatList;
    }

    /**
     * Recursively collects all descendant tasks (children, grandchildren, …) into {@code result}.
     *
     * @param task   the root task whose descendants to collect
     * @param result the list to accumulate descendants into
     */
    private void collectDescendants(Task task, List<Task> result) {
        for (Task child : task.getChildTasks()) {
            result.add(child);
            collectDescendants(child, result);
        }
    }

    /**
     * Shows a confirmation dialog before permanently deleting a task.
     * The message is rendered as Markdown (Vaadin 25+) and lists every
     * child task by key, plus the number of relations that will be removed.
     * Deletion is only triggered outside of edit mode.
     *
     * @param task the task to delete
     */
    private void confirmDeleteTask(Task task) {
        List<Task> descendants = new ArrayList<>();
        collectDescendants(task, descendants);

        long outboundRelCount = task.getPredecessors().stream().filter(Relation::isVisible).count();
        long inboundRelCount = taskOrder.stream()
                .filter(t -> !t.equals(task))
                .flatMap(t -> t.getPredecessors().stream())
                .filter(r -> r.isVisible() && r.getPredecessorId().equals(task.getId()))
                .count();
        long totalRelations = outboundRelCount + inboundRelCount;

        StringBuilder md = new StringBuilder();
        md.append("Are you sure you want to permanently delete **").append(task.getName()).append("**?\n\n");

        if (!descendants.isEmpty()) {
            md.append("The following child task(s) will also be permanently deleted:\n\n");
            for (Task child : descendants) {
                md.append("- **").append(child.getKey()).append("** ").append(child.getName()).append("\n");
            }
            md.append("\n");
        }

        if (totalRelations > 0) {
            md.append(totalRelations).append(" relation(s) from/to **").append(task.getName())
                    .append("** will be removed.\n\n");
        }

        md.append("You can bring it back with Undo.");

        com.vaadin.flow.component.markdown.Markdown content =
                new com.vaadin.flow.component.markdown.Markdown(md.toString());

        de.bushnaq.abdalla.kassandra.ui.dialog.ConfirmDialog dialog =
                new de.bushnaq.abdalla.kassandra.ui.dialog.ConfirmDialog("Confirm delete", content, "Delete", () -> {
                    if (onDeleteTask != null) {
                        onDeleteTask.accept(task);
                    }
                });
        dialog.open();
    }

    private void createGridColumns() {
        // The key, the name and the arrow of a story
        nameColumn = addComponentHierarchyColumn(this::createNameCell).setHeader("Task").setFlexGrow(1).setWidth("260px");
        nameColumn.setId("task-grid-name-column");

        afterColumn   = addComponentColumn(this::createAfterCell).setHeader("After").setWidth("130px").setFlexGrow(0);
        startColumn   = addComponentColumn(this::createStartCell).setHeader("Start").setWidth("120px").setFlexGrow(0);
        minimumColumn = addComponentColumn(task -> createEstimateCell(task, false)).setHeader("Minimum").setWidth("125px").setFlexGrow(0);
        maximumColumn = addComponentColumn(task -> createEstimateCell(task, true)).setHeader("Maximum").setWidth("125px").setFlexGrow(0);
        personColumn  = addComponentColumn(this::createPersonCell).setHeader("Person").setWidth("190px").setFlexGrow(0);
        actionColumn  = addComponentColumn(this::createActionCell).setHeader("").setWidth("56px").setFlexGrow(0);
    }

    private Component createNameCell(Task task) {
        Span key = new Span(task.getKey());
        key.setId(TASK_GRID_KEY_PREFIX + task.getName());
        key.addClassName("plan-key");
        Div cell = new Div();
        cell.addClassName("plan-name");
        if (task.isMilestone()) {
            Icon icon = VaadinIcon.FLAG_O.create();
            icon.setTooltipText("Milestone");
            cell.add(icon);
        }
        cell.add(key);
        if (isEditMode) {
            TextField nameField = new TextField();
            nameField.addThemeVariants(TextFieldVariant.LUMO_SMALL);
            nameField.setId(TASK_GRID_NAME_PREFIX + task.getName());
            nameField.setAriaLabel("Name of " + task.getKey());
            nameField.setValue(task.getName() != null ? task.getName() : "");
            nameField.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    task.setName(e.getValue());
                    markTaskAsModified(task);
                }
            });
            cell.add(nameField);
            return cell;
        }
        Div name = new Div(task.getName() != null ? task.getName() : "");
        name.setId(TASK_GRID_NAME_PREFIX + task.getName());
        name.setTitle(task.getName());
        name.addClassName(isGroup(task) ? "plan-story" : "plan-task");
        cell.add(name);
        if (!task.getChildTasks().isEmpty()) {
            // Only the arrow opens and closes a story. A click on the name selects it, for example to copy it
            cell.getElement().addEventListener("click", event -> select(task)).stopPropagation();
        }
        if (backlog && PlanCheck.isWork(task)) {
            Span estimate = new Span(describeEstimate(task));
            estimate.addClassName("plan-backlog-estimate");
            cell.add(estimate);
        }
        return cell;
    }

    /**
     * Describes the estimate of a task in the narrow table of the backlog.
     */
    private static String describeEstimate(Task task) {
        String minimum = formatEstimate(task.getMinEstimate());
        String maximum = formatEstimate(task.getMaxEstimate());
        if (minimum.isEmpty()) {
            return "no estimate";
        }
        return maximum.isEmpty() ? minimum : minimum + " to " + maximum;
    }

    private static String formatEstimate(Duration estimate) {
        return estimate == null || estimate.isZero() ? "" : DateUtil.createWorkDayDurationString(estimate);
    }

    /**
     * A story, or a task that looks like one because it has no estimate and belongs to no story.
     */
    private static boolean isGroup(Task task) {
        return task.isStory() && !PlanCheck.isWork(task);
    }

    /**
     * The tasks that come before this one. A click opens the choice, also outside the edit mode.
     */
    private Component createAfterCell(Task task) {
        String text   = getDependencyText(task);
        Button button = new Button(text);
        button.setId(TASK_GRID_DEPENDENCY_PREFIX + task.getName());
        button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        button.addClassName("plan-after");
        button.setAriaLabel(text.isEmpty() ? "Choose what comes before " + task.getName()
                : task.getName() + " comes after " + text + ". Change this");
        button.setTooltipText(text.isEmpty() ? "Choose what comes before this" : "After " + text);
        if (text.isEmpty()) {
            button.setIcon(VaadinIcon.PLUS.create());
            button.addClassName("plan-after-empty");
        }
        button.addClickListener(e -> openDependencyEditor(task));
        button.setEnabled(!isReadOnly());
        return button;
    }

    /**
     * Only a milestone has a start that the user can set. The others start when the plan says so.
     */
    private Component createStartCell(Task task) {
        boolean fixed = task.getTaskMode() == TaskMode.MANUALLY_SCHEDULED;
        if (isEditMode && task.isMilestone()) {
            // Checkbox controls whether date/time is editable (i.e. MANUALLY_SCHEDULED mode)
            Checkbox manualCheckbox = new Checkbox();
            manualCheckbox.setValue(fixed);
            manualCheckbox.setId(TASK_GRID_MANUALLY_SCHEDULED_PREFIX + task.getName());
            manualCheckbox.setAriaLabel("Fixed start");
            manualCheckbox.setTooltipText("Fixed start. Without the check mark, the plan calculates it");

            DateTimePicker startField = new DateTimePicker();
            startField.addThemeVariants(DateTimePickerVariant.LUMO_SMALL);
            startField.setValue(task.getStart() != null ? task.getStart() : LocalDateTime.now(clock));
            startField.setEnabled(fixed);
            startField.setId(TASK_GRID_START_PREFIX + task.getName());

            manualCheckbox.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    task.setTaskMode(e.getValue() ? TaskMode.MANUALLY_SCHEDULED : TaskMode.AUTO_SCHEDULED);
                    startField.setEnabled(e.getValue());
                    markTaskAsModified(task);
                }
            });
            startField.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    task.setStart(e.getValue());
                    markTaskAsModified(task);
                }
            });
            Div cell = new Div(manualCheckbox, startField);
            cell.addClassName("plan-start-editor");
            return cell;
        }
        Span start = new Span();
        start.setId(TASK_GRID_START_PREFIX + task.getName());
        if (task.getStart() != null && !backlog) {
            start.setText(DAY.format(task.getStart()) + (task.isMilestone() && fixed ? ", fixed" : ""));
            start.setTitle(DAY_AND_TIME.format(task.getStart()));
        }
        return start;
    }

    private Component createEstimateCell(Task task, boolean maximum) {
        String   id       = (maximum ? TASK_GRID_MAX_EST_PREFIX : TASK_GRID_MIN_EST_PREFIX) + task.getName();
        Duration estimate = maximum ? task.getMaxEstimate() : task.getMinEstimate();
        if (isEditMode && PlanCheck.isWork(task)) {
            TextField field = new TextField();
            field.addThemeVariants(TextFieldVariant.LUMO_SMALL);
            field.setId(id);
            field.setAriaLabel((maximum ? "Maximum of " : "Minimum of ") + task.getName());
            field.setValue(formatEstimate(estimate));
            field.setWidthFull();
            field.setPlaceholder("1d 2h 30m");
            field.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    try {
                        Duration duration = DateUtil.parseWorkDayDurationString(e.getValue().strip());
                        if (maximum) {
                            task.setMaxEstimate(duration);
                        } else {
                            boolean first = task.isStory();
                            task.setMinEstimate(duration);
                            if (first) {
                                task.setRemainingEstimate(duration);
                            }
                        }
                        markTaskAsModified(task);
                        field.setInvalid(false);
                    } catch (IllegalArgumentException ex) {
                        field.setInvalid(true);
                        field.setErrorMessage("Write a time such as 1d 2h 30m");
                    }
                }
            });
            focusIfWanted(id, field);
            return field;
        }
        Div cell = new Div();
        cell.setId(id);
        if (isGroup(task)) {
            Duration sum = Duration.ZERO;
            for (Task child : task.getChildTasks()) {
                Duration part = maximum ? child.getMaxEstimate() : child.getMinEstimate();
                sum = part == null || child.isMilestone() ? sum : sum.plus(part);
            }
            cell.setText(formatEstimate(sum));
            cell.addClassName("plan-story");
        } else if (!isEditMode && !isReadOnly() && (maximum ? PlanCheck.hasNoMaximum(task) : PlanCheck.hasNoMinimum(task))) {
            cell.add(createMissingButton(maximum ? "Add maximum" : "Add estimate", task, id));
        } else if (!task.isMilestone()) {
            cell.setText(formatEstimate(estimate));
        }
        return cell;
    }

    /**
     * Shows what is missing. A click opens the edit mode in the right field.
     */
    private Button createMissingButton(String text, Task task, String fieldId) {
        Button button = new Button(text, e -> {
            focusFieldId = fieldId;
            onEdit.run();
        });
        button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        button.addClassName("plan-missing");
        button.setAriaLabel(text + " for " + task.getName());
        return button;
    }

    private void focusIfWanted(String id, Focusable<?> field) {
        if (id.equals(focusFieldId)) {
            focusFieldId = null;
            field.focus();
        }
    }

    private Component createPersonCell(Task task) {
        String id     = TASK_GRID_ASSIGNED_PREFIX + task.getName();
        User   person = findPerson(task);
        if (isEditMode && PlanCheck.isWork(task)) {
            ComboBox<User> personField = new ComboBox<>();
            personField.addThemeVariants(ComboBoxVariant.LUMO_SMALL);
            personField.setId(id);
            personField.setAriaLabel("Person for " + task.getName());
            personField.setClearButtonVisible(true);
            personField.setWidthFull();
            personField.setItemLabelGenerator(User::getName);
            personField.setItems(allUsers); // also people who have no task in this sprint yet
            if (person != null && allUsers.contains(person)) {
                personField.setValue(person);
            }
            personField.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    task.setResourceId(e.getValue() != null ? e.getValue().getId() : null);
                    markTaskAsModified(task);
                }
            });
            focusIfWanted(id, personField);
            return personField;
        }
        Div cell = new Div();
        cell.setId(id);
        cell.addClassName("plan-person");
        if (PlanCheck.isWork(task)) {
            if (person != null) {
                Image avatar = new Image(person.getAvatarUrl(UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK)), "");
                Span  name   = new Span(person.getName());
                name.setTitle(person.getName());
                cell.add(avatar, name);
            } else if (!isEditMode && !isReadOnly() && PlanCheck.hasNoPerson(task)) {
                cell.add(createMissingButton("Choose person", task, id));
            }
        }
        return cell;
    }

    private User findPerson(Task task) {
        if (task.getResourceId() == null) {
            return null;
        }
        User person = sprint == null ? null : sprint.getUserMap().get(task.getResourceId());
        return person != null ? person
                : allUsers.stream().filter(user -> user.getId().equals(task.getResourceId())).findFirst().orElse(null);
    }

    /**
     * The menu of a row. In the backlog, a second button takes the task into the plan.
     */
    private Component createActionCell(Task task) {
        Div cell = new Div();
        cell.addClassName("plan-actions");
        if (isEditMode || isReadOnly()) {
            return cell;
        }
        if (backlog && onMoveTask != null) {
            Button add = new Button(VaadinIcon.PLUS.create(), e -> onMoveTask.accept(task));
            add.setId(TASK_GRID_ADD_PREFIX + task.getName());
            add.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
            add.setAriaLabel("Take " + task.getName() + " into the plan");
            add.setTooltipText("Take into the plan");
            cell.add(add);
        }
        Button menu = new Button(VaadinIcon.ELLIPSIS_DOTS_H.create());
        menu.setId(TASK_GRID_MENU_PREFIX + task.getName());
        menu.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        menu.setAriaLabel("More for " + task.getName());
        menu.addClickListener(e -> openRowMenu(menu, task));
        cell.add(menu);
        return cell;
    }

    /** The tasks of a closed sprint stay as they are. */
    private boolean isReadOnly() {
        return sprint != null && sprint.isClosed();
    }

    private void openRowMenu(Button button, Task task) {
        ButtonMenu menu = new ButtonMenu(button, "More for " + task.getName());
        if (!backlog) {
            menu.addItem("Choose what comes before", null, () -> openDependencyEditor(task));
            if (onMoveTask != null && !task.isMilestone()) {
                menu.addItem("Move to the backlog", TASK_GRID_MOVE_PREFIX + task.getName(), () -> onMoveTask.accept(task));
            }
        }
        menu.addItem("Delete", TASK_GRID_DELETE_BUTTON_PREFIX + task.getName(), () -> confirmDeleteTask(task));
        menu.openOnce();
    }

    /**
     * Shows the tasks without a sprint. The table is narrow, so it only has the name and the estimate.
     */
    public void showAsBacklog() {
        backlog = true;
        addClassName("plan-backlog-table");
        List.of(afterColumn, startColumn, minimumColumn, maximumColumn, personColumn).forEach(column -> column.setVisible(false));
        nameColumn.setWidth("150px");
        actionColumn.setWidth("84px");
        getHeaderRows().forEach(row -> row.getCells().forEach(cell -> cell.setText("")));
    }

    /**
     * Shows fields instead of texts, or texts again. A date needs more space in a field.
     *
     * @param editMode true to show fields
     */
    public void setEditMode(boolean editMode) {
        isEditMode = editMode;
        startColumn.setWidth(editMode ? "270px" : "120px");
        if (!editMode) {
            focusFieldId = null;
        }
        getDataProvider().refreshAll();
    }

    /**
     * Create a new Task with default estimates
     */
    public void createTask(User loggedInUser) {
        long nextOrderId = sprint.getNextOrderId();

        Task task = new Task();
        task.setName("New Task-" + nextOrderId);
        Duration work = Duration.ofHours(7).plus(Duration.ofMinutes(30));
        task.setMinEstimate(work);
        task.setRemainingEstimate(work);
        taskOrder.add(task);
        assignUserToNewTask(task, loggedInUser);
        addTask(task);
    }

    /**
     * Find the previous story (parent candidate) in the task list before the given task
     */
    private Task findPreviousStory(Task task) {
        int taskIndex = taskOrder.indexOf(task);
        if (taskIndex <= 0) {
            return null;
        }

        // Get the current parent of the task
        Task currentParent = task.getParentTask();

        // Search backwards for a story that could be a parent
        // The story must be at the same hierarchy level (same parent as the task)
        for (int i = taskIndex - 1; i >= 0; i--) {
            Task candidate = taskOrder.get(i);

            // Only stories can be parents, and prevent circular references
            if (candidate.isStory() && !candidate.isAncestorOf(task)) {
                // Check if the candidate is at the same hierarchy level
                // (has the same parent as the task)
                if (candidate.getParentTask() == currentParent) {
                    return candidate;
                }
            }
        }
        return null;
    }

    /**
     * Force expand or collapse all stories.
     * This overrides the normal expansion state management.
     *
     * @param expand true to expand all stories, false to collapse all
     */
    public void forceExpandCollapseAll(boolean expand) {
        List<Task> stories = taskOrder.stream()
                .filter(Task::isStory)
                .collect(Collectors.toList());

        if (expand) {
            // Expand all stories
            expandRecursively(stories, Integer.MAX_VALUE);
            // Update tracking set
            stories.stream()
                    .map(Task::getId)
                    .forEach(expandedTaskIds::add);
        } else {
            // Collapse all stories
            collapseRecursively(stories, Integer.MAX_VALUE);
            // Update tracking set
            stories.stream()
                    .map(Task::getId)
                    .forEach(expandedTaskIds::remove);
        }
    }

    /**
     * Get the dependency text for display (comma-separated keys of visible predecessors)
     */
    private String getDependencyText(Task task) {
        List<Relation> relations = task.getPredecessors();
        if (relations == null || relations.isEmpty()) {
            return "";
        }

        return relations.stream()
                .filter(Relation::isVisible) // Only show visible dependencies
                .map(relation -> {
                    Task predecessor = sprint.getTaskById(relation.getPredecessorId());
                    return predecessor != null ? predecessor.getKey() : "";
                })
                .filter(key -> !key.isEmpty())
                .collect(Collectors.joining(", "));
    }

    /**
     * Handle dependency creation/removal when dropping a task ON_TOP of another task.
     * If dependency exists, it will be removed. Otherwise, it will be created.
     *
     * @param sourceTask The task being dragged (will become dependent on target)
     * @param targetTask The task being dropped onto (will become predecessor of source)
     */
    private void handleDependencyDrop(Task sourceTask, Task targetTask) {
        log.info("Handling dependency drop: {} onto {}", sourceTask.getKey(), targetTask.getKey());

        // Check if dependency already exists (target is already a predecessor of source)
        boolean dependencyExists = sourceTask.getPredecessors().stream()
                .filter(Relation::isVisible)
                .anyMatch(relation -> relation.getPredecessorId().equals(targetTask.getId()));

        if (dependencyExists) {
            // Remove the dependency
            sourceTask.getPredecessors().removeIf(relation ->
                    relation.isVisible() && relation.getPredecessorId().equals(targetTask.getId()));
            log.info("Removed dependency: {} no longer depends on {}", sourceTask.getKey(), targetTask.getKey());
        } else {
            // Add the dependency (target becomes predecessor of source)
            sourceTask.addPredecessor(targetTask, true); // true = visible
            log.info("Created dependency: {} now depends on {}", sourceTask.getKey(), targetTask.getKey());
        }

        // Mark the source task as modified
        markTaskAsModified(sourceTask);

        // Refresh grid to show updated dependencies
//        getDataProvider().refreshAll();
    }

    /**
     * Indent task - make it a child of the previous story (Tab key)
     */
    private void indentTask(Task task) {
        Task previousStory = findPreviousStory(task);
        if (previousStory == null) {
            log.debug("Cannot indent task {} - no valid parent found", task.getKey());
            return;
        }

        log.info("Indenting task {} to become child of {}", task.getKey(), previousStory.getKey());

        // Remove from current parent if any
        if (task.getParentTask() != null) {
            task.getParentTask().removeChildTask(task);
        }

        // Add to new parent
        previousStory.addChildTask(task);
        markTaskAsModified(task);
        markTaskAsModified(previousStory);

        // Refresh tree to show updated hierarchy
        refreshTreeData();
    }

    /**
     * Check if a task is eligible as a drop target for cross-grid move operations.
     * Used when dragging a task from another grid.
     *
     * @param dropTarget  The potential drop target task in this grid (can be null for empty grid)
     * @param draggedTask The task being dragged from another grid
     * @return true if the drop target is valid for cross-grid transfer
     */
    private boolean isEligibleCrossGridMoveTarget(Task dropTarget, Task draggedTask) {
        if (draggedTask == null) {
            return false;
        }
        // Allow drop on empty grid (dropTarget is null)
        if (dropTarget == null) {
            return true;
        }
        // Tasks can be dropped before/after any task or story
        if (draggedTask.isTask()) {
            return true;
        }
        // Stories can be dropped before/after other stories
        if (draggedTask.isStory()) {
            return dropTarget.isStory();
        }
        // Milestones can be dropped before/after stories or milestones
        if (draggedTask.isMilestone()) {
            return dropTarget.isStory() || dropTarget.isMilestone();
        }
        return false;
    }

    private boolean isEligibleMoveTarget(Task dropTargetTask, Task draggedTask) {
        if (draggedTask.isTask()) {
            return dropTargetTask.isTask();//task on task
        } else if (draggedTask.isMilestone()) {
            return dropTargetTask.isStory();//milestone on story
        } else if (draggedTask.isStory()) {
            return dropTargetTask.isStory();//story on story
        }
        log.info(dropTargetTask);
        return false;
    }

    private boolean isEligibleParent(Task newParent, Task task) {
        return newParent.isStory()
                && !task.equals(newParent)
                && !task.getParentTask().equals(newParent)
                && !newParent.isDescendantOf(task);
    }

    /**
     * Check if a task is eligible as a predecessor for another task.
     * Uses the same eligibility logic as DependencyDialog.
     *
     * @param predecessor The potential predecessor task
     * @param dependent   The task that would depend on the predecessor
     * @return true if the predecessor is eligible, false otherwise
     */
    private boolean isEligiblePredecessor(Task predecessor, Task dependent) {
        // A task is eligible as a predecessor if:
        // 1. Not the same task (cannot depend on itself)
        // 2. Not a descendant of the dependent (would create cycle)
        // 3. Not an ancestor of the dependent (would create cycle)

        boolean isEligible = !predecessor.getId().equals(dependent.getId()) // Not the same task
                && !predecessor.isDescendantOf(dependent) // Not a descendant (would create cycle)
                && !predecessor.isAncestorOf(dependent); // Not an ancestor (would create cycle)

        if (!isEligible) {
            if (predecessor.getId().equals(dependent.getId())) {
                log.debug("Cannot create dependency: task {} cannot depend on itself", dependent.getKey());
            } else if (predecessor.isDescendantOf(dependent)) {
                log.debug("Cannot create dependency: {} is a descendant of {}", predecessor.getKey(), dependent.getKey());
            } else if (predecessor.isAncestorOf(dependent)) {
                log.debug("Cannot create dependency: {} is an ancestor of {}", predecessor.getKey(), dependent.getKey());
            }
        }

        return isEligible;
    }

    /**
     * Mark a task as modified
     */
    private void markTaskAsModified(Task task) {
        modifiedTasks.add(task);
//        log.debug("Task {} marked as modified. Total modified: {}", task.getKey(), modifiedTasks.size());
    }

    /**
     * Moves a task next to another one. A story takes its tasks with it.
     *
     * @param task   the task to move
     * @param target the task that keeps its place
     * @param after  true to place it after the target and its tasks
     * @return the moved tasks
     */
    private List<Task> moveTask(Task task, Task target, boolean after) {
        List<Task> moved = new ArrayList<>(List.of(task));
        taskOrder.stream().filter(other -> other.getParentTask() == task).forEach(moved::add);
        taskOrder.removeAll(moved);
        int index = taskOrder.indexOf(target);
        if (after) {
            for (int i = index + 1; i < taskOrder.size() && taskOrder.get(i).getParentTask() == target; i++) {
                index = i;
            }
            index++;
        }
        taskOrder.addAll(index, moved);
        return moved;
    }

    /**
     * Called by the CrossGridDragDropCoordinator when a drag ends in another grid.
     * Clears the external drag state and resets drop mode if not in own drag.
     */
    public void onExternalDragEnd() {
        this.externalDragSource  = null;
        this.externalDraggedTask = null;
        this.externalDragMode    = null;

        // Only clear drop mode if we didn't start our own drag
        if (draggedTask == null) {
            setDropMode(null);
        }
        log.debug("External drag ended");
    }

    /**
     * Called by the CrossGridDragDropCoordinator when a drag starts in another grid.
     * Enables this grid to accept drops from the external source.
     *
     * @param task       The task being dragged from another grid
     * @param sourceGrid The grid where the drag originated
     * @param mode       The drag mode ("reorder" or "dependency")
     */
    public void onExternalDragStart(Task task, TaskGrid sourceGrid, String mode) {
        if (isEditMode || isReadOnly()) {
            return; // Don't accept external drags in edit mode
        }
        this.externalDragSource  = sourceGrid;
        this.externalDraggedTask = task;
        this.externalDragMode    = mode;

        // Enable drop mode for reorder operations (not dependency)
        if (!DRAG_MODE_DEPENDENCY.equals(mode)) {
            // Use BETWEEN for precise positioning, but ON_GRID if the grid is empty
            if (taskOrder.isEmpty()) {
                setDropMode(GridDropMode.ON_GRID);
            } else {
                setDropMode(GridDropMode.BETWEEN);
            }
            log.debug("External drag started from another grid: task={}, mode={}, dropMode={}",
                    task != null ? task.getKey() : "null", mode, taskOrder.isEmpty() ? "ON_GRID" : "BETWEEN");
        }
    }

    private void markMovedTasks(List<Task> moved) {
        moved.forEach(this::markTaskAsModified);
        modifiedTasks.addAll(TaskOrder.update(sprint.getTasks(), taskOrder, moved));
    }

    /**
     * Opens a dialog to choose what comes before a task. Outside the edit mode, the choice is saved at once.
     */
    private void openDependencyEditor(Task task) {
        // All tasks, because the choice must not lose those that a filter hides
        List<Task> all = sprint.getTasks().stream().sorted(Comparator.comparing(Task::getOrderId)).toList();
        DependencyDialog dialog = new DependencyDialog(task, sprint, all, (t, selectedTaskIds) -> {
            markTaskAsModified(t);
            if (isEditMode) {
                refreshTreeData();
            } else {
                onSaveAllChangesAndRefresh.run();
            }
        });
        dialog.open();
    }

    /**
     * Outdent task - remove it as a child from its parent (Shift+Tab key)
     */
    private void outdentTask(Task task) {
        if (task.getParentTask() == null) {
            log.debug("Cannot outdent task {} - it has no parent", task.getKey());
            return;
        }

        log.info("Outdenting task {} from parent {}", task.getKey(), task.getParentTask().getKey());

        Task oldParent = task.getParentTask();
        oldParent.removeChildTask(task);
        if (oldParent.getParentTask() != null)
            oldParent.getParentTask().addChildTask(task);
        markTaskAsModified(task);
        markTaskAsModified(oldParent);

        // Refresh tree to show updated hierarchy
        refreshTreeData();
    }

    /**
     * Refresh the tree data structure after hierarchy changes.
     * Preserves expansion state for all expanded tasks.
     */
    private void refreshTreeData() {
        // Build hierarchical tree structure using only tasks in taskOrder (respecting filters)
        TreeData<Task> treeData = new TreeData<>();

        // Create a set of task IDs that are in the filtered taskOrder for fast lookup
        Set<UUID> filteredTaskIds = taskOrder.stream()
                .map(Task::getId)
                .collect(Collectors.toSet());

        // Get root tasks (stories/milestones) from the filtered list
        List<Task> rootTasks = taskOrder.stream()
                .filter(t -> t.getParentTask() == null)
                .sorted(Comparator.comparingInt(Task::getOrderId))
                .collect(Collectors.toList());

        // Add root tasks and their filtered children
        // We use a custom child provider that only returns children present in taskOrder
        treeData.addItems(rootTasks, task -> {
            if (task.getChildTasks() == null) {
                return Collections.emptyList();
            }
            // Only return child tasks that are in the filtered taskOrder
            return task.getChildTasks().stream()
                    .filter(child -> filteredTaskIds.contains(child.getId()))
                    .sorted(Comparator.comparingInt(Task::getOrderId))
                    .collect(Collectors.toList());
        });

        // Set the tree data
        setTreeData(treeData);

        // Restore expansion state - expand all by default or restore previous state
        if (isFirstLoad && expandInitially) {
            // First time for this sprint - expand all if configured
            expandRecursively(rootTasks, Integer.MAX_VALUE);
            // Record the expanded state (all stories)
            taskOrder.stream()
                    .filter(Task::isStory)
                    .map(Task::getId)
                    .forEach(expandedTaskIds::add);
            isFirstLoad = false;
        } else {
            // Not first load - restore previous expansion state
            if (!expandedTaskIds.isEmpty()) {
                // Restore expansion state for existing stories
                taskOrder.stream()
                        .filter(task -> expandedTaskIds.contains(task.getId()))
                        .forEach(this::expand);
            }

            // If expandInitially is true, expand NEW stories that aren't tracked yet
            if (expandInitially) {
                List<Task> newStories = taskOrder.stream()
                        .filter(Task::isStory)
                        .filter(task -> !expandedTaskIds.contains(task.getId()))
                        .collect(Collectors.toList());

                if (!newStories.isEmpty()) {
                    // Expand the new stories
                    expandRecursively(newStories, Integer.MAX_VALUE);
                    // Add them to the tracking set
                    newStories.stream()
                            .map(Task::getId)
                            .forEach(expandedTaskIds::add);
                }
            }
        }
    }

    /**
     * Transfer expansion state for a task being moved to another grid.
     * Call this when moving a Story between grids to preserve its expansion state.
     *
     * @param taskId The ID of the task being moved
     * @return true if the task was expanded in this grid (should be expanded in target)
     */
    public boolean removeAndReturnExpansionState(UUID taskId) {
        return expandedTaskIds.remove(taskId);
    }

    /**
     * Called from client-side JavaScript to set the Alt key state during drop operations
     */
    @ClientCallable
    public void setCtrlKeyPressed(boolean ctrlKeyPressed) {
        this.isCtrlKeyPressed = ctrlKeyPressed;
        log.debug("Ctrl/SprintOverviewMetaDto key state set to: {}", ctrlKeyPressed);
    }

    private void setupDragAndDrop() {
        // Enable row reordering with drag and drop in edit mode
        setRowsDraggable(true); // Will be enabled in edit mode

        // Setup JavaScript to capture Ctrl/SprintOverviewMetaDto key state during drag operations
        getElement().executeJs(
                """
                        const grid = this;
                        
                        // Use Ctrl (Windows/Linux) and SprintOverviewMetaDto (macOS) to toggle dependency drag mode.
                        if (!grid.__modifierKeyHandlersInstalled) {
                            grid.__modifierKeyHandlersInstalled = true;
                            grid.__ctrlKeyPressed = false; // local state to avoid repeat spam
                            const send = (pressed) => {
                                if (grid.$server && grid.$server.setCtrlKeyPressed) {
                                    grid.$server.setCtrlKeyPressed(pressed);
                                }
                            };
                            const syncState = (pressed) => {
                                if (grid.__ctrlKeyPressed === pressed) {
                                    return;
                                }
                                console.log('Syncing Ctrl key state to:', pressed);
                                grid.__ctrlKeyPressed = pressed;
                                send(pressed);
                            };
                            window.addEventListener('keydown', (e) => {
                                if ((e.key === 'Control' || e.key === 'SprintOverviewMetaDto')) {
                                    if (e.repeat) return;
                                    console.log('Keydown: Control pressed');
                                    syncState(true);
                                }
                            }, true);
                            window.addEventListener('keyup', (e) => {
                                if ((e.key === 'Control' || e.key === 'SprintOverviewMetaDto')) {
                                    console.log('Keyup: Control released');
                                    syncState(false);
                                }
                            }, true);
                            // Sync state at dragend to sync back to reality
                            // Use capture phase to catch the event before Vaadin consumes it
                            grid.addEventListener('dragend', (e) => {
                                console.log('Dragend: ctrlKey=', e.ctrlKey, 'metaKey=', e.metaKey);
                                syncState(e.ctrlKey || e.metaKey);
                            }, true);
                        }
                        """
        );

        /*
         * A drag filter function can be used to specify the rows that are available for dragging. The function receives an item and returns true if the row can be dragged, false otherwise.
         */
        setDragFilter(dragSourceTask ->
                {
//                    log.trace("DragFilter {}", isEditMode);
                    if (isEditMode || isReadOnly()) return false;

                    if (isCtrlKeyPressed) {
                        // dependency drag mode
                        //allow dragging stories and tasks
//                        log.trace("isCtrlKeyPressed {}", isCtrlKeyPressed);
                        return dragSourceTask != null && (dragSourceTask.isTask() || dragSourceTask.isStory()) && !isEditMode;
                    } else {
                        // reorder drag mode
                        return true;
                    }
                }
        );

        addDragStartListener(event -> {
//            log.trace("DragStartListener {} {}", event.getDraggedItems().isEmpty(), isCtrlKeyPressed);
            if (isEditMode || event.getDraggedItems().isEmpty()) return;

            draggedTask = event.getDraggedItems().getFirst();
            if (isCtrlKeyPressed) {
                log.info("starting dependency drag mode");
                dragMode = DRAG_MODE_DEPENDENCY;
                setDropMode(GridDropMode.ON_TOP); // dependency mode
            } else {
                log.info("starting reorder drag mode");
                dragMode = DRAG_MODE_REORDER;
                setDropMode(GridDropMode.BETWEEN); // reorder mode
            }

            // Notify coordinator about drag start for cross-grid support
            if (dragDropCoordinator != null) {
                dragDropCoordinator.notifyDragStart(this, draggedTask, dragMode);
            }
        });

        setDropFilter(dropTargetTask -> {
            // Check for external (cross-grid) drag first
            if (externalDraggedTask != null && externalDragSource != null) {
                // Cross-grid drops: only allow reorder mode, not dependency
                if (DRAG_MODE_DEPENDENCY.equals(externalDragMode)) {
                    log.trace("Cross-grid dependency drop not allowed");
                    return false;
                }
                boolean eligible = isEligibleCrossGridMoveTarget(dropTargetTask, externalDraggedTask);
                log.trace("Cross-grid DropFilter: dropTarget={}, draggedTask={}, eligible={}",
                        dropTargetTask != null ? dropTargetTask.getKey() : "null",
                        externalDraggedTask.getKey(), eligible);
                return eligible;
            }

            // Same-grid drag logic
            if (isEditMode || draggedTask == null || dragMode == null) return false;
//            log.trace("DropFilter {} {} {}", draggedTask.getKey(), dropTargetTask.getKey(), dragMode);
            switch (dragMode) {
                case DRAG_MODE_DEPENDENCY:
                    log.trace("dependency DropFilter {}", isEligiblePredecessor(dropTargetTask, draggedTask));
                    return isEligiblePredecessor(dropTargetTask, draggedTask);
                case DRAG_MODE_REORDER: {
                    log.trace("reorder DropFilter {}", isEligibleMoveTarget(dropTargetTask, draggedTask));
                    return isEligibleMoveTarget(dropTargetTask, draggedTask);
//                    return false;
                }
            }
//            log.info("DropFilter {} {} {} {} {}", isEditMode, draggedTask == null, dropTargetTask == null, isEligibleParent(dropTargetTask, draggedTask), isEligiblePredecessor(dropTargetTask, draggedTask));
//            if (isEditMode || draggedTask == null || dropTargetTask == null) {
//                return true; // Allow drop if not in edit mode or no dragged task
//            }
            return false;

        });

        // Add drop listener for reordering and dependency management
        addDropListener(event -> {
            Task             dropTargetTask = event.getDropTargetItem().orElse(null);
            GridDropLocation dropLocation   = event.getDropLocation();

            // Check for cross-grid drop first
            if (dragDropCoordinator != null && dragDropCoordinator.isCrossGridDrag(this)) {
                log.info("Cross-grid drop detected: dropTarget={}, location={}",
                        dropTargetTask != null ? dropTargetTask.getKey() : "null (empty grid)", dropLocation);
                // Allow drop even if dropTargetTask is null (empty grid case)
                dragDropCoordinator.handleCrossGridDrop(this, dropTargetTask, dropLocation);
                // Clear external drag state
                externalDragSource  = null;
                externalDraggedTask = null;
                externalDragMode    = null;
                return;
            }

            // Same-grid drop logic
            if (isEditMode || draggedTask == null || dragMode == null) return;
            log.trace("DropListener {} {}", draggedTask.getKey(), dragMode);

            if (dropTargetTask == null)
                log.warn("Drop target task is null for dragged task {}", draggedTask.getKey());

            if (dropTargetTask != null && !draggedTask.equals(dropTargetTask)) {

                switch (dragMode) {
                    case DRAG_MODE_DEPENDENCY: {
                        log.info("dropped {} on {}", draggedTask.getKey(), dropTargetTask.getKey());
                        // Check if Ctrl/SprintOverviewMetaDto key is pressed to modify behavior
                        handleDependencyDrop(draggedTask, dropTargetTask);
                        onSaveAllChangesAndRefresh.run();
                    }
                    break;
                    case DRAG_MODE_REORDER: {
                        if (draggedTask.isTask() || draggedTask.isMilestone()) {
                            log.info("dropped {} before {}", draggedTask.getKey(), dropTargetTask.getKey());

                            // Remove from old parent before moving
                            if (draggedTask.getParentTask() != null) {
                                Task oldParent = draggedTask.getParentTask();
                                oldParent.removeChildTask(draggedTask);
                                markTaskAsModified(oldParent);//TODO not needed?
                            }
                            //move the task
                            List<Task> moved = moveTask(draggedTask, dropTargetTask, dropLocation == GridDropLocation.BELOW);
                            // Try to re-parent the task based on its new position
                            if (draggedTask.isTask())
                                indentTask(draggedTask);
                            markMovedTasks(moved);
                            onSaveAllChangesAndRefresh.run();
                        } else if (draggedTask.isStory()) {

                            // dragging a story below another story will move it after the last child of that story
                            markMovedTasks(moveTask(draggedTask, dropTargetTask, dropLocation == GridDropLocation.BELOW));
                            onSaveAllChangesAndRefresh.run();
                        }
                    }
                    break;
                }
            }

            draggedTask      = null; // Clear the dragged task reference
            isCtrlKeyPressed = false; // Reset modifier key state
            dragMode         = null;
        });

        addDragEndListener(event -> {
            // Notify coordinator about drag end for cross-grid support
            if (dragDropCoordinator != null) {
                dragDropCoordinator.notifyDragEnd(this);
            }

            draggedTask      = null; // Clear reference when drag ends without drop
            isCtrlKeyPressed = false; // Reset modifier key state
            setDropMode(null);
            dragMode = null;
        });

    }

    /**
     * Setup listeners to track expansion state changes
     */
    private void setupExpansionListeners() {
        addExpandListener(event -> {
            event.getItems().stream()
                    .map(Task::getId)
                    .forEach(expandedTaskIds::add);
            log.debug("Task expanded: {}, total expanded: {}",
                    event.getItems().stream().map(Task::getKey).collect(Collectors.joining(", ")),
                    expandedTaskIds.size());
        });

        addCollapseListener(event -> {
            event.getItems().stream()
                    .map(Task::getId)
                    .forEach(expandedTaskIds::remove);
            log.debug("Task collapsed: {}, total expanded: {}",
                    event.getItems().stream().map(Task::getKey).collect(Collectors.joining(", ")),
                    expandedTaskIds.size());
        });
    }

    /**
     * Setup keyboard navigation for Excel-like behavior
     * Used by JS code
     */
    private void setupKeyboardNavigation() {
        // Setup JavaScript for keyboard shortcuts including copy/paste
        getElement().executeJs(
                """
                        const grid = this;
                        if (!grid.__keyboardHandlersInstalled) {
                            grid.__keyboardHandlersInstalled = true;
                        
                            // Add keyboard event listener for copy/paste
                            grid.addEventListener('keydown', (e) => {
                                // Handle Ctrl+C or Cmd+C (copy)
                                if ((e.ctrlKey || e.metaKey) && e.key === 'c') {
                                    console.warn('--- copy shortcut detected');
                                    grid.dispatchEvent(new CustomEvent('copy-task'));
                                    e.preventDefault();
                                }
                        
                                // Handle Ctrl+V or Cmd+V (paste)
                                if ((e.ctrlKey || e.metaKey) && e.key === 'v') {
                                    console.warn('--- past shortcut detected');
                                    // Read from clipboard
                                    navigator.clipboard.readText().then(text => {
                                        if (text) {
                                            // Dispatch paste event to server
                                            grid.dispatchEvent(new CustomEvent('paste-task', {
                                                detail: { clipboardData: text }
                                            }));
                                        }
                                    }).catch(err => {
                                        console.error('Failed to read clipboard:', err);
                                    });
                                    e.preventDefault();
                                }
                            });
                        }
                        """
        );

        // Register server-side event listeners for indent/outdent
        getElement().addEventListener("indent-task", event -> {
            String taskIdStr = event.getEventData().get("event.detail.taskId").asText();
            if (taskIdStr != null && !taskIdStr.isEmpty()) {
                try {
                    UUID taskId = UUID.fromString(taskIdStr);
                    Task task = taskOrder.stream()
                            .filter(t -> t.getId().equals(taskId))
                            .findFirst()
                            .orElse(null);
                    if (task != null && !isReadOnly()) {
                        indentTask(task);
                    }
                } catch (NumberFormatException ex) {
                    log.warn("Invalid task ID for indent operation: {}", taskIdStr);
                }
            }
        }).addEventData("event.detail.taskId");

        getElement().addEventListener("outdent-task", event -> {
            String taskIdStr = event.getEventData().get("event.detail.taskId").asText();
            if (taskIdStr != null && !taskIdStr.isEmpty()) {
                try {
                    UUID taskId = UUID.fromString(taskIdStr);
                    Task task = taskOrder.stream()
                            .filter(t -> t.getId().equals(taskId))
                            .findFirst()
                            .orElse(null);
                    if (task != null && !isReadOnly()) {
                        outdentTask(task);
                    }
                } catch (NumberFormatException ex) {
                    log.warn("Invalid task ID for outdent operation: {}", taskIdStr);
                }
            }
        }).addEventData("event.detail.taskId");

        // Register server-side event listener for copy (Ctrl+C)
        getElement().addEventListener("copy-task", event -> {
            // Get the selected task from the grid's selection
            Set<Task> selectedItems = getSelectedItems();
            if (selectedItems != null && !selectedItems.isEmpty() && !isEditMode) {
                Task selectedTask = selectedItems.iterator().next();
                if (selectedTask != null) {
                    log.info("Copy operation detected for task: {} (ID: {})", selectedTask.getKey(), selectedTask.getId());
                    clipboardHandler.handleCopy(selectedTask);
                } else {
                    log.warn("Selected task is null");
                }
            } else {
                if (isEditMode) {
                    log.debug("Copy operation ignored - grid is in edit mode");
                } else {
                    log.debug("Copy operation detected but no task is selected");
                }
            }
        });

        // Register server-side event listener for paste (Ctrl+V)
        getElement().addEventListener("paste-task", event -> {
            String clipboardData = event.getEventData().get("event.detail.clipboardData").asText();
            if (clipboardData != null && !clipboardData.isEmpty() && !isEditMode && !isReadOnly()) {
                clipboardHandler.handlePaste(clipboardData);
            }
        }).addEventData("event.detail.clipboardData");

    }

    public void updateData(Sprint sprint, List<Task> taskOrder, List<User> allUsers) {
        // Only clear expansion state when loading a DIFFERENT sprint
        boolean sprintChanged = this.sprint == null ||
                !Objects.equals(this.sprint.getId(), sprint.getId());

        this.sprint    = sprint;
        this.taskOrder = taskOrder;
        this.allUsers.clear();
        this.allUsers.addAll(allUsers);

        if (sprintChanged) {
            // Clear expansion state and reset first load flag for new sprint
            expandedTaskIds.clear();
            isFirstLoad = true;
        }

        // Build and display hierarchical tree structure
        refreshTreeData();
    }


}
