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

package de.bushnaq.abdalla.kassandra.ui.view;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.router.*;
import com.vaadin.flow.shared.Registration;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.AvatarService;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Version;
import de.bushnaq.abdalla.kassandra.rest.api.FeatureApi;
import de.bushnaq.abdalla.kassandra.rest.api.ProductApi;
import de.bushnaq.abdalla.kassandra.rest.api.SprintApi;
import de.bushnaq.abdalla.kassandra.rest.api.VersionApi;
import de.bushnaq.abdalla.kassandra.rest.dto.overview.SprintOverviewDto;
import de.bushnaq.abdalla.kassandra.service.SprintsOverviewService;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.MenuSection;
import de.bushnaq.abdalla.kassandra.ui.component.AbstractMainGrid;
import de.bushnaq.abdalla.kassandra.ui.component.AiRowFilter;
import de.bushnaq.abdalla.kassandra.ui.component.ChartScript;
import de.bushnaq.abdalla.kassandra.ui.component.FilterBar;
import de.bushnaq.abdalla.kassandra.ui.component.FilterablePage;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.PageFilter;
import de.bushnaq.abdalla.kassandra.ui.component.ThemeChangedEvent;
import de.bushnaq.abdalla.kassandra.ui.dialog.ConfirmDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.SprintDialog;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import de.bushnaq.abdalla.util.date.DateUtil;
import jakarta.annotation.security.PermitAll;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Sprints Overview combines the grid, filters, AI panel and dialogs
 * with a client-side virtual-canvas chart rendered by the generated frontend bundle.
 *
 * <p>Theme changes are handled by the server-side {@link ThemeChangedEvent}: when the user
 * switches themes {@link #refreshClientChart()} is called again, which rebuilds the
 * {@link SprintOverviewDto} with the new theme and
 * pushes fresh data to the browser.  The browser never fetches
 * {@code /api/overview/sprints} directly.
 */
@Route(value = "sprint-list", layout = MainLayout.class)
@PageTitle("Sprints")
@PermitAll
@Slf4j
public class SprintListView extends AbstractMainGrid<Sprint> implements AfterNavigationObserver, FilterablePage {
    public static final  String                       CREATE_SPRINT_BUTTON             = "create-sprint-button";
    /** Name of the feature filter in the address. */
    public static final  String                       FEATURES_PARAMETER               = "features";
    /**
     * Identifier of the page help button.
     */
    public static final  String                       HELP_BUTTON_ID                   = "sprint-help-button";
    /**
     * Identifier of the container hosting the sprint overview chart.
     */
    public static final  String                       OVERVIEW_CONTAINER_ID            = "sprints-overview-chart-container";
    public static final  String                       SPRINT_AI_PANEL_BUTTON           = MainLayout.ID_AI_PANEL_BUTTON;
    public static final  String                       SPRINT_GRID                      = "sprint-grid";
    public static final  String                       SPRINT_GRID_CONFIG_BUTTON_PREFIX = "sprint-grid-config-button-";
    public static final  String                       SPRINT_GRID_DELETE_BUTTON_PREFIX = "sprint-grid-delete-button-";
    public static final  String                       SPRINT_GRID_EDIT_BUTTON_PREFIX   = "sprint-grid-edit-button-";
    public static final  String                       SPRINT_GRID_NAME_PREFIX          = "sprint-grid-name-";
    public static final  String                       SPRINT_LIST_PAGE_TITLE           = "sprint-list-page-title";
    private              List<Sprint>                 allSprints                       = new ArrayList<>();
    private final        AvatarService                avatarService;
    private final        Clock                        clock;
    private final        FeatureApi                   featureApi;
    private              UUID                         featureId;
    private final        Map<UUID, Feature>           featureMap                       = new HashMap<>();
    private final        PageFilter<Sprint>           filter                           = new PageFilter<>("sprint", "sprints", this::getSearchText);
    private final        FilterBar<Sprint>            filterBar;
    /**
     * Avatar {@link Image} shown in the page header next to the title.
     * Displays the selected feature's avatar when exactly one feature is selected;
     * hidden otherwise.
     */
    private final        Image                        headerAvatar;
    private final        JsonMapper                   jsonMapper;
    /**
     * Container for the client-side chart. The JS function renders an SVG into this div.
     */
    private final        Div                          overviewChartContainer;
    /**
     * Registration for the ThemeChangedEvent listener that re-renders the overview chart.
     */
    private              Registration                 overviewThemeChangedRegistration;
    private final        ProductApi                   productApi;
    private              UUID                         productId;
    private final        Map<UUID, Product>           productMap                       = new HashMap<>();
    /** Address of the last navigation, read when the data is loaded. Null when it was already read. */
    private              Map<String, List<String>>    requestedParameters;
    private final        SprintApi                    sprintApi;
    private final        SprintsOverviewService       sprintsOverviewService;
    private final        StableDiffusionService       stableDiffusionService;
    private final        VersionApi                   versionApi;
    private              UUID                         versionId;
    private final        Map<UUID, Version>           versionMap                       = new HashMap<>();

    public SprintListView(SprintApi sprintApi, ProductApi productApi, VersionApi versionApi, FeatureApi featureApi,
                          Clock clock, AiFilterService aiFilterService, JsonMapper mapper,
                          AvatarService avatarService,
                          StableDiffusionService stableDiffusionService,
                          SprintsOverviewService sprintsOverviewService) {
        super(clock);
        this.sprintApi              = sprintApi;
        this.productApi             = productApi;
        this.versionApi             = versionApi;
        this.featureApi             = featureApi;
        this.clock                  = clock;
        this.avatarService          = avatarService;
        this.stableDiffusionService = stableDiffusionService;
        this.sprintsOverviewService = sprintsOverviewService;
        this.jsonMapper             = mapper;

        headerAvatar = new Image();
        headerAvatar.setVisible(false);

        add(createSmartHeader("Sprints", SPRINT_LIST_PAGE_TITLE, headerAvatar,
                CREATE_SPRINT_BUTTON, () -> openSprintDialog(null),
                null, null, aiFilterService, mapper, "Sprint"));

        filter.setEntries(getDataProvider().getItems());
        filter.addChoice(FEATURES_PARAMETER, "Features", sprint -> String.valueOf(sprint.getFeatureId()));
        filterBar = new FilterBar<>(filter);
        filterBar.setAiFilter(sentence -> AiRowFilter.create(aiFilterService, "Sprint", getDataProvider().getItems(), sentence));
        filterBar.setOnChange(() -> {
            updateAddress();
            showFilteredSprints();
        });
        getSmartHeader().setSearch(filterBar);

        HelpDrawer helpDrawer = new HelpDrawer("Sprints", "help/sprint-list.md", true);
        getSmartHeader().setHelpButton(helpDrawer.createToggleButton(HELP_BUTTON_ID));
        add(helpDrawer);

        // Client-side chart container – JS renders into this div.
        overviewChartContainer = new Div();
        overviewChartContainer.setId(OVERVIEW_CONTAINER_ID);
        overviewChartContainer.getStyle()
                .set("overflow-x", "auto")
                .set("flex-shrink", "0")  // Prevent flex compression so the full chart height is always shown
                .set("width", "100%")
                .set("min-height", "100px")
                .set("margin-bottom", "var(--lumo-space-xs)");
        add(overviewChartContainer);

        add(getGridPanelWrapper());
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        Location        location        = event.getLocation();
        QueryParameters queryParameters = location.getQueryParameters();
        log.info("=== afterNavigation called {} parameters", queryParameters.getParameters().size());
        // Without a feature in the address, the page shows the sprints of all features.
        productId = readId(queryParameters, "product");
        versionId = readId(queryParameters, "version");
        featureId = readId(queryParameters, "feature");
        requestedParameters = queryParameters.getParameters();

        //- update breadcrumbs
        MainLayout.findParent(this)
                .ifPresent(component -> {
                    if (component instanceof MainLayout mainLayout) {
                        mainLayout.getChatAgentPanel().setOnAiReply(this::refreshGrid);
                        mainLayout.setActiveProductId(productId);
                        mainLayout.getBreadcrumbs().clear();
                        if (productId == null || versionId == null || featureId == null) {
                            mainLayout.getBreadcrumbs().addItem("Sprints", SprintListView.class);
                            return;
                        }
                        Product product = productApi.getById(productId);
                        Version version = versionApi.getById(versionId);
                        Feature feature = featureApi.getById(featureId);
                        mainLayout.getBreadcrumbs().addItem("Products (" + product.getName() + ")", ProductListView.class);
                        {
                            Map<String, String> params = new HashMap<>();
                            params.put("product", String.valueOf(productId));
                            mainLayout.getBreadcrumbs().addItem("Versions (" + version.getName() + ")", VersionListView.class, params);
                        }
                        {
                            Map<String, String> params = new HashMap<>();
                            params.put("product", String.valueOf(productId));
                            params.put("version", String.valueOf(versionId));
                            mainLayout.getBreadcrumbs().addItem("Features (" + feature.getName() + ")", FeatureListView.class, params);
                        }
                        {
                            Map<String, String> params = new HashMap<>();
                            params.put("product", String.valueOf(productId));
                            params.put("version", String.valueOf(versionId));
                            params.put("feature", String.valueOf(featureId));
                            mainLayout.getBreadcrumbs().addItem("Sprints", SprintListView.class, params);
                        }

                    }
                });

        refreshGrid();
        filterBar.applyAiFromLink(queryParameters.getParameters());
    }

    @Override
    public FilterBar<?> getFilterBar() {
        return filterBar;
    }

    /**
     * Collects the words by which a sprint is found. A sprint is also found by its feature, version, product and status.
     */
    private String getSearchText(Sprint sprint) {
        Feature feature = featureMap.get(sprint.getFeatureId());
        return sprint.getName() + " " + (feature == null ? "" : getFeatureLabel(feature)) + " " + sprint.getStatus();
    }

    private List<Feature> getSelectedFeatures() {
        return filter.getSelected(FEATURES_PARAMETER).stream().map(id -> featureMap.get(UUID.fromString(id)))
                .filter(Objects::nonNull).toList();
    }

    /**
     * Shows only the sprints that match the filters.
     */
    private void showFilteredSprints() {
        getDataProvider().setFilter(filter.isActive() ? filter::test : null);
        updateHeaderForSelection();
        updateAgentContext();
    }

    private void confirmDelete(Sprint sprint) {
        String message = "Are you sure you want to delete sprint \"" + sprint.getName() + "\"?";
        ConfirmDialog dialog = new ConfirmDialog(
                "Confirm Delete",
                message,
                "Delete",
                () -> {
                    sprintApi.deleteById(sprint.getId());
                    refreshGrid();
                    refreshUndoRedoToolbar();
                    Notification.show("Sprint deleted", 3000, Notification.Position.BOTTOM_END);
                }
        );
        dialog.open();
    }

    @Override
    protected void initGrid(Clock clock) {
        DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG).withZone(clock.getZone()).withLocale(getLocale());

        getGrid().setId(SPRINT_GRID);

        // Add click listener to navigate to the page of the sprint with the selected sprint ID
        getGrid().addItemClickListener(event -> {
            Sprint              selectedSprint = event.getItem();
            Map<String, String> params         = new HashMap<>();
            params.put("product", String.valueOf(productId));
            params.put("version", String.valueOf(versionId));
            params.put("feature", String.valueOf(featureId));
            params.put("sprint", String.valueOf(selectedSprint.getId()));
            UI.getCurrent().navigate(
                    MenuSection.startPage(selectedSprint.getStatus()),
                    QueryParameters.simple(params)
            );
        });

        {
            Grid.Column<Sprint> keyColumn = getGrid().addColumn(Sprint::getKey);
            VaadinUtil.addSimpleHeader(keyColumn, "Key", VaadinIcon.KEY);
        }

        {
            Grid.Column<Sprint> productColumn = getGrid().addColumn(sprint -> {
                Feature f = featureMap.get(sprint.getFeatureId());
                if (f == null) return "";
                Version v = versionMap.get(f.getVersionId());
                if (v == null) return "";
                Product p = productMap.get(v.getProductId());
                return p != null ? p.getName() : "";
            });
            VaadinUtil.addSimpleHeader(productColumn, "Product", VaadinIcon.PACKAGE);
        }

        {
            Grid.Column<Sprint> versionColumn = getGrid().addColumn(sprint -> {
                Feature f = featureMap.get(sprint.getFeatureId());
                if (f == null) return "";
                Version v = versionMap.get(f.getVersionId());
                return v != null ? v.getName() : "";
            });
            VaadinUtil.addSimpleHeader(versionColumn, "Version", VaadinIcon.COMPILE);
        }

        {
            Grid.Column<Sprint> featureColumn = getGrid().addColumn(sprint -> {
                Feature f = featureMap.get(sprint.getFeatureId());
                return f != null ? f.getName() : "";
            });
            VaadinUtil.addSimpleHeader(featureColumn, "Feature", VaadinIcon.LIGHTBULB);
        }

        {
            // Add avatar image column
            Grid.Column<Sprint> avatarColumn = getGrid().addColumn(new ComponentRenderer<>(sprint -> {
                com.vaadin.flow.component.html.Image avatar = new com.vaadin.flow.component.html.Image();
                avatar.setWidth("24px");
                avatar.setHeight("24px");
                avatar.getStyle()
                        .set("border-radius", "var(--lumo-border-radius)")
                        .set("object-fit", "cover")
                        .set("display", "block")
                        .set("margin", "0")
                        .set("padding", "0");

                // Use hash-based URL for proper caching; theme-aware
                boolean isDark = UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK);
                avatar.setSrc(sprint.getAvatarUrl(isDark));
                avatar.setAlt(sprint.getName());
                return avatar;
            }));
            avatarColumn.setWidth("48px");
            avatarColumn.setFlexGrow(0);
            avatarColumn.setHeader("");
        }
        {
            // Add name column with filtering and sorting
            Grid.Column<Sprint> nameColumn = getGrid().addColumn(new ComponentRenderer<>(sprint -> {
                Div div = new Div();
                div.add(sprint.getName());
                div.setId(SPRINT_GRID_NAME_PREFIX + sprint.getName());
                return div;
            }));

            // Configure a custom comparator to properly sort by the name property
            nameColumn.setComparator((sprint1, sprint2) ->
                    sprint1.getName().compareToIgnoreCase(sprint2.getName()));

            VaadinUtil.addSimpleHeader(nameColumn, "Name", VaadinIcon.EXIT);
        }

        {
            Grid.Column<Sprint> startColumn = getGrid().addColumn(sprint -> sprint.getStart() != null ? dateTimeFormatter.format(sprint.getStart()) : "");
            VaadinUtil.addSimpleHeader(startColumn, "Start", VaadinIcon.CALENDAR);
        }

        {
            Grid.Column<Sprint> endColumn = getGrid().addColumn(sprint -> sprint.getEnd() != null ? dateTimeFormatter.format(sprint.getEnd()) : "");
            VaadinUtil.addSimpleHeader(endColumn, "End", VaadinIcon.CALENDAR);
        }

        {
            Grid.Column<Sprint> statusColumn = getGrid().addColumn(sprint -> sprint.getStatus().name());
            VaadinUtil.addSimpleHeader(statusColumn, "Status", VaadinIcon.FLAG);
        }

        {
            Grid.Column<Sprint> originalEstimationColumn = getGrid().addColumn(sprint ->
                    sprint.getOriginalEstimation() != null ?
                            DateUtil.createDurationString(sprint.getOriginalEstimation(), false, true, true) : "");
            VaadinUtil.addSimpleHeader(originalEstimationColumn, "Original Estimation", VaadinIcon.CLOCK);
        }

        {
            Grid.Column<Sprint> workedColumn = getGrid().addColumn(sprint ->
                    sprint.getWorked() != null ?
                            DateUtil.createDurationString(sprint.getWorked(), false, true, true) : "");
            VaadinUtil.addSimpleHeader(workedColumn, "Worked", VaadinIcon.TIMER);
        }

        {
            Grid.Column<Sprint> remainingColumn = getGrid().addColumn(sprint ->
                    sprint.getRemaining() != null ?
                            DateUtil.createDurationString(sprint.getRemaining(), false, true, true) : "");
            VaadinUtil.addSimpleHeader(remainingColumn, "Remaining", VaadinIcon.HOURGLASS);
        }

        // Add actions column
        getGrid().addColumn(new ComponentRenderer<>(sprint -> {
            HorizontalLayout layout = new HorizontalLayout();
            layout.setAlignItems(FlexComponent.Alignment.CENTER);
            layout.setSpacing(true);

            Button editButton = new Button(new Icon(VaadinIcon.EDIT));
            editButton.setId(SPRINT_GRID_EDIT_BUTTON_PREFIX + sprint.getName());
            editButton.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            editButton.addClickListener(e -> openSprintDialog(sprint));

            Button configButton = new Button(new Icon(VaadinIcon.COG));
            configButton.setId(SPRINT_GRID_CONFIG_BUTTON_PREFIX + sprint.getName());
            configButton.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            configButton.addClickListener(e -> {
                Map<String, String> params = new HashMap<>();
                params.put("product", String.valueOf(productId));
                params.put("version", String.valueOf(versionId));
                params.put("feature", String.valueOf(featureId));
                params.put("sprint", String.valueOf(sprint.getId()));
                UI.getCurrent().navigate(
                        Backlog.class,
                        QueryParameters.simple(params)
                );
            });

            Button deleteButton = new Button(new Icon(VaadinIcon.TRASH));
            deleteButton.setId(SPRINT_GRID_DELETE_BUTTON_PREFIX + sprint.getName());
            deleteButton.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
            deleteButton.addClickListener(e -> confirmDelete(sprint));
            // Hide delete button for Backlog sprint
            deleteButton.setVisible(!DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME.equals(sprint.getName()));

            layout.add(editButton, configButton, deleteButton);
            return layout;
        })).setWidth("160px").setFlexGrow(0);
    }

    /**
     * Subscribes to {@link ThemeChangedEvent} so the client-side chart is re-fetched
     * with the correct theme parameter.  The JS also watches the {@code <html theme>}
     * attribute via a MutationObserver, so both sides trigger a refresh on theme change.
     * <p>
     * Calls {@code super.onAttach()} to preserve the data-provider refresh that
     * {@link AbstractMainGrid} registers for the same event.
     *
     * @param attachEvent the attach event
     */
    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        UI ui = attachEvent.getUI();
        // Re-mount on server-side theme change so the chart is rebuilt with the new theme colours.
        overviewThemeChangedRegistration = ComponentUtil.addListener(
                ui, ThemeChangedEvent.class,
                e -> refreshClientChart());
    }

    /**
     * Removes the {@link ThemeChangedEvent} subscription for the overview chart to prevent
     * memory leaks.  Calls {@code super.onDetach()} to preserve the base-class cleanup.
     *
     * @param detachEvent the detach event
     */
    @Override
    protected void onDetach(DetachEvent detachEvent) {
        if (overviewThemeChangedRegistration != null) {
            overviewThemeChangedRegistration.remove();
            overviewThemeChangedRegistration = null;
        }
        super.onDetach(detachEvent);
    }

    private String getFeatureLabel(Feature feature) {
        Version version = versionMap.get(feature.getVersionId());
        Product product = version != null ? productMap.get(version.getProductId()) : null;
        return (product != null ? product.getName() + " / " : "") + (version != null ? version.getName() + " / " : "") + feature.getName();
    }

    /**
     * Lists the features that can get a new sprint: the selected feature, or all if none or several are selected.
     */
    private List<Feature> getFeaturesForNewSprint() {
        List<Feature> selectedFeatures = getSelectedFeatures();
        if (selectedFeatures.size() == 1) {
            return selectedFeatures;
        }
        return featureMap.values().stream()
                .filter(feature -> {
                    Version version = versionMap.get(feature.getVersionId());
                    Product product = version != null ? productMap.get(version.getProductId()) : null;
                    return product != null && !DefaultEntitiesInitializer.DEFAULT_NAME.equals(product.getName());
                })
                .sorted(Comparator.comparing(this::getFeatureLabel, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static UUID readId(QueryParameters parameters, String name) {
        return parameters.getSingleParameter(name).filter(value -> !value.isBlank()).map(UUID::fromString).orElse(null);
    }

    private void openSprintDialog(Sprint sprint) {
        SprintDialog dialog = new SprintDialog(sprint, avatarService, stableDiffusionService, sprintApi,
                getFeaturesForNewSprint(), this::getFeatureLabel);
        dialog.addOpenedChangeListener(event -> {
            if (!event.isOpened()) {
                // Dialog was closed, refresh the grid
                refreshGrid();
                refreshUndoRedoToolbar();
            }
        });
        dialog.open();
    }

    /**
     * Triggers a client-side chart refresh by calling {@code mountSprintsOverviewChart}.
     * <p>
     * Chart data is built server-side via {@link SprintsOverviewService} and passed directly
     * as the second argument to the JS function, so the browser never needs to call
     * {@code /api/overview/sprints}.  This keeps the overview API endpoint properly secured
     * and avoids an extra round-trip.
     * <p>
     * The minified script is loaded once via {@code /js/sprints-overview.min.js}, which combines
     * the chart modules and is generated during the Maven build.
     * The browser will serve it from cache on subsequent references.
     */
    private void refreshClientChart() {
        getUI().ifPresent(ui -> {
            boolean isDark = ui.getElement().getThemeList().contains(com.vaadin.flow.theme.lumo.Lumo.DARK);
            try {
                //TODO instead of using a service that will read all data from db again, we can use current sprints info we already have
                SprintOverviewDto dto  = sprintsOverviewService.getOverview(ParameterOptions.getLocalNow(), null, isDark);
                String            json = jsonMapper.writeValueAsString(dto);
                log.info("SprintOverview Chart data size = {}", json.length());
                ui.getPage().executeJs(
                        ChartScript.draw("sprints-overview/sprints-overview-bundle.js", "window.mountSprintsOverviewChart($0, JSON.parse($1))"),
                        OVERVIEW_CONTAINER_ID, json
                );

            } catch (Exception e) {
                log.error("Failed to build sprints overview chart data", e);
            }
        });
    }

    /**
     * Reloads the sprints, keeps the filters and triggers a client-side chart refresh.
     */
    private void refreshGrid() {
        // Reload sprints and rebuild all lookup maps
        List<Sprint> freshSprints = sprintApi.getAll();
        allSprints = freshSprints;

        List<Feature> freshFeatures = featureApi.getAll();
        featureMap.clear();
        freshFeatures.forEach(f -> featureMap.put(f.getId(), f));

        versionMap.clear();
        versionApi.getAll().forEach(v -> versionMap.put(v.getId(), v));

        productMap.clear();
        productApi.getAll().forEach(p -> productMap.put(p.getId(), p));

        // Replace data-provider items
        getDataProvider().getItems().clear();
        getDataProvider().getItems().addAll(freshSprints);

        filter.setOptions(FEATURES_PARAMETER, freshFeatures.stream()
                .map(feature -> new PageFilter.Option(feature.getId().toString(), getFeatureLabel(feature), feature.getName()))
                .sorted(Comparator.comparing(PageFilter.Option::label, String.CASE_INSENSITIVE_ORDER)).toList());
        readRequestedParameters();
        filterBar.refresh();
        showFilteredSprints();

        // Force complete refresh of the grid
        getDataProvider().refreshAll();
        getUI().ifPresent(ui -> ui.push());

        // Trigger client-side chart refresh after the grid is updated
        refreshClientChart();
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
        if (featureId != null && !requestedParameters.containsKey(FEATURES_PARAMETER)) {
            // Opened from the list of features
            filter.setSelected(FEATURES_PARAMETER, List.of(featureId.toString()));
        }
        requestedParameters = null;
    }

    private void refreshUndoRedoToolbar() {
        MainLayout.findParent(this)
                .filter(MainLayout.class::isInstance)
                .map(MainLayout.class::cast)
                .ifPresent(MainLayout::refreshUndoRedoToolbar);
    }

    /**
     * Updates the header title text and avatar to reflect the current feature-selector state.
     */
    private void updateHeaderForSelection() {
        if (getHeaderPageTitle() == null || headerAvatar == null) {
            return;
        }
        List<Feature> selectedFeatures = getSelectedFeatures();
        if (selectedFeatures.size() == 1) {
            Feature single = selectedFeatures.getFirst();
            getHeaderPageTitle().setText(single.getName());
            if (single.getLightAvatarHash() != null && !single.getLightAvatarHash().isEmpty()) {
                boolean isDark = UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK);
                headerAvatar.setSrc(single.getAvatarUrl(isDark));
                headerAvatar.setVisible(true);
            } else {
                headerAvatar.setVisible(false);
            }
        } else {
            getHeaderPageTitle().setText("Sprints");
            headerAvatar.setVisible(false);
        }
    }

    private void updateAgentContext() {
        List<Feature> selectedFeatures = getSelectedFeatures();
        // Describe only the live selector state; the navigation featureId/versionId/productId from the URL may be stale.
        String context = "The user is viewing the sprint list";
        if (selectedFeatures.isEmpty()) {
            context += ". The visible sprints are not restricted by the feature selector (sprints of all features are shown).";
        } else {
            String selectedFeatureNames = selectedFeatures.stream()
                    .map(feature -> {
                        Version version = versionMap.get(feature.getVersionId());
                        Product product = version == null ? null : productMap.get(version.getProductId());
                        String hierarchy = (product == null ? "" : product.getName() + " / ")
                                + (version == null ? "" : version.getName() + " / ");
                        return hierarchy + feature.getName() + " (featureId=" + feature.getId() + ")";
                    })
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .collect(Collectors.joining(", "));
            context += ". The visible sprints are filtered to these features: " + selectedFeatureNames + ".";
        }
        if (selectedFeatures.size() == 1) {
            context += " Use featureId=" + selectedFeatures.getFirst().getId() + " when calling createSprint or another sprint tool that requires a featureId.";
        } else {
            context += " If a sprint tool requires a featureId, ask the user which feature to use unless it is clear from the request.";
        }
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
     * Writes the filters into the address, so that a link shows the same result.
     */
    private void updateAddress() {
        Map<String, String> parameters = filter.toParameters();
        parameters.putIfAbsent(FEATURES_PARAMETER, ""); // tells "all features" from the feature of the address
        if (productId != null) {
            parameters.put("product", productId.toString());
        }
        if (versionId != null) {
            parameters.put("version", versionId.toString());
        }
        if (featureId != null) {
            parameters.put("feature", featureId.toString());
        }
        FilterBar.updateAddress("sprint-list", parameters);
    }
}
