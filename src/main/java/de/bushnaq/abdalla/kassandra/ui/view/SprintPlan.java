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

package de.bushnaq.abdalla.kassandra.ui.view;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dnd.DropTarget;
import com.vaadin.flow.component.grid.dnd.GridDropLocation;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.router.*;
import com.vaadin.flow.shared.Registration;
import com.vaadin.flow.theme.lumo.Lumo;
import com.vaadin.flow.theme.lumo.LumoUtility;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.report.gantt.SprintDates;
import de.bushnaq.abdalla.kassandra.rest.api.*;
import de.bushnaq.abdalla.kassandra.rest.dto.gantt.GanttChartDto;
import de.bushnaq.abdalla.kassandra.service.GanttChartService;
import de.bushnaq.abdalla.kassandra.service.insights.PersonHours;
import de.bushnaq.abdalla.kassandra.service.insights.PlanCheck;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.*;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The Plan tab of a sprint: its schedule, its tasks and the tasks that are not in a sprint yet. While the sprint is in
 * planning, the page also shows what is missing before the start and how much time the people have.
 */
@Route(value = "sprint-plan", layout = MainLayout.class)
@PageTitle("Plan")
@PermitAll // When security is enabled, allow all authenticated users
@RolesAllowed({"USER", "ADMIN"}) // Allow access to users with specific roles
@Slf4j
public class SprintPlan extends Main implements AfterNavigationObserver, FilterablePage {
    /** Opens the menu to add a task, a story or a milestone. */
    public static final String                       ADD_BUTTON_ID              = "add-button";
    /** The tasks without a sprint. */
    public static final String                       BACKLOG_ID                 = "plan-backlog";
    public static final String                       PAGE_TITLE_ID      = "sprint-plan-page-title";
    /** Opens and closes the tasks without a sprint, while the sprint is running. */
    public static final String                       BACKLOG_TOGGLE_ID          = "plan-backlog-toggle";
    public static final String                       CANCEL_BUTTON_ID           = "cancel-tasks-button";
    /** Tells what is missing before the start. */
    public static final String                       CHECK_ID                   = "plan-check";
    /** Name of the filter for incomplete tasks in the address. */
    public static final String                       CHECK_PARAMETER            = "check";
    public static final String                       CREATE_MILESTONE_BUTTON_ID = "create-milestone-button";
    public static final String                       CREATE_STORY_BUTTON_ID     = "create-story-button";
    public static final String                       CLOSE_SPRINT_BUTTON_ID     = "sprint-plan-close-sprint-button";
    public static final String                       REOPEN_SPRINT_BUTTON_ID    = "sprint-plan-reopen-sprint-button";
    public static final String                       CREATE_TASK_BUTTON_ID      = "create-task-button";
    public static final String                       EDIT_BUTTON_ID             = "edit-tasks-button";
    public static final String                       EXPAND_TOGGLE_BUTTON_ID    = "expand-toggle-button";
    public static final String                       GANTT_CHART_CONTAINER_ID   = "sprint-plan-gantt-chart-container";
    /**
     * Identifier of the page help button.
     */
    public static final String                       HELP_BUTTON_ID             = "sprint-plan-help-button";
    /** Hours of the people in a sprint that is in planning. */
    public static final String                       HOURS_ID                   = "plan-hours";
    private static final String                      INCOMPLETE                 = "incomplete";
    public static final String                       MENU_ITEM_ID               = MainLayout.ID_TAB_BASE + "sprint-plan";
    /** Opens the menu with less important actions. */
    public static final String                       MORE_BUTTON_ID             = "more-button";
    /**
     * Identifier of the control that opens the Gantt chart in a separate browser tab.
     */
    public static final String                       OPEN_GANTT_CHART_BUTTON_ID = "open-gantt-chart-button";
    public static final String                       ROUTE                      = "sprint-plan";
    public static final String                       SAVE_BUTTON_ID             = "save-tasks-button";
    /** Shows only the tasks that are not complete. */
    public static final String                       SHOW_INCOMPLETE_ID         = "plan-show-incomplete";
    public static final String                       OLD_DATES_ID               = "plan-old-dates";
    public static final String                       UPDATE_DATES_ID            = "plan-update-dates";
    /** Name of the sprint in the address. */
    public static final String                       SPRINT_PARAMETER           = "sprint";
    /** Starts a sprint that is in planning. */
    public static final String                       START_BUTTON_ID            = "start-sprint-button";
    /**
     * Identifier of the selected sprint's task grid.
     */
    public static final String                       TASK_GRID_ID               = "sprint-plan-task-grid";
    /** Identifier of the table of the tasks without a sprint. */
    public static final String                       UNPLANNED_GRID_ID          = "unplanned-task-grid";
    /** Name of the filter for people in the address. */
    public static final String                       USERS_PARAMETER            = "users";
    private final       Button                       addButton                  = new Button("Add", VaadinIcon.PLUS.create());
    private final       TaskGrid                     backlogGrid;                        // Grid for the Backlog sprint
    private final       Span                         backlogHint                = new Span();
    private             boolean                      backlogOpen                = false; // Only matters while the backlog is below the plan
    private final       Div                          backlogPanel               = new Div();
    private             Sprint                       backlogSprint              = null;  // Cached Backlog sprint
    private final       Button                       backlogToggle              = new Button("Backlog");
    private final       Button                       cancelButton               = new Button("Cancel");
    private final       Div                          check                      = new Div();
    private final       Div                          oldDates                   = new Div();
    private final       Clock                        clock;
    private final       Div                          content                    = new Div();
    private final       CrossGridDragDropCoordinator dragDropCoordinator;              // Coordinator for cross-grid drag & drop
    private final       Button                       editButton                 = new Button("Edit all", VaadinIcon.EDIT.create());
    private             boolean                      expandAllStories           = true;  // Default to expanded
    private             Button                       expandButton;
    private final       FeatureApi                   featureApi;
    private final       PageFilter<Task>             filter                     = new PageFilter<>("task", "tasks", this::getSearchText);
    private final       FilterBar<Task>              filterBar;
    /** Says how to fill a plan without tasks. */
    private final       Div                          emptyState                 = new Div();
    private final       Div                          ganttChartContainer        = new Div();
    @Autowired
    private             GanttChartService            ganttChartService;
    /** False if a calculation today would give other dates than the saved ones. */
    private             boolean                      datesCurrent               = true;
    private final       TaskGrid                     grid;
    private             Button                       closeSprintItem;
    @Autowired
    private             CloseSprintDialogOpener      closeSprintDialogOpener;
    private             Button                       reopenSprintItem;
    private final       SmartHeader                  headerLayout;
    private final       Paragraph                    hint                       = new Paragraph();
    private final       Div                          hours                      = new Div();
    private final       JsonMapper                   jsonMapper;
    private             User                         loggedInUser               = null;
    private final       Button                       moreButton                 = new Button(VaadinIcon.ELLIPSIS_DOTS_H.create());
    private             List<PersonHours>            personHours                = List.of();
    private final       ProductApi                   productApi;
    private final       Button                       saveButton                 = new Button("Save");
    private             Sprint                       sprint;                             // Current sprint being displayed in grid
    private final       SprintApi                    sprintApi;
    private final       Span                         sprintDates                = new Span();
    private             UUID                         sprintId;
    private final       Button                       startButton                = new Button("Start sprint", VaadinIcon.FLAG_O.create());
    private final       TaskApi                      taskApi;
    private             Registration                 themeChangedRegistration;
    private final       UserApi                      userApi;
    @Autowired
    private             UserSessionState             userSessionState;
    private             List<User>                   users                      = new ArrayList<>();
    private final       VersionApi                   versionApi;
    private final       WorklogApi                   worklogApi;

    public SprintPlan(WorklogApi worklogApi, TaskApi taskApi, SprintApi sprintApi, ProductApi productApi, VersionApi versionApi, FeatureApi featureApi, UserApi userApi, Clock clock, JsonMapper jsonMapper) {
        this.worklogApi = worklogApi;
        this.taskApi    = taskApi;
        this.sprintApi  = sprintApi;
        this.productApi = productApi;
        this.versionApi = versionApi;
        this.featureApi = featureApi;
        this.userApi    = userApi;
        this.clock      = clock;
        this.jsonMapper = jsonMapper;

        try {
            // Give the page a dedicated scrolling area for the tall sprint/backlog content.
            setSizeFull();
            getStyle().set("overflow", "hidden").set("min-height", "0");
            addClassNames("plan-page", LumoUtility.BoxSizing.BORDER, LumoUtility.Display.FLEX, LumoUtility.FlexDirection.COLUMN);

            filter.addChoice(USERS_PARAMETER, "People", task -> task.getResourceId() == null ? null : task.getResourceId().toString());
            filter.addChoice(CHECK_PARAMETER, "To check", task -> PlanCheck.isIncomplete(task) ? INCOMPLETE : null);
            filter.setOptions(CHECK_PARAMETER, List.of(new PageFilter.Option(INCOMPLETE, "Person or estimate is missing")));
            filterBar = new FilterBar<>(filter);
            filterBar.setOnChange(this::showFilteredTasks);
            headerLayout = createHeader();

            grid = createGrid(TASK_GRID_ID);
            grid.setOnEdit(this::enterEditMode);
            backlogGrid = createGrid(UNPLANNED_GRID_ID);
            backlogGrid.showAsBacklog();

            // Setup cross-grid drag & drop coordinator
            dragDropCoordinator = new CrossGridDragDropCoordinator(this::handleCrossGridTransfer);
            dragDropCoordinator.register(grid);
            dragDropCoordinator.register(backlogGrid);
            grid.setDragDropCoordinator(dragDropCoordinator);
            backlogGrid.setDragDropCoordinator(dragDropCoordinator);
            grid.setOnMoveTask(task -> moveTask(task, grid, backlogGrid));
            backlogGrid.setOnMoveTask(task -> moveTask(task, backlogGrid, grid));

            check.setId(CHECK_ID);
            check.addClassName("plan-check");
            oldDates.setId(OLD_DATES_ID);
            oldDates.addClassName("plan-check");
            hours.setId(HOURS_ID);
            hours.addClassName("plan-hours");
            ganttChartContainer.setId(GANTT_CHART_CONTAINER_ID);
            ganttChartContainer.addClassName("plan-chart");
            hint.setText("Drag a task to another place to move it. Hold Ctrl and drag it onto another task to choose what "
                    + "comes before it, or use the column After.");
            hint.addClassName("plan-hint");
            Div plan = new Div(oldDates, check, hours, ganttChartContainer, emptyState, grid, hint);
            plan.addClassName("plan-main");
            createBacklogPanel();
            content.add(plan, backlogPanel);
            content.addClassName("plan-content");

            Scroller scroller = new Scroller(content, Scroller.ScrollDirection.VERTICAL);
            scroller.setSizeFull();
            scroller.getStyle().set("min-height", "0");
            add(headerLayout, scroller);

            String userEmail = getUserEmail();
            try {
                loggedInUser = userApi.getByEmail(userEmail).orElse(null);
            } catch (ResponseStatusException e) {
                log.warn("Could not find user with email: " + userEmail, e);
            }

        } catch (Exception e) {
            log.error("Error initializing the sprint plan", e);
            throw e;
        }
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        Map<String, List<String>> parameters = event.getLocation().getQueryParameters().getParameters();
        sprintId = findSprint(parameters);
        userSessionState.setLastSelectedSprintId(sprintId);
        if (sprintId == null) {
            log.warn("No sprints found");
            headerLayout.setTitle("Plan");
            content.removeAll();
            content.add(new EmptyState("There is no sprint to plan", "Create a sprint first. You only see the sprints of products that you have access to.")
                    .addAction("Go to all sprints", () -> UI.getCurrent().navigate(AllSprintsTimeline.class)));
            Stream.of(editButton, moreButton, addButton, startButton).forEach(component -> component.setVisible(false));
            return;
        }

        loadData();
        filter.clear();
        filter.readParameters(parameters);
        updateMainLayout();
        refreshGrid();
        updateAddress();
        filterBar.applyAiFromLink(parameters);
    }

    /**
     * Uses the sprint of the address, or else the last one the user has seen, or else any other one.
     */
    private UUID findSprint(Map<String, List<String>> parameters) {
        List<Sprint> sprints = sprintApi.getAll();
        String       wanted  = parameters.getOrDefault(SPRINT_PARAMETER, List.of("")).getFirst();
        UUID         last    = userSessionState.getLastSelectedSprintId();
        return sprints.stream().filter(candidate -> candidate.getId().toString().equals(wanted)).findFirst()
                .or(() -> sprints.stream().filter(candidate -> candidate.getId().equals(last)).findFirst())
                .or(() -> sprints.stream().filter(candidate -> !isBacklog(candidate)).findFirst())
                .map(Sprint::getId).orElse(null);
    }

    private static boolean isBacklog(Sprint sprint) {
        return DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME.equals(sprint.getName());
    }

    private Optional<MainLayout> findMainLayout() {
        return MainLayout.findParent(this).filter(MainLayout.class::isInstance).map(MainLayout.class::cast);
    }

    private void updateAgentContext() {
        String context = "The user is viewing the plan of sprint '" + sprint.getName() + "' (sprintId=" + sprint.getId() + ", status "
                + sprint.getStatus() + ")";
        if (backlogSprint != null) {
            context += " alongside backlog sprint '" + backlogSprint.getName() + "' (sprintId=" + backlogSprint.getId() + ")";
        }
        context += "." + (expandAllStories ? " All stories are expanded." : " Stories are collapsed.");
        String missing = PlanCheck.of(sprint).describe();
        if (!missing.isEmpty()) {
            context += " " + missing;
        }
        String filters = filterBar.describeForAgent();
        String text    = filters == null ? context : context + " " + filters;
        findMainLayout().ifPresent(mainLayout -> mainLayout.setViewContext(text));
    }

    /**
     * Cancel edit mode and discard all changes
     */
    private void cancelEditMode() {
        grid.getModifiedTasks().clear();

        // Reload data to discard changes
        loadData();
        refreshGrid();
        exitEditMode();
    }

    /**
     * The backlog is next to the plan while the sprint is in planning, and below it later. It keeps its place in the
     * page, only its style changes.
     */
    private void createBacklogPanel() {
        backlogToggle.setId(BACKLOG_TOGGLE_ID);
        backlogToggle.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        backlogToggle.addClassName("plan-backlog-title");
        backlogToggle.addClickListener(event -> {
            if (!isInPlanning()) {
                backlogOpen = !backlogOpen;
                updateBacklogPanel();
            }
        });
        backlogHint.addClassName("plan-backlog-hint");
        Div header = new Div(backlogToggle, backlogHint);
        header.addClassName("plan-backlog-header");
        // Also works while the table is closed or empty
        DropTarget.create(header).addDropListener(event -> {
            if (!grid.isEditMode()) {
                dragDropCoordinator.handleCrossGridDrop(backlogGrid, null, GridDropLocation.BELOW);
            }
        });
        backlogPanel.setId(BACKLOG_ID);
        backlogPanel.addClassName("plan-backlog");
        backlogPanel.add(header, backlogGrid);
    }

    private TaskGrid createGrid(String id) {
        TaskGrid grid = new TaskGrid(clock, getLocale(), jsonMapper);
        grid.setId(id);
        grid.setOnSaveAllChangesAndRefresh(this::saveAllChangesAndRefresh);
        grid.setOnDeleteTask(this::deleteTaskAndRefresh);
        grid.setWidthFull();
        return grid;
    }

    /**
     * Creates the title with the filters and the actions
     */
    private SmartHeader createHeader() {
        SmartHeader header = new SmartHeader("Plan", PAGE_TITLE_ID, null);
        header.setId("page-header");
        sprintDates.addClassName("plan-dates");
        header.setSummary(sprintDates);
        header.setSearch(filterBar);

        addButton.setId(ADD_BUTTON_ID);
        ButtonMenu addMenu = new ButtonMenu(addButton, "Add");
        addMenu.addItem("Task", CREATE_TASK_BUTTON_ID, () -> grid.createTask(loggedInUser));
        addMenu.addItem("Story", CREATE_STORY_BUTTON_ID, this::createStory);
        addMenu.addItem("Milestone", CREATE_MILESTONE_BUTTON_ID, this::createMilestone);

        moreButton.setId(MORE_BUTTON_ID);
        moreButton.setAriaLabel("More");
        moreButton.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        ButtonMenu moreMenu = new ButtonMenu(moreButton, "More");
        expandButton = moreMenu.addItem("Close all stories", EXPAND_TOGGLE_BUTTON_ID, this::toggleStoryExpansion);
        closeSprintItem = moreMenu.addItem("Close sprint", CLOSE_SPRINT_BUTTON_ID, () -> closeSprintDialogOpener.open(sprintId, this::openOverview));
        reopenSprintItem = moreMenu.addItem("Open sprint again", REOPEN_SPRINT_BUTTON_ID, () -> closeSprintDialogOpener.confirmReopen(sprint, this::openOverview));
        // The browser only opens a window directly after a click
        moreMenu.addItem("Open chart in new window", OPEN_GANTT_CHART_BUTTON_ID, () -> { }).getElement().executeJs(
                "this.addEventListener('click', () => window.detachKassandraChart($0));", GANTT_CHART_CONTAINER_ID);

        editButton.setId(EDIT_BUTTON_ID);
        editButton.addClickListener(e -> enterEditMode());
        saveButton.setId(SAVE_BUTTON_ID);
        saveButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        saveButton.setVisible(false);
        saveButton.addClickListener(e -> saveAllChangesAndRefresh());
        cancelButton.setId(CANCEL_BUTTON_ID);
        cancelButton.setVisible(false);
        cancelButton.addClickListener(e -> cancelEditMode());
        startButton.setId(START_BUTTON_ID);
        startButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        startButton.addClickListener(e -> startSprint());
        List.of(editButton, addButton, startButton, saveButton, cancelButton).forEach(button -> button.addThemeVariants(ButtonVariant.LUMO_SMALL));
        header.addActions(editButton, moreButton, addButton, startButton, cancelButton, saveButton);

        HelpDrawer helpDrawer = new HelpDrawer("Plan", "help/sprint-plan.md", true);
        header.setHelpButton(helpDrawer.createToggleButton(HELP_BUTTON_ID));
        add(helpDrawer);
        return header;
    }

    private void startSprint() {
        Status old = sprint.getStatus();
        PlanningOperationContext.begin();
        try {
            // From now on the planned end is fixed, so it is calculated once more
            taskApi.schedule(sprintId);
            loadData();
            sprint.setStatus(Status.STARTED);
            sprintApi.update(sprint);
            log.info("Started sprint {}", sprint.getName());
        } catch (Exception ex) {
            log.error("Failed to start sprint {}", sprint.getName(), ex);
            sprint.setStatus(old);
            showError("The sprint was not started: " + ex.getMessage());
            return;
        } finally {
            PlanningOperationContext.clear();
        }
        Notification.show(sprint.getName() + " is running.", 3000, Notification.Position.BOTTOM_END);
        loadData();
        refreshGrid();
        findMainLayout().ifPresent(MainLayout::refreshUndoRedoToolbar);
    }

    /** The overview shows the result of a closed sprint. */
    private void openOverview() {
        getUI().ifPresent(ui -> ui.navigate(SprintOverview.class, QueryParameters.of(SPRINT_PARAMETER, sprintId.toString())));
    }

    private static void showError(String message) {
        Notification.show(message, 5000, Notification.Position.BOTTOM_END).addThemeVariants(NotificationVariant.LUMO_ERROR);
    }

    /**
     * Create a new Milestone task
     */
    private void createMilestone() {
        long nextOrderId = sprint.getNextOrderId();

        Task task = new Task();
        task.setName("New Milestone-" + nextOrderId);
        task.setSprint(sprint);
        task.setSprintId(sprint.getId());
        task.setMilestone(true);
        task.setStart(ParameterOptions.getLocalNow().withHour(8).withMinute(0).withSecond(0).withNano(0));

        changePlan(() -> taskApi.persist(task));
        loadData();
        refreshGrid();
    }

    /**
     * Create a new Story task
     */
    private void createStory() {
        long nextOrderId = sprint.getNextOrderId();

        Task task = new Task();
        task.setName("New Story-" + nextOrderId);
        task.setSprint(sprint);
        task.setSprintId(sprint.getId());

        changePlan(() -> taskApi.persist(task));
        loadData();
        refreshGrid();
    }

    /**
     * Saves a change of the plan and then the new dates of the sprint, as one step for undo.
     *
     * @param change saves the change
     */
    private void changePlan(Runnable change) {
        PlanningOperationContext.begin();
        try {
            change.run();
            saveDates();
        } finally {
            PlanningOperationContext.clear();
        }
    }

    /** The change of the plan is already saved, so an error must not stop the page. */
    private void saveDates() {
        try {
            taskApi.schedule(sprintId);
        } catch (Exception e) {
            log.error("Cannot calculate the dates of sprint {}", sprint.getName(), e);
            showError("The dates were not calculated: " + e.getMessage());
        }
    }

    /**
     * Deletes the given task via the REST API and reloads the view.
     * Handles child-task cascade and relation cleanup on the server side.
     * Shows an error notification if the call fails.
     *
     * @param task the task to delete
     */
    private void deleteTaskAndRefresh(Task task) {
        try {
            changePlan(() -> taskApi.deleteById(task.getId()));
        } catch (Exception e) {
            log.error("Failed to delete task {}: {}", task.getKey(), e.getMessage(), e);
            showError("The task was not deleted: " + e.getMessage());
            return;
        }
        loadData();
        refreshGrid();
    }

    /**
     * Display error message for Gantt chart generation failure
     */
    private void displayGanttError(String message) {
        ganttChartContainer.removeAll();
        Paragraph error = new Paragraph("The chart cannot be shown: " + message);
        error.addClassName("plan-error");
        ganttChartContainer.add(error);
    }

    /**
     * Enter edit mode - enable editing for all rows
     */
    private void enterEditMode() {
        grid.getModifiedTasks().clear();
        grid.addClassName("edit-mode");
        grid.setEditMode(true);
        updateButtons();
    }

    /**
     * Exit edit mode
     */
    private void exitEditMode() {
        grid.removeClassName("edit-mode");
        grid.setEditMode(false);
        updateButtons();
    }

    private void updateButtons() {
        boolean editMode = grid.isEditMode();
        boolean closed   = sprint != null && sprint.isClosed(); // its tasks stay as they are
        editButton.setVisible(!editMode && !closed);
        moreButton.setVisible(!editMode);
        addButton.setVisible(!editMode && !closed);
        closeSprintItem.setVisible(sprint != null && sprint.getStatus() == Status.STARTED && !isBacklog(sprint));
        reopenSprintItem.setVisible(closed);
        startButton.setVisible(!editMode && isInPlanning());
        saveButton.setVisible(editMode);
        cancelButton.setVisible(editMode);
        // Only one button has the strong color
        boolean empty   = sprint != null && sprint.getTasks().isEmpty(); // then the message has the strong color
        boolean hasWork = sprint != null && sprint.getTasks().stream().anyMatch(PlanCheck::isWork);
        startButton.setThemeVariant(ButtonVariant.LUMO_PRIMARY, hasWork);
        addButton.setThemeVariant(ButtonVariant.LUMO_PRIMARY, !empty && !(isInPlanning() && hasWork));
        // Moving a task would save the open changes
        backlogGrid.setEnabled(!editMode);
    }

    private boolean isInPlanning() {
        return sprint != null && sprint.getStatus() == Status.CREATED && !isBacklog(sprint);
    }

    /**
     * Collects the words by which a task is found. The task is also found by its story and its person.
     */
    private String getSearchText(Task task) {
        Task story = task.getParentTask();
        User person = task.getResourceId() == null ? null
                : users.stream().filter(user -> user.getId().equals(task.getResourceId())).findFirst().orElse(null);
        return Stream.of(task.getKey(), task.getName(), task.getNotes(), story == null ? null : story.getKey(),
                        story == null ? null : story.getName(), person == null ? null : person.getName())
                .filter(Objects::nonNull).collect(Collectors.joining(" "));
    }

    @Override
    public FilterBar<?> getFilterBar() {
        return filterBar;
    }

    /**
     * Finds the tasks that match the filters. A story is visible if it matches or if one of its tasks does.
     */
    private List<Task> filterTasks(List<Task> tasks) {
        return tasks.stream().filter(task -> filter.test(task) || task.getChildTasks().stream().anyMatch(filter))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private void showFilteredTasks() {
        updateAddress();
        updateAgentContext();
        updateTables();
    }

    private void updateTables() {
        grid.updateData(sprint, filterTasks(sprint.getTasks()), users);
        if (backlogSprint != null) {
            backlogGrid.updateData(backlogSprint, filterTasks(backlogSprint.getTasks()), users);
        }
        updateBacklogPanel();
    }

    /**
     * Get the currently logged-in user's name or email.
     * Copied from MainLayout for consistency.
     */
    private String getUserEmail() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String         userEmail      = authentication != null ? authentication.getName() : "Guest";

        // If using OIDC, try to get the email address from authentication details
        if (authentication != null && authentication.getPrincipal() instanceof org.springframework.security.oauth2.core.oidc.user.OidcUser oidcUser) {
            String email = oidcUser.getEmail();
            if (email != null && !email.isEmpty()) {
                userEmail = email;
            }
        }
        return userEmail;
    }

    /**
     * Find the story that should be the parent for a task at the given position.
     * Looks backwards from the position to find the enclosing story.
     *
     * @param taskOrder The ordered list of tasks
     * @param position  The position to check
     * @return The parent story, or null if no parent found
     */
    private Task findParentStoryForPosition(List<Task> taskOrder, int position) {
        // Look backwards from position to find the enclosing story
        for (int i = position - 1; i >= 0; i--) {
            Task candidate = taskOrder.get(i);
            if (candidate.isStory()) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * Handle task transfer between Sprint grid and Backlog grid.
     * This is called when a task is dragged from one grid and dropped into another.
     *
     * @param event The cross-grid transfer event containing all necessary information
     */
    private void handleCrossGridTransfer(CrossGridDragDropCoordinator.CrossGridTransferEvent event) {
        Task             task         = event.task();
        List<Task>       childTasks   = event.childTasks();
        TaskGrid         sourceGrid   = event.sourceGrid();
        TaskGrid         targetGrid   = event.targetGrid();
        Task             dropTarget   = event.dropTargetTask();
        GridDropLocation dropLocation = event.dropLocation();

        Sprint sourceSprint = sourceGrid.getSprint();
        Sprint targetSprint = targetGrid.getSprint();

        if (sourceSprint == null || targetSprint == null) {
            log.warn("Cannot transfer task - source or target sprint is null");
            return;
        }

        log.info("Cross-grid transfer: {} from sprint '{}' to sprint '{}'",
                task.getKey(), sourceSprint.getName(), targetSprint.getName());

        // Collect all modified tasks for batch saving
        java.util.Set<Task> modifiedTasks = new java.util.HashSet<>();

        // 1. Handle parent-child relationships - remove from current parent
        Task oldParent = task.getParentTask();
        if (oldParent != null) {
            oldParent.removeChildTask(task);
            modifiedTasks.add(oldParent);
            log.debug("Removed task {} from parent {}", task.getKey(), oldParent.getKey());
        }

        // 2. Remove from source sprint's task list
        sourceSprint.getTasks().remove(task);
        sourceGrid.getTaskOrder().remove(task);
        log.debug("Removed task {} from source sprint", task.getKey());

        // 3. If moving a story, also remove all children from source
        if (task.isStory() && !childTasks.isEmpty()) {
            for (Task child : childTasks) {
                sourceSprint.getTasks().remove(child);
                sourceGrid.getTaskOrder().remove(child);
                log.debug("Removed child task {} from source sprint", child.getKey());
            }
        }

        // 4. Remove broken relations (predecessors that now point across sprints)
        List<Task> allMovedTasks = new ArrayList<>();
        allMovedTasks.add(task);
        if (task.isStory() && !childTasks.isEmpty()) {
            allMovedTasks.addAll(childTasks);
        }
        removeBrokenRelations(allMovedTasks, sourceSprint, targetSprint, modifiedTasks);

        // 5. Update task's sprint reference
        task.setSprintId(targetSprint.getId());
        task.setSprint(targetSprint);

        // 6. Add to target sprint
        targetSprint.addTask(task);

        // 7. Determine insertion position in target grid
        List<Task> targetTaskOrder = targetGrid.getTaskOrder();
        int        insertIndex;

        if (dropTarget != null) {
            int dropTargetIndex = targetTaskOrder.indexOf(dropTarget);
            if (dropLocation == GridDropLocation.BELOW) {
                // If dropping below a story, insert after its last visible child
                insertIndex = dropTargetIndex + 1;
                for (int i = insertIndex; i < targetTaskOrder.size() && targetTaskOrder.get(i).getParentTask() == dropTarget; i++) {
                    insertIndex = i + 1;
                }
            } else {
                insertIndex = dropTargetIndex;
            }
        } else {
            // Drop at end
            insertIndex = targetTaskOrder.size();
        }

        // 8. Insert into target task order
        targetTaskOrder.add(insertIndex, task);
        insertIndex++; // Move past the task we just inserted for children

        // 9. Determine new parent for tasks (if the task needs parenting)
        if (task.isTask()) {
            Task newParent = findParentStoryForPosition(targetTaskOrder, targetTaskOrder.indexOf(task));
            if (newParent != null) {
                newParent.addChildTask(task);
                modifiedTasks.add(newParent);
                log.debug("Added task {} to new parent {}", task.getKey(), newParent.getKey());
            }
        }

        // 10. If moving a story, also move all children
        if (task.isStory() && !childTasks.isEmpty()) {
            for (Task child : childTasks) {
                // Update sprint reference
                child.setSprintId(targetSprint.getId());
                child.setSprint(targetSprint);
                targetSprint.addTask(child);

                // Insert child after the story (maintaining order)
                targetTaskOrder.add(insertIndex, child);
                insertIndex++;

                // Mark child as modified
                child.setStart(null); // Reset start date to force recalculation
                modifiedTasks.add(child);
                log.debug("Moved child task {} to target sprint", child.getKey());
            }
        }

        // 11. Recalculate order IDs for both grids and mark affected tasks as modified
        modifiedTasks.addAll(TaskOrder.update(targetSprint.getTasks(), targetTaskOrder, allMovedTasks));
        modifiedTasks.addAll(TaskOrder.update(sourceSprint.getTasks(), sourceGrid.getTaskOrder(), List.of()));

        // 12. Transfer expansion state for Stories from source to target grid
        if (task.isStory()) {
            boolean wasExpanded = sourceGrid.removeAndReturnExpansionState(task.getId());
            if (wasExpanded) {
                targetGrid.addExpansionState(task.getId());
            }
        }

        // 13. Mark the main task as modified
        task.setStart(null); // Reset start date to force recalculation
        modifiedTasks.add(task);

        // 14. Add all modified tasks to the appropriate grid's modifiedTasks collection
        log.info("Marking {} tasks as modified from cross-grid transfer", modifiedTasks.size());
        for (Task modifiedTask : modifiedTasks) {
            // Add to the grid that owns this task (based on sprint)
            if (modifiedTask.getSprintId() != null && modifiedTask.getSprintId().equals(targetSprint.getId())) {
                targetGrid.getModifiedTasks().add(modifiedTask);
            } else {
                sourceGrid.getModifiedTasks().add(modifiedTask);
            }
        }

        // 15. Save all changes and refresh both grids
        try {
            saveAllChangesAndRefresh();
        } catch (Exception e) {
            log.error("Cannot move task {} from sprint '{}' to sprint '{}'", task.getKey(), sourceSprint.getName(), targetSprint.getName(), e);
            showError("The task was not moved: " + e.getMessage());
            List.of(grid, backlogGrid).forEach(table -> table.getModifiedTasks().clear());
            loadData();
            refreshGrid();
        }
    }

    /**
     * Moves a task without the mouse. It is added at the end.
     */
    private void moveTask(Task task, TaskGrid source, TaskGrid target) {
        if (target.getSprint() == null) {
            return;
        }
        handleCrossGridTransfer(new CrossGridDragDropCoordinator.CrossGridTransferEvent(task, new ArrayList<>(task.getChildTasks()),
                source, target, null, GridDropLocation.BELOW));
    }

    /**
     * Runs a request in the background with the rights of the user.
     */
    private static <T> CompletableFuture<T> load(Supplier<T> request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return CompletableFuture.supplyAsync(() -> {
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            try {
                return request.get();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }

    private Sprint loadBacklog() {
        Sprint backlog = sprintApi.getBacklogSprint();
        if (backlog != null) {
            backlog.initialize();
            backlog.initUserMap(userApi.getAll(backlog.getId()));
            backlog.initTaskMap(taskApi.getAll(backlog.getId()), worklogApi.getAll(backlog.getId()));
            backlog.recalculate(ParameterOptions.getLocalNow());
        }
        return backlog;
    }

    private void loadData() {
        LocalDateTime                    now            = ParameterOptions.getLocalNow();
        CompletableFuture<Sprint>        sprintFuture   = load(() -> sprintApi.getById(sprintId));
        CompletableFuture<List<User>>    sprintUsers    = load(() -> userApi.getAll(sprintId));
        CompletableFuture<List<Task>>    tasks          = load(() -> taskApi.getAll(sprintId));
        CompletableFuture<List<Worklog>> worklogs       = load(() -> worklogApi.getAll(sprintId));
        CompletableFuture<List<User>>    allUsers       = load(userApi::getAll);
        CompletableFuture<Sprint>        backlog        = load(this::loadBacklog);
        try {
            sprint = sprintFuture.get();
            sprint.initialize();
            sprint.initUserMap(sprintUsers.get());
            sprint.initTaskMap(tasks.get(), worklogs.get());
            sprint.recalculate(now);
            users         = allUsers.get();
            backlogSprint = backlog.get();
            if (backlogSprint != null && backlogSprint.getId().equals(sprint.getId())) {
                // If selected sprint IS the backlog, don't duplicate it
                backlogSprint = null;
            }
        } catch (InterruptedException | ExecutionException e) {
            throw new IllegalStateException("Cannot load the sprint", e);
        }
        SprintDates.complete(sprint, now);
        datesCurrent = !isInPlanning() || SprintDates.isCurrent(sprint, now);
        personHours = isInPlanning() ? PersonHours.of(sprint, sprintApi.getAll(), taskApi.getAll(),
                backlogSprint == null ? null : backlogSprint.getId(), now) : List.of();

        filter.setOptions(USERS_PARAMETER, users.stream().sorted(Comparator.comparing(User::getName, String.CASE_INSENSITIVE_ORDER))
                .map(user -> new PageFilter.Option(user.getId().toString(), user.getName())).toList());
        filter.setEntries(sprint.getTasks().stream().filter(PlanCheck::isWork).toList());
    }

    /**
     * Subscribes to {@link ThemeChangedEvent} so the Gantt chart is re-generated in the new theme.
     *
     * @param attachEvent the attach event
     */
    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        themeChangedRegistration = ComponentUtil.addListener(
                attachEvent.getUI(), ThemeChangedEvent.class, e -> {
                    if (sprint != null) {
                        refreshGrid();
                    }
                });
    }

    /**
     * Removes the {@link ThemeChangedEvent} subscription to prevent memory leaks.
     *
     * @param detachEvent the detach event
     */
    @Override
    protected void onDetach(DetachEvent detachEvent) {
        detachEvent.getUI().getPage().executeJs(
                "window.releaseKassandraChart && window.releaseKassandraChart($0);",
                GANTT_CHART_CONTAINER_ID);
        if (themeChangedRegistration != null) {
            themeChangedRegistration.remove();
            themeChangedRegistration = null;
        }
        super.onDetach(detachEvent);
    }

    /**
     * Builds the {@link GanttChartDto} server-side and pushes it to the browser via
     * {@code mountGanttChart(containerId, data)} so the generated frontend bundle can
     * render the interactive, zoomable client-side Gantt chart.
     * <p>
     * The chart window is padded by {@code preRun}/{@code postRun} days (matching the
     * SVG renderer) to leave room for user-name labels on the left and task-name labels
     * that overflow the right edge of a bar.
     * <p>
     * Called both on first load and when the user toggles the theme.
     */
    private void refreshGanttChart() {
        getUI().ifPresent(ui -> {
            boolean isDark = ui.getElement().getThemeList().contains(com.vaadin.flow.theme.lumo.Lumo.DARK);
            try {
                GanttChartDto dto  = ganttChartService.build(sprint, ParameterOptions.getLocalNow(), isDark);
                String        json = jsonMapper.writeValueAsString(dto);
                // Dev:  individual ES module files (npm run build:static)
                // Prod: single minified bundle (npm run build:static:prod, built by Maven)
                ui.getPage().executeJs(
                        ChartScript.draw("gantt/gantt-bundle.js", "window.mountGanttChart($0, JSON.parse($1), $2)"),
                        GANTT_CHART_CONTAINER_ID, json, sprint.getName() + " - Gantt chart"
                );
                log.info("Gantt Chart data size = {}", json.length());
                log.debug("Gantt chart DTO pushed to client for sprint '{}'", sprint.getName());
            } catch (Exception e) {
                log.error("Failed to build Gantt chart data for sprint '{}'", sprint.getName(), e);
                displayGanttError(e.getMessage());
                ui.getPage().executeJs("window.clearKassandraChart && window.clearKassandraChart();");
            }
        });
    }

    /**
     * Shows the loaded sprint and the backlog.
     */
    private void refreshGrid() {
        headerLayout.setTitle(sprint.getName());
        updateDates();
        updateButtons();
        updateCheck();
        updateHours();
        filterBar.refresh();
        updateAgentContext();
        grid.setExpandInitially(expandAllStories);
        backlogGrid.setExpandInitially(expandAllStories);
        updateTables();

        updateEmptyState();

        // The backlog has no schedule
        boolean hasChart = !isBacklog(sprint) && !sprint.getTasks().isEmpty();
        ganttChartContainer.setVisible(hasChart);
        if (hasChart) {
            refreshGanttChart();
        } else {
            getUI().ifPresent(ui -> ui.getPage().executeJs(
                    "window.releaseKassandraChart && window.releaseKassandraChart($0);",
                    GANTT_CHART_CONTAINER_ID));
        }
    }

    /**
     * Says how to fill a plan without tasks. The table stays if the backlog has tasks that can be dragged into it.
     */
    private void updateEmptyState() {
        boolean empty       = sprint.getTasks().isEmpty();
        boolean fromBacklog = isInPlanning() && backlogSprint != null && !backlogSprint.getTasks().isEmpty();
        emptyState.removeAll();
        emptyState.setVisible(empty);
        grid.setVisible(!empty || fromBacklog);
        hint.setVisible(!empty);
        if (!empty) {
            return;
        }
        if (sprint.isClosed()) {
            emptyState.add(new EmptyState("This sprint has no tasks", "A closed sprint does not change. Open it again to add tasks."));
            return;
        }
        emptyState.add(new EmptyState(isBacklog(sprint) ? "The backlog is empty" : "Add the first story",
                "A story is a part of the work, for example \"Sign in\". Its tasks are the steps, each with an estimate and a person. "
                        + (isBacklog(sprint) ? "The tasks wait here until you plan them in a sprint." : "Kassandra calculates the dates from them.")
                        + (fromBacklog ? " You can also drag a task from the backlog into the table." : ""))
                .addAction("Add a story", this::createStory).addAction("Add a task", () -> grid.createTask(loggedInUser)));
    }

    private void updateDates() {
        LocalDateTime now  = ParameterOptions.getLocalNow();
        String        text = sprint.getStart() == null || sprint.getEnd() == null || sprint.getTasks().isEmpty() ? ""
                : SprintKeyNumbers.formatDay(sprint.getStart(), now) + " to " + SprintKeyNumbers.formatDay(sprint.getEnd(), now);
        if (isInPlanning()) {
            text += text.isEmpty() ? "In planning" : ", in planning";
        } else if (sprint.isClosed()) {
            text += text.isEmpty() ? "Closed" : ", closed";
        }
        sprintDates.setText(text);
    }

    /**
     * Tells what is missing. This never blocks the start.
     */
    private void updateCheck() {
        updateOldDates();
        PlanCheck result = PlanCheck.of(sprint);
        check.removeAll();
        check.setVisible(isInPlanning() && result.things() > 0);
        if (check.isVisible()) {
            Span title = new Span(result.things() == 1 ? "1 thing to check before the start." : result.things() + " things to check before the start.");
            title.addClassName("plan-check-title");
            Div    text = new Div(title, new Span(" " + result.describe()));
            Button show = new Button("Show only these tasks", event -> {
                filter.clear();
                filter.setSelected(CHECK_PARAMETER, List.of(INCOMPLETE));
                filterBar.refresh();
                showFilteredTasks();
            });
            show.setId(SHOW_INCOMPLETE_ID);
            show.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            check.add(VaadinIcon.WARNING.create(), text, show);
        }
    }

    /**
     * Time has passed, or somebody has new days off. The saved dates stay until the user wants new ones, because all pages
     * show them.
     */
    private void updateOldDates() {
        oldDates.removeAll();
        oldDates.setVisible(!datesCurrent);
        if (datesCurrent) {
            return;
        }
        Span title = new Span("The dates are not up to date.");
        title.addClassName("plan-check-title");
        Div    text   = new Div(title, new Span(" Time has passed, or somebody has new days off. Starting the sprint updates them, too."));
        Button update = new Button("Update dates", event -> {
            changePlan(() -> {
            });
            loadData();
            refreshGrid();
            findMainLayout().ifPresent(MainLayout::refreshUndoRedoToolbar);
        });
        update.setId(UPDATE_DATES_ID);
        update.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        oldDates.add(VaadinIcon.CALENDAR_CLOCK.create(), text, update);
    }

    private void updateHours() {
        hours.removeAll();
        hours.setVisible(!personHours.isEmpty());
        if (personHours.isEmpty()) {
            return;
        }
        H3   title = new H3("Hours per person");
        Span note  = new Span("Planned and available until " + SprintKeyNumbers.formatDay(sprint.getEnd(), ParameterOptions.getLocalNow())
                + ". Holidays and absences are subtracted.");
        Div header = new Div(title, note);
        header.addClassName("plan-hours-header");
        Div people = new Div();
        people.addClassName("plan-hours-people");
        personHours.forEach(entry -> people.add(new PersonHoursBar(entry)));
        hours.add(header, people);
    }

    private void updateBacklogPanel() {
        backlogPanel.setVisible(backlogSprint != null && !sprint.isClosed());
        if (!backlogPanel.isVisible()) {
            content.removeClassName("plan-content-side");
            return;
        }
        boolean side = isInPlanning();
        boolean open = side || backlogOpen;
        content.setClassName("plan-content-side", side);
        backlogGrid.setVisible(open);
        backlogToggle.setIcon((side ? VaadinIcon.CUBE : open ? VaadinIcon.ANGLE_DOWN : VaadinIcon.ANGLE_RIGHT).create());
        backlogToggle.getElement().setAttribute("aria-expanded", String.valueOf(open));
        long count = backlogSprint.getTasks().stream().filter(PlanCheck::isWork).count();
        if (side) {
            backlogHint.setText((count == 0 ? "No tasks" : count == 1 ? "1 task" : count + " tasks") + " without a sprint. "
                    + (count == 0 ? "Drag a task here to take it out of the plan." : "Drag a task into the plan, or press plus."));
        } else {
            backlogHint.setText("Tasks without a sprint. Drag a task here to take it out of " + sprint.getName() + ".");
        }
    }

    /**
     * Removes broken relations when tasks are moved between sprints.
     * <p>
     * When a task is moved from one sprint to another, any predecessor/successor relationships
     * that now span across sprints need to be removed to maintain data integrity.
     * <p>
     * This method handles two cases:
     * <ol>
     *     <li>Predecessors of moved tasks that reference tasks remaining in the source sprint</li>
     *     <li>Tasks in the source sprint that have moved tasks as predecessors</li>
     * </ol>
     *
     * @param movedTasks    List of tasks being moved (includes the main task and any child tasks)
     * @param sourceSprint  The sprint the tasks are being moved from
     * @param targetSprint  The sprint the tasks are being moved to
     * @param modifiedTasks Set to collect tasks that were modified (for batch saving)
     */
    private void removeBrokenRelations(List<Task> movedTasks, Sprint sourceSprint, Sprint targetSprint, java.util.Set<Task> modifiedTasks) {
        // Create a set of moved task IDs for quick lookup
        java.util.Set<UUID> movedTaskIds = movedTasks.stream()
                .map(Task::getId)
                .collect(java.util.stream.Collectors.toSet());

        // 1. Remove predecessors of moved tasks that reference tasks in the source sprint
        for (Task movedTask : movedTasks) {
            List<Relation> predecessors = movedTask.getPredecessors();
            if (predecessors != null && !predecessors.isEmpty()) {
                List<Relation> relationsToRemove = new ArrayList<>();
                for (Relation relation : predecessors) {
                    UUID predecessorTaskId = relation.getPredecessorId();
                    // If the predecessor is NOT in the moved tasks list, it's staying in source sprint
                    // So this relation becomes broken
                    if (!movedTaskIds.contains(predecessorTaskId)) {
                        Task predecessorTask = sourceSprint.getTaskById(predecessorTaskId);
                        if (predecessorTask != null) {
                            relationsToRemove.add(relation);
                            log.info("Removing broken relation: {} had predecessor {} which stays in sprint '{}'",
                                    movedTask.getKey(), predecessorTask.getKey(), sourceSprint.getName());
                        }
                    }
                }
                if (!relationsToRemove.isEmpty()) {
                    predecessors.removeAll(relationsToRemove);
                    modifiedTasks.add(movedTask);
                }
            }
        }

        // 2. Remove relations from tasks in source sprint that have moved tasks as predecessors
        for (Task sourceTask : sourceSprint.getTasks()) {
            // Skip tasks that are being moved
            if (movedTaskIds.contains(sourceTask.getId())) {
                continue;
            }

            List<Relation> predecessors = sourceTask.getPredecessors();
            if (predecessors != null && !predecessors.isEmpty()) {
                List<Relation> relationsToRemove = new ArrayList<>();
                for (Relation relation : predecessors) {
                    UUID predecessorTaskId = relation.getPredecessorId();
                    // If the predecessor is in the moved tasks, this relation becomes broken
                    if (movedTaskIds.contains(predecessorTaskId)) {
                        relationsToRemove.add(relation);
                        Task movedPredecessor = movedTasks.stream()
                                .filter(t -> t.getId().equals(predecessorTaskId))
                                .findFirst()
                                .orElse(null);
                        log.info("Removing broken relation: {} in sprint '{}' had predecessor {} which moved to sprint '{}'",
                                sourceTask.getKey(), sourceSprint.getName(),
                                movedPredecessor != null ? movedPredecessor.getKey() : predecessorTaskId,
                                targetSprint.getName());
                    }
                }
                if (!relationsToRemove.isEmpty()) {
                    predecessors.removeAll(relationsToRemove);
                    // Mark task as modified for batch saving
                    modifiedTasks.add(sourceTask);
                }
            }
        }
    }

    /**
     * Save all modified tasks to backend from both sprint grid and backlog grid
     */
    private void saveAllChangesAndRefresh() {
        // Collect modified tasks from both grids
        java.util.Set<Task> allModifiedTasks = new java.util.HashSet<>();
        allModifiedTasks.addAll(grid.getModifiedTasks());
        allModifiedTasks.addAll(backlogGrid.getModifiedTasks());
        java.util.Set<Task> newTasks = new java.util.HashSet<>();
        newTasks.addAll(grid.getNewTasks());
        newTasks.addAll(backlogGrid.getNewTasks());

        if (allModifiedTasks.isEmpty() && newTasks.isEmpty()) {
            exitEditMode();
            return;
        }

        log.info("Saving {} new tasks and {} modified tasks", newTasks.size(), allModifiedTasks.size());

        PlanningOperationContext.begin();
        try {
            // The server numbers the tasks in the order of this loop
            for (Task task : newTasks.stream().sorted(java.util.Comparator.comparingInt(Task::getOrderId)).toList()) {
                taskApi.persist(task);
            }
            allModifiedTasks.removeAll(newTasks);
            for (Task task : allModifiedTasks.stream().sorted(java.util.Comparator.comparingInt(Task::getOrderId)).toList()) {
                if (task.getTaskMode() == de.bushnaq.abdalla.kassandra.dto.TaskMode.AUTO_SCHEDULED)
                    task.setStart(null); // Reset start date to force recalculation
                taskApi.update(task);
            }
            saveDates();
        } finally {
            PlanningOperationContext.clear();
        }

        // Clear modified tasks from both grids and reload data
        grid.getModifiedTasks().clear();
        backlogGrid.getModifiedTasks().clear();
        grid.getNewTasks().clear();
        backlogGrid.getNewTasks().clear();
        loadData();
        refreshGrid();
        exitEditMode();
        findMainLayout().ifPresent(MainLayout::refreshUndoRedoToolbar);
    }

    /**
     * Opens or closes all stories in both tables.
     */
    private void toggleStoryExpansion() {
        expandAllStories = !expandAllStories;
        expandButton.setText(expandAllStories ? "Close all stories" : "Open all stories");
        List.of(grid, backlogGrid).forEach(table -> {
            table.setExpandInitially(expandAllStories);
            table.forceExpandCollapseAll(expandAllStories);
        });
        updateAgentContext();
    }

    /**
     * Shows the path and the tabs of the sprint, and offers undo for its product.
     */
    private void updateMainLayout() {
        Feature feature = featureApi.getById(sprint.getFeatureId());
        Version version = versionApi.getById(feature.getVersionId());
        Product product = productApi.getById(version.getProductId());
        findMainLayout().ifPresent(mainLayout -> {
            mainLayout.setCurrentSprint(isBacklog(sprint) ? null : sprint.getId());
            mainLayout.setActiveProductId(product.getId());
            if (isBacklog(sprint)) {
                mainLayout.getBreadcrumbs().clear();
                mainLayout.getBreadcrumbs().addItem("Backlog", SprintPlan.class);
            } else {
                mainLayout.showSprintPath(product, version, feature, sprint, "Plan", SprintPlan.class,
                        Map.of(SPRINT_PARAMETER, sprint.getId().toString()));
            }
        });
    }

    /**
     * Writes the sprint and the filters into the address, so that a link shows the same result.
     */
    private void updateAddress() {
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put(SPRINT_PARAMETER, sprintId.toString());
        parameters.putAll(filter.toParameters());
        FilterBar.updateAddress(ROUTE, parameters);
    }
}
