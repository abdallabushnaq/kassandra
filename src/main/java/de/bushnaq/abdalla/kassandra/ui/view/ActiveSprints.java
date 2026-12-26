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

import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.ComboBoxVariant;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.*;
import com.vaadin.flow.theme.lumo.LumoUtility;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.rest.api.*;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.FilterBar;
import de.bushnaq.abdalla.kassandra.ui.component.FilterablePage;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.MergedScrumBoard;
import de.bushnaq.abdalla.kassandra.ui.component.PageFilter;
import de.bushnaq.abdalla.kassandra.ui.component.SmartHeader;
import de.bushnaq.abdalla.util.GanttErrorHandler;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;
import de.bushnaq.abdalla.kassandra.service.insights.SprintPlan;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.time.LocalDateTime;

@Route(value = "active-sprints", layout = MainLayout.class)
@PageTitle("Active Sprints")
@PermitAll
@RolesAllowed({"USER", "ADMIN"})
@Slf4j
public class ActiveSprints extends Main implements AfterNavigationObserver, FilterablePage {
    /**
     * Identifier of the merged task board below the chart.
     */
    public static final String                      BOARD_ID                            = "active-sprints-board";
    /** Name of the grouping in the address. */
    public static final String                      GROUP_BY_PARAMETER                  = "groupBy";
    /**
     * Identifier of the page help button.
     */
    public static final String                      HELP_BUTTON_ID                      = "active-sprints-help-button";
    public static final String                      ID_GROUPING_MODE_SELECTOR           = "grouping-mode-selector";
    public static final String                      MENU_ITEM_ID                        = MainLayout.ID_TAB_BASE + "active-sprints";
    //    public static final String                      ACTIVE_SPRINTS_PAGE_TITLE_ID = "active-sprints-title";
    public static final String                      ROUTE                               = "active-sprints";
    /** Name of the sprint filter in the address. */
    public static final String                      SPRINTS_PARAMETER                   = "sprints";
    /** Name of the filter for people in the address. */
    public static final String                      USERS_PARAMETER                     = "users";
    private             List<Sprint>                allSprints                          = new ArrayList<>();
    private final       VerticalLayout              contentLayout;
    private final       Scroller                    contentScroller;
    //    private final       DateTimeFormatter           dateFormatter      = DateTimeFormatter.ofPattern("MMM dd, yyyy");
    private final       FeatureApi                  featureApi;
    private final       Map<UUID, Feature>          featureMap                          = new HashMap<>();
    private final       PageFilter<Task>            filter                              = new PageFilter<>("task", "tasks", this::getSearchText);
    private final       FilterBar<Task>             filterBar;
    private             ComboBox<GroupingMode>      groupingModeSelector;
    private final       SmartHeader                 headerLayout;
    private             MergedScrumBoard            mergedBoard;
    private final       ProductApi                  productApi;
    /** Address of the last navigation, read when the data is loaded. Null when it was already read. */
    private             Map<String, List<String>>   requestedParameters;
    /** Groups of the board that the user has closed. */
    private final       Set<UUID>                   closedGroups                        = new HashSet<>();
    /** First and last day of the sprint, next to its name. */
    private final       Span                        sprintDates                         = new Span();
    /** The sprints for which the board is shown. */
    private             List<UUID>                  shownSprintIds;
    private final       SprintApi                   sprintApi;
    private final       TaskApi                     taskApi;
    private final       UserApi                     userApi;
    private final       Map<UUID, User>             userMap                             = new HashMap<>();
    private             List<User>                  users                               = new ArrayList<>();
    private final       VersionApi                  versionApi;
    private final       WorklogApi                  worklogApi;

    /**
     * Creates the Active Sprints board.
     *
     * @param featureApi API for loading sprint features
     * @param sprintApi  API for loading active sprints
     * @param taskApi    API for loading and updating tasks
     * @param userApi    API for loading users
     * @param worklogApi API for loading and recording worklogs
     * @param versionApi API for loading versions
     * @param productApi API for loading products
     */
    public ActiveSprints(FeatureApi featureApi, SprintApi sprintApi, TaskApi taskApi, UserApi userApi, WorklogApi worklogApi,
                         VersionApi versionApi, ProductApi productApi) {
        this.featureApi = featureApi;
        this.sprintApi  = sprintApi;
        this.taskApi    = taskApi;
        this.userApi    = userApi;
        this.worklogApi = worklogApi;
        this.versionApi = versionApi;
        this.productApi = productApi;

        try {
            setWidthFull();
            setHeightFull();
            getStyle()
                    .set("background-color", "transparent")
                    .set("overflow", "hidden")
                    .set("min-height", "0");

            addClassNames("board-page", LumoUtility.BoxSizing.BORDER, LumoUtility.Display.FLEX, LumoUtility.FlexDirection.COLUMN);

            filter.addChoice(SPRINTS_PARAMETER, "Sprints", task -> String.valueOf(task.getSprintId()));
            filter.addChoice(USERS_PARAMETER, "People", task -> task.getResourceId() == null ? null : task.getResourceId().toString());
            filterBar = new FilterBar<>(filter);
            filterBar.setOnChange(this::showFilteredTasks);

            // Create header
            headerLayout = createHeader();

            // Create content layout for scrum boards
            contentLayout = new VerticalLayout();
            contentLayout.setWidthFull();
            contentLayout.setPadding(false);
            contentLayout.setSpacing(false);
            contentLayout.addClassNames("board-page-content", LumoUtility.Gap.LARGE);
            contentLayout.getStyle().set("min-height", "0");

            contentScroller = new Scroller(contentLayout);
            contentScroller.setScrollDirection(Scroller.ScrollDirection.VERTICAL);
            contentScroller.setWidthFull();
            contentScroller.setHeightFull();
            contentScroller.getStyle().set("min-height", "0");

            add(headerLayout, contentScroller);

        } catch (Exception e) {
            log.error("Error initializing ActiveSprints", e);
            throw e;
        }
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        Map<String, List<String>> parameters = event.getLocation().getQueryParameters().getParameters();
        if (parameters.isEmpty() && shownSprintIds != null) {
            // The page was opened again from the menu: it keeps its filters
            updateAddress();
            return;
        }
        requestedParameters = parameters;
        loadData();
        filterBar.applyAiFromLink(parameters);
    }

    /**
     * Apply filters to the displayed sprints and tasks
     */
    private void showSprints() {
        updateAgentContext();
        try {
            contentLayout.removeAll();
            mergedBoard    = null;
            shownSprintIds = getSelectedSprints().stream().map(Sprint::getId).toList();

            if (allSprints.isEmpty()) {
                Div emptyMessage = new Div();
                emptyMessage.setText("No sprint is running. A sprint appears here when it is started.");
                emptyMessage.getStyle()
                        .set("padding", "var(--lumo-space-l)")
                        .set("text-align", "center")
                        .set("color", "var(--lumo-secondary-text-color)");
                contentLayout.add(emptyMessage);
                return;
            }

            if (getSelectedSprints().size() == 1) {
                markCriticalTasks(getSelectedSprints().getFirst());
            }
            showBoard();

        } catch (Exception e) {
            log.error("Error applying filters", e);
            Div errorMessage = new Div();
            errorMessage.setText("Error applying filters: " + e.getMessage());
            errorMessage.getStyle()
                    .set("padding", "var(--lumo-space-l)")
                    .set("color", "var(--lumo-error-text-color)");
            contentLayout.add(errorMessage);
        }
    }

    private void updateAgentContext() {
        List<Sprint> selectedSprints = getSelectedSprints();
        String sprints = selectedSprints.isEmpty()
                ? "all active sprints"
                : selectedSprints.stream().map(sprint -> sprint.getName() + " (sprintId=" + sprint.getId() + ")")
                        .sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", "));
        String context = "The user is viewing Active Sprints grouped by " + groupingModeSelector.getValue().getDisplayName()
                + ". The visible sprints are " + sprints + ".";
        String filters = filterBar.describeForAgent();
        if (filters != null) {
            context += " " + filters;
        }
        String viewContext = context;
        MainLayout.findParent(this)
                .filter(MainLayout.class::isInstance)
                .map(MainLayout.class::cast)
                .ifPresent(mainLayout -> mainLayout.setViewContext(viewContext));
    }

    /**
     * Creates the header with the filters and the grouping
     */
    private SmartHeader createHeader() {
        SmartHeader header = new SmartHeader("Active Sprints", null, null);
        sprintDates.addClassName("sprint-overview-dates");
        header.setSummary(sprintDates);
        header.setId("page-header");

        groupingModeSelector = new ComboBox<>();
        groupingModeSelector.addThemeVariants(ComboBoxVariant.LUMO_SMALL);
        groupingModeSelector.setId(ID_GROUPING_MODE_SELECTOR);
        groupingModeSelector.setAriaLabel("Group by");
        groupingModeSelector.setPrefixComponent(new Span("Group by"));
        groupingModeSelector.setItems(GroupingMode.values());
        groupingModeSelector.setItemLabelGenerator(GroupingMode::getDisplayName);
        groupingModeSelector.setValue(GroupingMode.FEATURES); // Default to Features mode
        groupingModeSelector.setWidth("210px");
        groupingModeSelector.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                updateAddress();
                updateAgentContext();
                showBoard();
            }
        });

        header.setSearch(filterBar);
        header.addActions(groupingModeSelector);

        HelpDrawer helpDrawer = new HelpDrawer("Active Sprints", "help/active-sprints.md", true);
        header.setHelpButton(helpDrawer.createToggleButton(HELP_BUTTON_ID));
        add(helpDrawer);
        return header;
    }

    @Override
    public FilterBar<?> getFilterBar() {
        return filterBar;
    }

    /**
     * Collects the words by which a task is found. The task is also found by its story and its feature.
     */
    private String getSearchText(Task task) {
        Task    story   = task.getParentTask();
        Sprint  sprint  = task.getSprint();
        Feature feature = sprint == null ? null : featureMap.get(sprint.getFeatureId());
        User    person  = task.getResourceId() == null ? null : userMap.get(task.getResourceId());
        return Stream.of(task.getKey(), task.getName(), task.getNotes(), story == null ? null : story.getKey(),
                        story == null ? null : story.getName(), feature == null ? null : feature.getName(),
                        person == null ? null : person.getName())
                .filter(Objects::nonNull).collect(Collectors.joining(" "));
    }

    /**
     * The board also works for a sprint that cannot be planned yet.
     */
    private static void markCriticalTasks(Sprint sprint) {
        try {
            SprintPlan.markCriticalTasks(sprint, ParameterOptions.getLocalNow());
        } catch (Exception e) {
            log.warn("Cannot calculate the critical path of sprint {}", sprint.getName(), e);
        }
    }

    private List<Sprint> getRunningSprints() {
        return allSprints.stream().filter(sprint -> sprint.getStatus() == Status.STARTED).toList();
    }

    /**
     * A sprint that is not running is only shown when it is chosen.
     */
    private List<Sprint> getShownSprints() {
        List<Sprint> selectedSprints = getSelectedSprints();
        return selectedSprints.isEmpty() ? getRunningSprints() : selectedSprints;
    }

    private List<Sprint> getSelectedSprints() {
        Set<String> ids = filter.getSelected(SPRINTS_PARAMETER);
        return allSprints.stream().filter(sprint -> ids.contains(sprint.getId().toString())).toList();
    }

    /**
     * Shows the board with the filtered tasks.
     */
    private void showBoard() {
        if (allSprints.isEmpty()) {
            return;
        }
        List<Sprint> sprints  = getShownSprints();
        List<Task>   allTasks = sprints.stream().flatMap(sprint -> sprint.getTasks().stream()).toList();
        MergedScrumBoard newBoard = new MergedScrumBoard(sprints, allTasks, taskApi, userMap, filter, groupingModeSelector.getValue(),
                featureMap, worklogApi, closedGroups, this::refreshAfterPlanningChange);
        newBoard.setId(BOARD_ID);
        if (mergedBoard == null) {
            contentLayout.add(newBoard);
        } else {
            contentLayout.replace(mergedBoard, newBoard);
        }
        mergedBoard = newBoard;
    }

    /**
     * Shows the result after the user has changed a filter. The title only changes with the sprints.
     */
    private void showFilteredTasks() {
        updateAddress();
        if (getSelectedSprints().stream().map(Sprint::getId).toList().equals(shownSprintIds)) {
            updateAgentContext();
            showBoard();
        } else {
            updateEntries();
            filterBar.refresh();
            showSprints();
            updateHeaderForSelection();
            updateUndoRedoProductScope();
        }
    }

    /**
     * Loads the sprints with their tasks and shows the board
     */
    private void loadData() {
        try {
            // Load all users
            users = userApi.getAll();
            userMap.clear();
            for (User user : users) {
                userMap.put(user.getId(), user);
            }

            // Load all features and cache them
            List<Feature> allFeatures = featureApi.getAll();
            featureMap.clear();
            for (Feature feature : allFeatures) {
                featureMap.put(feature.getId(), feature);
            }

            // The running sprints, and those that the address or the filter names
            Set<String> chosen = new HashSet<>(requestedParameters == null ? filter.getSelected(SPRINTS_PARAMETER)
                    : requestedParameters.getOrDefault(SPRINTS_PARAMETER, List.of()));
            List<Sprint> allSprintsFromApi = sprintApi.getAll();
            allSprints = allSprintsFromApi.stream()
                    .filter(sprint -> sprint.getStatus() == Status.STARTED || chosen.contains(sprint.getId().toString()))
                    .collect(Collectors.toList());

            // Load tasks and worklogs for each sprint and initialize
            for (Sprint sprint : allSprints) {
                List<Task>    tasks    = taskApi.getAll(sprint.getId());
                List<Worklog> worklogs = worklogApi.getAll(sprint.getId());

                // Initialize sprint with all transient fields
                sprint.initialize();
                sprint.initUserMap(users);
                sprint.initTaskMap(tasks, worklogs);
                sprint.recalculate(ParameterOptions.getLocalNow());
            }

            filter.setOptions(SPRINTS_PARAMETER, allSprints.stream()
                    .map(sprint -> new PageFilter.Option(sprint.getId().toString(), sprint.getName())).toList());
            filter.setOptions(USERS_PARAMETER, users.stream().sorted(Comparator.comparing(User::getName, String.CASE_INSENSITIVE_ORDER))
                    .map(user -> new PageFilter.Option(user.getId().toString(), user.getName())).toList());
            readRequestedParameters();
            updateEntries();
            filterBar.refresh();
            showSprints();

            updateHeaderForSelection();
            updateUndoRedoProductScope();

        } catch (Exception e) {
            log.error("Error loading active sprint data", e);
            contentLayout.removeAll();
            Div errorMessage = new Div();
            errorMessage.setText("Error loading active sprints: " + e.getMessage());
            errorMessage.getStyle()
                    .set("padding", "var(--lumo-space-l)")
                    .set("color", "var(--lumo-error-text-color)");
            contentLayout.add(errorMessage);
        }
    }

    /**
     * Sets the filters from the address, once after each navigation.
     */
    private void readRequestedParameters() {
        if (requestedParameters == null) {
            return;
        }
        filter.clear();
        filter.readParameters(requestedParameters);
        if (requestedParameters.isEmpty() && !allSprints.isEmpty()) {
            // First visit: start with one sprint. An address without sprints shows all of them.
            filter.setSelected(SPRINTS_PARAMETER, List.of(allSprints.getFirst().getId().toString()));
        }
        // One sprint has one feature, so its stories say more
        GroupingMode usual = getSelectedSprints().size() == 1 ? GroupingMode.STORIES : GroupingMode.FEATURES;
        List<String> groupBy = requestedParameters.get(GROUP_BY_PARAMETER);
        groupingModeSelector.setValue(Arrays.stream(GroupingMode.values())
                .filter(mode -> groupBy != null && groupBy.contains(mode.name())).findFirst().orElse(usual));
        requestedParameters = null;
    }

    private void refreshAfterPlanningChange() {
        loadData();
        refreshUndoRedoToolbar();
    }

    private void refreshUndoRedoToolbar() {
        MainLayout.findParent(this)
                .filter(MainLayout.class::isInstance)
                .map(MainLayout.class::cast)
                .ifPresent(MainLayout::refreshUndoRedoToolbar);
    }

    /**
     * One sprint shows its name, its dates and its tabs. Several sprints are a tab of the page for all sprints.
     */
    private void updateHeaderForSelection() {
        List<Sprint>  selectedSprints = getSelectedSprints();
        Sprint        sprint          = selectedSprints.size() == 1 ? selectedSprints.getFirst() : null;
        LocalDateTime now             = ParameterOptions.getLocalNow();
        headerLayout.setTitle(sprint == null ? "Active Sprints" : sprint.getName());
        sprintDates.setText(sprint == null || sprint.getStart() == null || sprint.getEnd() == null ? ""
                : SprintKeyNumbers.formatDay(sprint.getStart(), now) + " to " + SprintKeyNumbers.formatDay(sprint.getEnd(), now));
        MainLayout.findParent(this).filter(MainLayout.class::isInstance).map(MainLayout.class::cast).ifPresent(mainLayout -> {
            mainLayout.setCurrentSprint(sprint == null ? null : sprint.getId());
            Feature feature = sprint == null ? null : featureMap.get(sprint.getFeatureId());
            if (feature == null) {
                mainLayout.getBreadcrumbs().clear();
                mainLayout.getBreadcrumbs().addItem("Active Sprints", ActiveSprints.class);
            } else {
                Version version = versionApi.getById(feature.getVersionId());
                mainLayout.showSprintPath(productApi.getById(version.getProductId()), version, feature, sprint, "Board",
                        ActiveSprints.class, Map.of(SPRINTS_PARAMETER, sprint.getId().toString()));
            }
        });
    }

    /**
     * The filter counts the tasks of the shown sprints. The board only shows tasks that belong to a story.
     */
    private void updateEntries() {
        filter.setEntries(getShownSprints().stream().flatMap(sprint -> sprint.getTasks().stream())
                .filter(task -> task.getParentTask() != null && task.getParentTask().isStory()).toList());
    }

    private void updateUndoRedoProductScope() {
        Set<UUID> productIds = getShownSprints().stream()
                .map(Sprint::getFeatureId)
                .map(featureMap::get)
                .filter(Objects::nonNull)
                .map(Feature::getVersionId)
                .map(versionApi::getById)
                .map(Version::getProductId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        MainLayout.findParent(this)
                .filter(MainLayout.class::isInstance)
                .map(MainLayout.class::cast)
                .ifPresent(mainLayout -> mainLayout.setActiveProductIds(productIds));
    }

    /**
     * Writes the filters into the address, so that a link shows the same result.
     */
    private void updateAddress() {
        Map<String, String> parameters = filter.toParameters();
        parameters.putIfAbsent(SPRINTS_PARAMETER, ""); // tells "all sprints" from the first visit
        parameters.put(GROUP_BY_PARAMETER, groupingModeSelector.getValue().name());
        FilterBar.updateAddress(ROUTE, parameters);
    }
}
