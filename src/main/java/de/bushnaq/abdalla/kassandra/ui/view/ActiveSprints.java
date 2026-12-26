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
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.ComboBoxVariant;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.*;
import com.vaadin.flow.shared.Registration;
import com.vaadin.flow.theme.lumo.Lumo;
import com.vaadin.flow.theme.lumo.LumoUtility;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.report.gantt.GanttUtil;
import de.bushnaq.abdalla.kassandra.rest.api.*;
import de.bushnaq.abdalla.kassandra.rest.dto.gantt.GanttBurndownChartDto;
import de.bushnaq.abdalla.kassandra.service.GanttBurndownChartService;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.FilterBar;
import de.bushnaq.abdalla.kassandra.ui.component.FilterablePage;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.MergedScrumBoard;
import de.bushnaq.abdalla.kassandra.ui.component.PageFilter;
import de.bushnaq.abdalla.kassandra.ui.component.SmartHeader;
import de.bushnaq.abdalla.kassandra.ui.component.ThemeChangedEvent;
import de.bushnaq.abdalla.util.GanttErrorHandler;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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
    /**
     * Identifier of the Active Sprints Gantt/burndown chart container.
     */
    public static final String                      GANTT_BURNDOWN_CONTAINER_ID         = "active-sprints-gantt-burndown-container";
    /** Name of the grouping in the address. */
    public static final String                      GROUP_BY_PARAMETER                  = "groupBy";
    /**
     * Identifier of the page help button.
     */
    public static final String                      HELP_BUTTON_ID                      = "active-sprints-help-button";
    public static final String                      ID_GROUPING_MODE_SELECTOR           = "grouping-mode-selector";
    public static final String                      MENU_ITEM_ID                        = MainLayout.ID_TAB_BASE + "active-sprints";
    /**
     * Identifier of the control that opens the Active Sprints chart in a separate browser window.
     */
    public static final String                      OPEN_GANTT_BURNDOWN_CHART_BUTTON_ID = "open-active-sprints-gantt-burndown-chart-button";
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
    private             Div                         ganttBurndownChartContainer;
    @Autowired
    private             GanttBurndownChartService   ganttBurndownChartService;
    private final       GanttErrorHandler           ganttErrorHandler                   = new GanttErrorHandler();
    private             ComboBox<GroupingMode>      groupingModeSelector;
    /**
     * Avatar image shown in the header when exactly one sprint is selected.
     */
    private             Image                       headerAvatar;
    private final       HorizontalLayout            headerLayout;
    private final       JsonMapper                  jsonMapper;
    private             MergedScrumBoard            mergedBoard;
    /**
     * Page title component updated to reflect the current sprint selection.
     */
    private             H2                          pageTitle;
    /** Address of the last navigation, read when the data is loaded. Null when it was already read. */
    private             Map<String, List<String>>   requestedParameters;
    /** The sprints for which the chart and the board are shown. */
    private             List<UUID>                  shownSprintIds;
    private final       SprintApi                   sprintApi;
    private final       TaskApi                     taskApi;
    private             Registration                themeChangedRegistration;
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
     * @param jsonMapper mapper used to serialize the chart DTO for the browser
     */
    public ActiveSprints(FeatureApi featureApi, SprintApi sprintApi, TaskApi taskApi, UserApi userApi, WorklogApi worklogApi,
                         VersionApi versionApi, JsonMapper jsonMapper) {
        this.featureApi = featureApi;
        this.sprintApi  = sprintApi;
        this.taskApi    = taskApi;
        this.userApi    = userApi;
        this.worklogApi = worklogApi;
        this.versionApi = versionApi;
        this.jsonMapper = jsonMapper;

        try {
            setWidthFull();
            setHeightFull();
            getStyle()
                    .set("background-color", "transparent")
                    .set("overflow", "hidden")
                    .set("min-height", "0");

            addClassNames(LumoUtility.BoxSizing.BORDER, LumoUtility.Display.FLEX, LumoUtility.FlexDirection.COLUMN);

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
            contentLayout.addClassName(LumoUtility.Gap.LARGE);
            contentLayout.getStyle().set("min-height", "0");

            contentScroller = new Scroller(contentLayout);
            contentScroller.setScrollDirection(Scroller.ScrollDirection.VERTICAL);
            contentScroller.setWidthFull();
            contentScroller.setHeightFull();
            contentScroller.getStyle().set("min-height", "0");

            add(headerLayout, contentScroller);

            this.getStyle().set("padding-left", "var(--lumo-space-xs)");
            this.getStyle().set("padding-right", "var(--lumo-space-xs)");

        } catch (Exception e) {
            log.error("Error initializing ActiveSprints", e);
            throw e;
        }
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        // Update breadcrumbs
        MainLayout.findParent(this)
                .ifPresent(component -> {
                    if (component instanceof MainLayout mainLayout) {
                        mainLayout.getBreadcrumbs().clear();
                        mainLayout.getBreadcrumbs().addItem("Active Sprints", ActiveSprints.class);
                    }
                });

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
                clearDetachedChart();
                Div emptyMessage = new Div();
                emptyMessage.setText("No active sprints found. Sprints must have status 'STARTED' to appear here.");
                emptyMessage.getStyle()
                        .set("padding", "var(--lumo-space-l)")
                        .set("text-align", "center")
                        .set("color", "var(--lumo-secondary-text-color)");
                contentLayout.add(emptyMessage);
                return;
            }

            createGanttBurndownChart();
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

    private void clearDetachedChart() {
        getUI().ifPresent(ui -> ui.getPage().executeJs("window.clearKassandraChart && window.clearKassandraChart();"));
    }

    private void createGanttBurndownChart() {
        List<Sprint> selectedSprints = getSelectedSprints();
        if (selectedSprints.size() != 1) {
            Div message = new Div();
            message.setText("Choose exactly one sprint in the filter to see its Gantt and burndown chart.");
            message.getStyle()
                    .set("padding", "var(--lumo-space-m)")
                    .set("color", "var(--lumo-secondary-text-color)");
            contentLayout.add(message);
            clearDetachedChart();
            return;
        }

        Sprint selectedSprint = selectedSprints.getFirst();
        if (selectedSprint.getStart() == null || selectedSprint.getEnd() == null) {
            Div message = new Div();
            message.setText("The selected sprint needs start and end dates before its chart can be displayed.");
            message.getStyle()
                    .set("padding", "var(--lumo-space-m)")
                    .set("color", "var(--lumo-secondary-text-color)");
            contentLayout.add(message);
            clearDetachedChart();
            return;
        }

        Button openGanttBurndownChartButton = new Button("Open chart in new window", VaadinIcon.EXTERNAL_LINK.create());
        openGanttBurndownChartButton.setId(OPEN_GANTT_BURNDOWN_CHART_BUTTON_ID);
        openGanttBurndownChartButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        openGanttBurndownChartButton.setTooltipText("Open the Gantt and burndown chart in a separate browser window");
        openGanttBurndownChartButton.getElement().executeJs(
                "this.addEventListener('click', () => window.detachKassandraChart($0));",
                GANTT_BURNDOWN_CONTAINER_ID);

        HorizontalLayout chartActionLayout = new HorizontalLayout(openGanttBurndownChartButton);
        chartActionLayout.setPadding(false);
        chartActionLayout.setSpacing(false);
        chartActionLayout.setWidthFull();
        chartActionLayout.setJustifyContentMode(FlexComponent.JustifyContentMode.START);

        ganttBurndownChartContainer = new Div();
        ganttBurndownChartContainer.setId(GANTT_BURNDOWN_CONTAINER_ID);
        ganttBurndownChartContainer.getStyle()
                .set("width", "100%")
                .set("overflow-x", "hidden")
                .set("height", "100%")
                .set("margin-top", "var(--lumo-space-xs)");
        contentLayout.add(chartActionLayout, ganttBurndownChartContainer);
        refreshGanttBurndownChart(selectedSprint);
    }

    /**
     * Creates the header with the filters and the grouping
     */
    private SmartHeader createHeader() {
        headerAvatar = new Image();
        headerAvatar.setVisible(false);
        SmartHeader header = new SmartHeader("Active Sprints", null, headerAvatar);
        header.setFallbackIcon(VaadinIcon.CALENDAR);
        header.setId("page-header");
        pageTitle = header.getPageTitle();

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

    private List<Sprint> getSelectedSprints() {
        Set<String> ids = filter.getSelected(SPRINTS_PARAMETER);
        return allSprints.stream().filter(sprint -> ids.contains(sprint.getId().toString())).toList();
    }

    /**
     * Shows the board with the filtered tasks, below the chart.
     */
    private void showBoard() {
        if (allSprints.isEmpty()) {
            return;
        }
        List<Sprint> selectedSprints = getSelectedSprints();
        List<Sprint> sprints         = selectedSprints.isEmpty() ? allSprints : selectedSprints;
        List<Task>   allTasks        = sprints.stream().flatMap(sprint -> sprint.getTasks().stream()).toList();
        MergedScrumBoard newBoard = new MergedScrumBoard(sprints, allTasks, taskApi, userMap, filter, groupingModeSelector.getValue(),
                featureMap, worklogApi, this::refreshAfterPlanningChange);
        newBoard.setId(BOARD_ID);
        if (mergedBoard == null) {
            contentLayout.add(newBoard);
        } else {
            contentLayout.replace(mergedBoard, newBoard);
        }
        mergedBoard = newBoard;
    }

    /**
     * Shows the result after the user has changed a filter. The chart only changes with the sprints.
     */
    private void showFilteredTasks() {
        updateAddress();
        if (getSelectedSprints().stream().map(Sprint::getId).toList().equals(shownSprintIds)) {
            updateAgentContext();
            showBoard();
        } else {
            showSprints();
            updateHeaderForSelection();
            updateUndoRedoProductScope();
        }
    }

    /**
     * Load all active sprints and create a scrum board for each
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

            // Load all sprints and filter only STARTED sprints
            List<Sprint> allSprintsFromApi = sprintApi.getAll();
            allSprints = allSprintsFromApi.stream()
                    .filter(sprint -> sprint.getStatus() == Status.STARTED)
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
            // The board shows the tasks of the stories
            filter.setEntries(allSprints.stream().flatMap(sprint -> sprint.getTasks().stream())
                    .filter(task -> task.getParentTask() != null && task.getParentTask().isStory()).toList());
            readRequestedParameters();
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
        List<String> groupBy = requestedParameters.get(GROUP_BY_PARAMETER);
        groupingModeSelector.setValue(Arrays.stream(GroupingMode.values())
                .filter(mode -> groupBy != null && groupBy.contains(mode.name())).findFirst().orElse(GroupingMode.FEATURES));
        requestedParameters = null;
    }

    /**
     * Refreshes the header image when the active UI theme changes.
     *
     * @param attachEvent the attach event
     */
    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        themeChangedRegistration = ComponentUtil.addListener(attachEvent.getUI(), ThemeChangedEvent.class, e -> {
            updateHeaderForSelection();
            if (getSelectedSprints().size() == 1 && ganttBurndownChartContainer != null) {
                refreshGanttBurndownChart(getSelectedSprints().getFirst());
            }
        });
    }

    /**
     * Removes the theme-change listener.
     *
     * @param detachEvent the detach event
     */
    @Override
    protected void onDetach(DetachEvent detachEvent) {
        detachEvent.getUI().getPage().executeJs(
                "window.releaseKassandraChart && window.releaseKassandraChart($0);",
                GANTT_BURNDOWN_CONTAINER_ID);
        if (themeChangedRegistration != null) {
            themeChangedRegistration.remove();
            themeChangedRegistration = null;
        }
        super.onDetach(detachEvent);
    }

    private void refreshAfterPlanningChange() {
        loadData();
        refreshUndoRedoToolbar();
    }

    private void refreshGanttBurndownChart(Sprint selectedSprint) {
        if (ganttBurndownChartContainer == null) {
            return;
        }
        getUI().ifPresent(ui -> {
            boolean isDark = ui.getElement().getThemeList().contains(Lumo.DARK);
            try {
                new GanttUtil().levelResources(ganttErrorHandler, selectedSprint, "", ParameterOptions.getLocalNow(), false);
                GanttBurndownChartDto dto  = ganttBurndownChartService.build(selectedSprint, ParameterOptions.getLocalNow(), isDark);
                String                json = jsonMapper.writeValueAsString(dto);
                ui.getPage().executeJs(
                        "import('/js/generated/burndown/gantt-burndown-bundle.js')" +
                                ".then(() => window.mountGanttBurndownChart($0, JSON.parse($1), $2));",
                        GANTT_BURNDOWN_CONTAINER_ID, json, selectedSprint.getName() + " - Gantt and burndown chart");
            } catch (Exception e) {
                log.error("Failed to build Gantt burndown chart for sprint '{}'", selectedSprint.getName(), e);
                ganttBurndownChartContainer.removeAll();
                ganttBurndownChartContainer.add(new Div("Error generating Gantt and burndown chart: " + e.getMessage()));
                clearDetachedChart();
            }
        });
    }

    private void refreshUndoRedoToolbar() {
        MainLayout.findParent(this)
                .filter(MainLayout.class::isInstance)
                .map(MainLayout.class::cast)
                .ifPresent(MainLayout::refreshUndoRedoToolbar);
    }

    /**
     * Updates the header title, avatar, and side menu to reflect the current sprint-selector state.
     * <ul>
     *   <li>Exactly one sprint selected → show that sprint's avatar and name.</li>
     *   <li>Zero or multiple sprints selected → hide avatar and show "Active Sprints".</li>
     * </ul>
     */
    private void updateHeaderForSelection() {
        if (pageTitle == null || headerAvatar == null) {
            return;
        }
        List<Sprint> selectedSprints = getSelectedSprints();
        if (selectedSprints.size() == 1) {
            Sprint single = selectedSprints.getFirst();
            pageTitle.setText(single.getName());
            boolean isDark = UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK);
            MainLayout.findParent(this)
                    .filter(MainLayout.class::isInstance)
                    .map(MainLayout.class::cast)
                    .ifPresent(mainLayout -> mainLayout.setCurrentSprint(single.getId()));
            if (single.getLightAvatarHash() != null && !single.getLightAvatarHash().isEmpty()) {
                headerAvatar.setSrc(single.getAvatarUrl(isDark));
                headerAvatar.setVisible(true);
            } else {
                headerAvatar.setVisible(false);
            }
        } else {
            pageTitle.setText("Active Sprints");
            headerAvatar.setVisible(false);
            MainLayout.findParent(this)
                    .filter(MainLayout.class::isInstance)
                    .map(MainLayout.class::cast)
                    .ifPresent(mainLayout -> mainLayout.setCurrentSprint(null));
        }
    }

    private void updateUndoRedoProductScope() {
        List<Sprint> displayedSprints = getSelectedSprints().isEmpty() ? allSprints : getSelectedSprints();
        Set<UUID> productIds = displayedSprints.stream()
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
