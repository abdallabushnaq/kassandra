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

import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.router.*;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.AvatarService;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.rest.api.FeatureApi;
import de.bushnaq.abdalla.kassandra.rest.api.ProductApi;
import de.bushnaq.abdalla.kassandra.rest.api.SprintApi;
import de.bushnaq.abdalla.kassandra.rest.api.VersionApi;
import de.bushnaq.abdalla.kassandra.service.SprintTimeService;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.MenuSection;
import de.bushnaq.abdalla.kassandra.ui.component.*;
import de.bushnaq.abdalla.kassandra.ui.dialog.SprintDialog;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Common part of the timeline and the list of all sprints: the title, the filters and the button to create a sprint.
 */
public abstract class AbstractSprintsPage extends AbstractMainGrid<Sprint> implements AfterNavigationObserver, FilterablePage {
    public static final  String                    CREATE_SPRINT_BUTTON   = "create-sprint-button";
    /** Name of the feature filter in the address. */
    public static final  String                    FEATURES_PARAMETER     = "features";
    /** Identifier of the page help button. */
    public static final  String                    HELP_BUTTON_ID         = "sprint-help-button";
    /** Name of the product filter in the address. */
    public static final  String                    PRODUCTS_PARAMETER     = "products";
    public static final  String                    SPRINT_AI_PANEL_BUTTON = MainLayout.ID_AI_PANEL_BUTTON;
    public static final  String                    SPRINT_LIST_PAGE_TITLE = "all-sprints-list-page-title";
    /** Name of the status filter in the address. */
    public static final  String                    STATUS_PARAMETER       = "status";
    public static final  String                    TITLE                  = "All sprints";
    /** Name of the version filter in the address. */
    public static final  String                    VERSIONS_PARAMETER     = "versions";
    private static final DateTimeFormatter         TODAY_FORMAT           = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH);
    @Autowired
    private              AiFilterService           aiFilterService;
    private final        List<Sprint>              allSprints             = new ArrayList<>();
    @Autowired
    private              AvatarService             avatarService;
    @Autowired
    private              FeatureApi                featureApi;
    /** Shown while there is no sprint. */
    private final        Div                       emptyState             = new Div();
    private              UUID                      featureId;
    private final        Map<UUID, Feature>        featureMap             = new HashMap<>();
    private final        PageFilter<Sprint>        filter                 = new PageFilter<>("sprint", "sprints", this::getSearchText);
    private final        FilterBar<Sprint>         filterBar;
    private final        String                    pageName;
    @Autowired
    private              ProductApi                productApi;
    private              UUID                      productId;
    private final        Map<UUID, Product>        productMap             = new HashMap<>();
    /** Address of the last navigation, read when the data is loaded. Null when it was already read. */
    private              Map<String, List<String>> requestedParameters;
    @Autowired
    protected            SprintApi                 sprintApi;
    @Autowired
    private              SprintTimeService         sprintTimeService;
    @Autowired
    private              StableDiffusionService    stableDiffusionService;
    @Autowired
    private              VersionApi                versionApi;
    private              UUID                      versionId;
    private final        Map<UUID, Version>        versionMap             = new HashMap<>();

    /**
     * Creates the title and the filters.
     *
     * @param clock    clock of the application
     * @param pageName tells the agent what the user sees, for example {@code the list of all sprints}
     */
    protected AbstractSprintsPage(Clock clock, String pageName) {
        super(clock);
        this.pageName = pageName;
        addClassName("sprints-page");
        add(createSmartHeader(TITLE, SPRINT_LIST_PAGE_TITLE, CREATE_SPRINT_BUTTON, () -> openSprintDialog(null)));
        Span today = new Span(TODAY_FORMAT.format(ParameterOptions.getLocalNow()));
        today.addClassName("sprints-today");
        getSmartHeader().setSummary(today);

        filter.addChoice(PRODUCTS_PARAMETER, "Products", sprint -> getProduct(sprint).map(product -> product.getId().toString()).orElse(null));
        filter.addChoice(VERSIONS_PARAMETER, "Versions", sprint -> getVersion(sprint).map(version -> version.getId().toString()).orElse(null));
        filter.addChoice(FEATURES_PARAMETER, "Features", sprint -> String.valueOf(sprint.getFeatureId()));
        filter.addChoice(STATUS_PARAMETER, "Status", sprint -> getShownStatus(sprint).name());
        filter.setOptions(STATUS_PARAMETER, Arrays.stream(Status.values())
                .map(status -> new PageFilter.Option(status.name(), getStatusName(status))).toList());
        filter.setEntries(allSprints);
        filterBar = new FilterBar<>(filter);
        filterBar.setAiFilter(sentence -> AiRowFilter.create(aiFilterService, "Sprint", allSprints, sentence));
        filterBar.setOnChange(() -> {
            FilterBar.updateAddress(new MenuSection.Page("", getClass()).route(), getAddressParameters());
            showFilteredSprints();
        });
        getSmartHeader().setSearch(filterBar);

        HelpDrawer helpDrawer = new HelpDrawer(TITLE, "help/all-sprints-list.md", true);
        getSmartHeader().setHelpButton(helpDrawer.createToggleButton(HELP_BUTTON_ID));
        emptyState.setWidthFull();
        add(helpDrawer, emptyState);
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        QueryParameters parameters = event.getLocation().getQueryParameters();
        // Without a feature in the address, the page shows the sprints of all features.
        productId           = readId(parameters, "product");
        versionId           = readId(parameters, "version");
        featureId           = readId(parameters, "feature");
        requestedParameters = parameters.getParameters();
        refresh();
        updateBreadcrumbs();
        filterBar.applyAiFromLink(parameters.getParameters());
    }

    /**
     * Creates the bar that shows how much of the work is done.
     *
     * @param sprint the sprint
     * @return the bar with the number
     */
    protected static Div createDoneBar(Sprint sprint) {
        long percent = Math.round(100 * SprintMenuGroup.progress(sprint));
        Div  done    = new Div();
        done.setWidth(percent + "%");
        Div bar = new Div(done);
        bar.addClassName("side-menu-bar");
        bar.getElement().setAttribute("aria-hidden", "true");
        if (SprintMenuGroup.of(sprint, ParameterOptions.getLocalNow()).filter(group -> group == SprintMenuGroup.ATTENTION).isPresent()) {
            bar.addClassName("side-menu-bar-late");
        }
        Div cell = new Div(bar, new Span(percent + "%"));
        cell.addClassName("sprints-done");
        return cell;
    }

    /**
     * Says what a new user needs before the first sprint.
     */
    private EmptyState createEmptyState() {
        if (!getFeaturesForNewSprint().isEmpty()) {
            return new EmptyState("Create your first sprint", "A sprint contains the stories and tasks of a feature. "
                    + "Kassandra calculates its dates from the estimates and the people.")
                    .addAction("Create a sprint", () -> openSprintDialog(null));
        }
        boolean hasProduct = productMap.values().stream().anyMatch(product -> !DefaultEntitiesInitializer.DEFAULT_NAME.equals(product.getName()));
        return new EmptyState("There are no sprints yet", hasProduct
                ? "A sprint belongs to a feature. Open your product and add a version and a feature first."
                : "A sprint belongs to a feature of a product. Create a product first. You only see the products that you have access to.")
                .addAction("Go to Products", () -> UI.getCurrent().navigate(Products.class));
    }

    private Map<String, String> getAddressParameters() {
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
        return parameters;
    }

    /** All sprints that the user may see, without the backlog. */
    protected List<Sprint> getAllSprints() {
        return allSprints;
    }

    protected Optional<Feature> getFeature(Sprint sprint) {
        return Optional.ofNullable(featureMap.get(sprint.getFeatureId()));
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

    @Override
    public FilterBar<?> getFilterBar() {
        return filterBar;
    }

    protected Optional<Product> getProduct(Sprint sprint) {
        return getVersion(sprint).map(version -> productMap.get(version.getProductId()));
    }

    /**
     * Collects the words by which a sprint is found. A sprint is also found by its key, feature, version, product and status.
     */
    private String getSearchText(Sprint sprint) {
        return sprint.getKey() + " " + sprint.getName() + " " + getFeature(sprint).map(this::getFeatureLabel).orElse("") + " "
                + getStatusName(getShownStatus(sprint));
    }

    private List<Feature> getSelectedFeatures() {
        return filter.getSelected(FEATURES_PARAMETER).stream().map(id -> featureMap.get(UUID.fromString(id)))
                .filter(Objects::nonNull).toList();
    }

    /**
     * Returns the status as the menu and the timeline show it: a sprint that starts later is still in planning.
     */
    protected static Status getShownStatus(Sprint sprint) {
        boolean startsLater = sprint.getStart() != null && sprint.getStart().isAfter(ParameterOptions.getLocalNow());
        return sprint.getStatus() == Status.STARTED && startsLater ? Status.CREATED : sprint.getStatus();
    }

    /**
     * Names a status.
     *
     * @param status status of a sprint
     * @return the name for the user
     */
    public static String getStatusName(Status status) {
        return switch (status) {
            case CREATED -> "In planning";
            case STARTED -> "Running";
            case CLOSED -> "Closed";
        };
    }

    protected Optional<Version> getVersion(Sprint sprint) {
        return getFeature(sprint).map(feature -> versionMap.get(feature.getVersionId()));
    }

    /**
     * Opens the plan of a planned sprint and the overview of all others.
     */
    protected static void openSprint(Sprint sprint) {
        UI.getCurrent().navigate(MenuSection.startPage(sprint.getStatus()), QueryParameters.of("sprint", sprint.getId().toString()));
    }

    protected void openSprintDialog(Sprint sprint) {
        SprintDialog dialog = new SprintDialog(sprint, avatarService, stableDiffusionService, sprintApi,
                getFeaturesForNewSprint(), this::getFeatureLabel);
        dialog.addOpenedChangeListener(event -> {
            if (!event.isOpened()) {
                refresh();
                refreshUndoRedoToolbar();
            }
        });
        dialog.open();
    }

    private static UUID readId(QueryParameters parameters, String name) {
        return parameters.getSingleParameter(name).filter(value -> !value.isBlank()).map(UUID::fromString).orElse(null);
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

    /**
     * Loads the sprints and keeps the filters.
     */
    protected void refresh() {
        featureMap.clear();
        featureApi.getAll().forEach(feature -> featureMap.put(feature.getId(), feature));
        versionMap.clear();
        versionApi.getAll().forEach(version -> versionMap.put(version.getId(), version));
        productMap.clear();
        productApi.getAll().forEach(product -> productMap.put(product.getId(), product));
        allSprints.clear();
        sprintApi.getAll().stream().filter(sprint -> !DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME.equals(sprint.getName()))
                .forEach(allSprints::add);
        sprintTimeService.refreshTimes(allSprints);

        // Only offer what has sprints
        filter.setOptions(PRODUCTS_PARAMETER, createOptions(this::getProduct, Product::getId, Product::getName, Product::getName));
        filter.setOptions(VERSIONS_PARAMETER, createOptions(this::getVersion, Version::getId, this::getVersionLabel, Version::getName));
        filter.setOptions(FEATURES_PARAMETER, featureMap.values().stream()
                .map(feature -> new PageFilter.Option(feature.getId().toString(), getFeatureLabel(feature), feature.getName()))
                .sorted(Comparator.comparing(PageFilter.Option::label, String.CASE_INSENSITIVE_ORDER)).toList());
        readRequestedParameters();
        filterBar.refresh();
        showFilteredSprints();
    }

    private <E> List<PageFilter.Option> createOptions(Function<Sprint, Optional<E>> entity, Function<E, UUID> id,
                                                      Function<E, String> label, Function<E, String> name) {
        return allSprints.stream().map(entity).flatMap(Optional::stream)
                .map(entry -> new PageFilter.Option(id.apply(entry).toString(), label.apply(entry), name.apply(entry))).distinct()
                .sorted(Comparator.comparing(PageFilter.Option::label, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private String getVersionLabel(Version version) {
        Product product = productMap.get(version.getProductId());
        return (product == null ? "" : product.getName() + " / ") + version.getName();
    }

    protected void refreshUndoRedoToolbar() {
        MainLayout.findParent(this)
                .filter(MainLayout.class::isInstance)
                .map(MainLayout.class::cast)
                .ifPresent(MainLayout::refreshUndoRedoToolbar);
    }

    private void showFilteredSprints() {
        boolean empty = allSprints.isEmpty();
        emptyState.removeAll();
        emptyState.setVisible(empty);
        if (empty) {
            emptyState.add(createEmptyState());
        }
        // A sprint needs a feature, and only one button has the strong color
        getCreateButton().setVisible(!empty || !getFeaturesForNewSprint().isEmpty());
        getCreateButton().setThemeVariant(ButtonVariant.LUMO_PRIMARY, !empty);
        showSprints(allSprints.stream().filter(filter).toList());
        updateAgentContext();
    }

    /**
     * Shows the sprints that match the filters. It is called again when the filters or the sprints have changed.
     *
     * @param sprints the sprints with their logged times
     */
    protected abstract void showSprints(List<Sprint> sprints);

    private void updateAgentContext() {
        List<Feature> selectedFeatures = getSelectedFeatures();
        // Describe only the live selector state; the navigation featureId/versionId/productId from the URL may be stale.
        String context = "The user is viewing " + pageName;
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

    private void updateBreadcrumbs() {
        MainLayout.findParent(this).filter(MainLayout.class::isInstance).map(MainLayout.class::cast).ifPresent(mainLayout -> {
            mainLayout.getChatAgentPanel().setOnAiReply(this::refresh);
            mainLayout.setActiveProductId(productId);
            mainLayout.getBreadcrumbs().clear();
            Product product = productMap.get(productId);
            Version version = versionMap.get(versionId);
            Feature feature = featureMap.get(featureId);
            if (product == null || version == null || feature == null) {
                mainLayout.getBreadcrumbs().addItem(TITLE, getClass());
                return;
            }
            Map<String, String> params = new LinkedHashMap<>();
            mainLayout.getBreadcrumbs().addItem("Products (" + product.getName() + ")", Products.class);
            params.put("product", productId.toString());
            mainLayout.getBreadcrumbs().addItem("Versions (" + version.getName() + ")", Products.class, Map.copyOf(params));
            params.put("version", versionId.toString());
            mainLayout.getBreadcrumbs().addItem("Features (" + feature.getName() + ")", Products.class, Map.copyOf(params));
            params.put("feature", featureId.toString());
            mainLayout.getBreadcrumbs().addItem("Sprints", getClass(), Map.copyOf(params));
        });
    }
}
