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

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.treegrid.TreeGrid;
import com.vaadin.flow.data.provider.hierarchy.TreeData;
import com.vaadin.flow.router.AfterNavigationEvent;
import com.vaadin.flow.router.AfterNavigationObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.AvatarService;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.rest.api.*;
import de.bushnaq.abdalla.kassandra.service.SprintTimeService;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.*;
import de.bushnaq.abdalla.kassandra.ui.component.ProductTree.Kind;
import de.bushnaq.abdalla.kassandra.ui.component.ProductTree.Row;
import de.bushnaq.abdalla.kassandra.ui.dialog.*;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * All products with their versions, features and sprints in one table. The addresses of the former lists of versions
 * and features open this page, too.
 */
@Route(value = Products.ROUTE, layout = MainLayout.class)
@PageTitle("Products")
@PermitAll
@RolesAllowed({"USER", "ADMIN"})
public class Products extends Main implements AfterNavigationObserver, FilterablePage {
    /** Prefix of the menu entry that adds a feature to a version. */
    public static final  String                 ADD_FEATURE_BUTTON_PREFIX         = "product-grid-add-feature-";
    /** Prefix of the menu entry that adds a sprint to a feature. */
    public static final  String                 ADD_SPRINT_BUTTON_PREFIX          = "product-grid-add-sprint-";
    /** Prefix of the menu entry that adds a version to a product. */
    public static final  String                 ADD_VERSION_BUTTON_PREFIX         = "product-grid-add-version-";
    public static final  String                 CREATE_PRODUCT_BUTTON             = "create-product-button";
    /** Prefix of the menu entry that deletes a feature. */
    public static final  String                 FEATURE_GRID_DELETE_BUTTON_PREFIX = "feature-grid-delete-button-prefix-";
    /** Prefix of the menu entry that edits a feature. */
    public static final  String                 FEATURE_GRID_EDIT_BUTTON_PREFIX   = "feature-grid-edit-button-prefix-";
    /** Prefix of the menu entry that shows the sprints of a feature in the list of sprints. */
    public static final  String                 FEATURE_GRID_LIST_BUTTON_PREFIX   = "feature-grid-list-button-";
    /** Prefix of the button that opens the menu of a feature. */
    public static final  String                 FEATURE_GRID_MENU_BUTTON_PREFIX   = "feature-grid-menu-button-";
    public static final  String                 FEATURE_GRID_NAME_PREFIX          = "feature-grid-name-";
    public static final  String                 MENU_ITEM_ID                      = "main-layout-menu-products";
    public static final  String                 PRODUCT_AI_PANEL_BUTTON           = MainLayout.ID_AI_PANEL_BUTTON;
    public static final  String                 PRODUCT_GRID                      = "product-grid";
    public static final  String                 PRODUCT_GRID_ACCESS_PREFIX        = "product-grid-access-";
    /** Prefix of the menu entry that deletes a product. */
    public static final  String                 PRODUCT_GRID_DELETE_BUTTON_PREFIX = "product-grid-delete-button-prefix-";
    /** Prefix of the menu entry that edits a product. */
    public static final  String                 PRODUCT_GRID_EDIT_BUTTON_PREFIX   = "product-grid-edit-button-prefix-";
    /** Prefix of the button that opens the menu of a product. */
    public static final  String                 PRODUCT_GRID_MENU_BUTTON_PREFIX   = "product-grid-menu-button-";
    public static final  String                 PRODUCT_GRID_NAME_PREFIX          = "product-grid-name-";
    /** Identifier of the page help button. */
    public static final  String                 PRODUCT_HELP_BUTTON               = "product-help-button";
    public static final  String                 PRODUCT_LIST_PAGE_TITLE           = "products-page-title";
    public static final  String                 ROUTE                             = "products";
    /** Prefix of the menu entry that deletes a sprint. */
    public static final  String                 SPRINT_DELETE_BUTTON_PREFIX       = "product-grid-delete-sprint-";
    /** Prefix of the menu entry that edits a sprint. */
    public static final  String                 SPRINT_EDIT_BUTTON_PREFIX         = "product-grid-edit-sprint-";
    /** Prefix of the button that opens the menu of a sprint. */
    public static final  String                 SPRINT_MENU_BUTTON_PREFIX         = "product-grid-sprint-menu-button-";
    /** Prefix of the name of a sprint. */
    public static final  String                 SPRINT_NAME_PREFIX                = "product-grid-sprint-";
    /** Name of the status filter in the address. */
    public static final  String                 STATUS_PARAMETER                  = "status";
    /** Prefix of the menu entry that deletes a version. */
    public static final  String                 VERSION_GRID_DELETE_BUTTON_PREFIX = "version-grid-delete-button-prefix-";
    /** Prefix of the menu entry that edits a version. */
    public static final  String                 VERSION_GRID_EDIT_BUTTON_PREFIX   = "version-grid-edit-button-prefix-";
    /** Prefix of the button that opens the menu of a version. */
    public static final  String                 VERSION_GRID_MENU_BUTTON_PREFIX   = "version-grid-menu-button-";
    public static final  String                 VERSION_GRID_NAME_PREFIX          = "version-grid-name-";
    private static final String                 CLOSED                            = "Closed";
    private final        Map<UUID, String>      access                            = new HashMap<>();
    @Autowired
    private              AvatarService          avatarService;
    private final        Button                 createButton                      = new Button("Product", VaadinIcon.PLUS.create(), event -> openProductDialog(null));
    /** Offers the next step until there is a sprint. */
    private final        Div                    emptyState                        = new Div();
    @Autowired
    private              FeatureApi             featureApi;
    private final        PageFilter<Row>        filter                            = new PageFilter<>("entry", "entries", this::getSearchText);
    private final        FilterBar<Row>         filterBar;
    private final        TreeGrid<Row>          grid                              = new TreeGrid<>();
    /** The row that the user opened last, or null. */
    private              Row                    opened;
    @Autowired
    private              ProductAclApi          productAclApi;
    @Autowired
    private              ProductApi             productApi;
    @Autowired
    private              SprintApi              sprintApi;
    @Autowired
    private              SprintTimeService      sprintTimeService;
    @Autowired
    private              StableDiffusionService stableDiffusionService;
    private              ProductTree            tree                              = new ProductTree(List.of(), List.of(), List.of(), List.of());
    @Autowired
    private              UndoRedoApi            undoRedoApi;
    @Autowired
    private              UserApi                userApi;
    @Autowired
    private              UserGroupApi           userGroupApi;
    @Autowired
    private              VersionApi             versionApi;

    public Products() {
        addClassNames("list-page", "products-page");

        SmartHeader header = new SmartHeader("Products", PRODUCT_LIST_PAGE_TITLE, null);
        header.setId("page-layout");
        filter.addChoice(STATUS_PARAMETER, "Status of the sprints", row -> row.getKind() == Kind.SPRINT ? getStatusName((Sprint) row.getEntity()) : null);
        filter.setOptions(STATUS_PARAMETER, Stream.concat(Arrays.stream(SprintMenuGroup.values()).map(SprintMenuGroup::getTitle), Stream.of(CLOSED))
                .map(name -> new PageFilter.Option(name, name)).toList());
        filter.setTotal(() -> {
            int sprints = tree.getProducts().stream().mapToInt(row -> row.getSprints().size()).sum();
            return count(tree.getProducts().size(), "product") + ", " + count(sprints, "sprint");
        });
        filterBar = new FilterBar<>(filter);
        filterBar.setOnChange(() -> {
            FilterBar.updateAddress(ROUTE, filter.toParameters());
            showRows(true);
        });
        header.setSearch(filterBar);

        createButton.setId(CREATE_PRODUCT_BUTTON);
        createButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
        header.addActions(createButton);

        HelpDrawer helpDrawer = new HelpDrawer("Products", "help/products.md", true);
        header.setHelpButton(helpDrawer.createToggleButton(PRODUCT_HELP_BUTTON));
        initGrid();
        add(header, grid, emptyState, helpDrawer);
    }

    private void addMenu(ButtonMenu menu, Row row) {
        String name = row.getName();
        switch (row.getKind()) {
            case PRODUCT -> {
                Product product = (Product) row.getEntity();
                menu.addItem("Add a version", ADD_VERSION_BUTTON_PREFIX + name, () -> openVersionDialog(null, row));
                menu.addItem("Edit", PRODUCT_GRID_EDIT_BUTTON_PREFIX + name, () -> openProductDialog(product));
                menu.addItem("Delete", PRODUCT_GRID_DELETE_BUTTON_PREFIX + name, () -> confirmDelete("product", name, () -> productApi.deleteById(row.getId())));
            }
            case VERSION -> {
                menu.addItem("Add a feature", ADD_FEATURE_BUTTON_PREFIX + name, () -> openFeatureDialog(null, row));
                menu.addItem("Edit", VERSION_GRID_EDIT_BUTTON_PREFIX + name, () -> openVersionDialog((Version) row.getEntity(), row.getParent()));
                menu.addItem("Delete", VERSION_GRID_DELETE_BUTTON_PREFIX + name, () -> confirmDelete("version", name, () -> versionApi.deleteById(row.getId())));
            }
            case FEATURE -> {
                menu.addItem("Add a sprint", ADD_SPRINT_BUTTON_PREFIX + name, () -> openSprintDialog(null, row));
                menu.addItem("Show its sprints as a list", FEATURE_GRID_LIST_BUTTON_PREFIX + name, () -> openSprintList(row));
                menu.addItem("Edit", FEATURE_GRID_EDIT_BUTTON_PREFIX + name, () -> openFeatureDialog((Feature) row.getEntity(), row.getParent()));
                menu.addItem("Delete", FEATURE_GRID_DELETE_BUTTON_PREFIX + name, () -> confirmDelete("feature", name, () -> featureApi.deleteById(row.getId())));
            }
            case SPRINT -> {
                Sprint sprint = (Sprint) row.getEntity();
                menu.addItem("Open the plan", null, () -> openPlan(sprint));
                menu.addItem("Edit", SPRINT_EDIT_BUTTON_PREFIX + name, () -> openSprintDialog(sprint, row.getParent()));
                menu.addItem("Delete", SPRINT_DELETE_BUTTON_PREFIX + name, () -> confirmDelete("sprint", name, () -> sprintApi.deleteById(row.getId())));
            }
        }
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        MainLayout.findParent(this).filter(MainLayout.class::isInstance).map(MainLayout.class::cast).ifPresent(mainLayout -> {
            mainLayout.getChatAgentPanel().setOnAiReply(this::refresh);
            mainLayout.getBreadcrumbs().clear();
            mainLayout.getBreadcrumbs().addItem("Products", Products.class);
        });
        load();
        QueryParameters parameters = event.getLocation().getQueryParameters();
        filter.clear();
        filter.readParameters(parameters.getParameters());
        opened = null;
        showRows(true);
        // A link to a product, version or feature opens its row
        Stream.of("feature", "version", "product").map(parameters::getSingleParameter).flatMap(Optional::stream)
                .map(Products::readId).filter(Objects::nonNull).map(tree::find).filter(Objects::nonNull).findFirst().ifPresent(this::open);
    }

    private void confirmDelete(String kind, String name, Runnable delete) {
        new ConfirmDialog("Confirm delete", "Are you sure you want to delete " + kind + " \"" + name + "\"?", "Delete", () -> {
            delete.run();
            refresh();
            Notification.show(Character.toUpperCase(kind.charAt(0)) + kind.substring(1) + " deleted", 3000, Notification.Position.BOTTOM_END);
        }).open();
    }

    private static String count(int count, String singular) {
        return count + " " + singular + (count == 1 ? "" : "s");
    }

    /**
     * Leads a new user from the first product to the first sprint.
     */
    private EmptyState createEmptyState() {
        if (tree.getProducts().isEmpty()) {
            return new EmptyState("Create your first product", "A product is what you work on, for example an app or a machine. "
                    + "It has versions, a version has features, and you plan the work of a feature in sprints. "
                    + "You only see the products that you have access to.")
                    .addAction("Create a product", () -> openProductDialog(null));
        }
        // The entry with the shortest way to a sprint
        Row next = tree.stream().max(Comparator.comparing(Row::getKind)).orElseThrow();
        return switch (next.getKind()) {
            case PRODUCT -> new EmptyState("Next, add a version to " + next.getName(), "A version is a release of the product, for example 1.0.0. "
                    + "It contains the features that you want to deliver together.")
                    .addAction("Add a version", () -> openVersionDialog(null, next));
            case VERSION -> new EmptyState("Next, add a feature to " + next.getName(), "A feature is something that the version can do for its users. "
                    + "You plan its work in sprints.")
                    .addAction("Add a feature", () -> openFeatureDialog(null, next));
            default -> new EmptyState("Next, add a sprint to " + next.getName(), "A sprint contains the stories and tasks of the feature. "
                    + "Its plan opens next, so that you can add them.")
                    .addAction("Add a sprint", () -> openSprintDialog(null, next));
        };
    }

    private static Div createName(Row row) {
        String picture = row.getEntity() instanceof Product product
                ? product.getAvatarUrl(UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK)) : null;
        String prefix = switch (row.getKind()) {
            case PRODUCT -> PRODUCT_GRID_NAME_PREFIX;
            case VERSION -> VERSION_GRID_NAME_PREFIX;
            case FEATURE -> FEATURE_GRID_NAME_PREFIX;
            case SPRINT -> SPRINT_NAME_PREFIX;
        };
        return EntityListPage.createName(picture, prefix + row.getName(), row.getName());
    }

    /** Describes who can use a product. */
    private String describeAccess(Product product, UUID everyone) {
        List<ProductAclEntry> entries = productAclApi.getAcl(product.getId());
        if (entries.stream().anyMatch(entry -> everyone != null && everyone.equals(entry.getGroupId()))) {
            return "Everyone";
        }
        int people = (int) entries.stream().filter(ProductAclEntry::isUserEntry).count();
        int groups = (int) entries.stream().filter(ProductAclEntry::isGroupEntry).count();
        String text = Stream.of(people == 0 ? "" : people == 1 ? "1 person" : people + " people", groups == 0 ? "" : count(groups, "group"))
                .filter(part -> !part.isEmpty()).collect(Collectors.joining(", "));
        return text.isEmpty() ? "Only administrators" : text;
    }

    private static String describeChange(Row row) {
        OffsetDateTime changed = row.getChanged();
        if (changed == null) {
            return "";
        }
        LocalDateTime now  = ParameterOptions.getLocalNow();
        LocalDateTime time = changed.atZoneSameInstant(ParameterOptions.getNow().getOffset()).toLocalDateTime();
        return time.toLocalDate().equals(now.toLocalDate()) ? "Today" : SprintKeyNumbers.formatDay(time, now);
    }

    private static String describeType(Row row) {
        return switch (row.getKind()) {
            case PRODUCT -> "Product";
            case VERSION -> "Version";
            case FEATURE -> "Feature";
            case SPRINT -> "Sprint, " + getStatusName((Sprint) row.getEntity()).toLowerCase(Locale.ENGLISH);
        };
    }

    private static String describeWork(Row row) {
        if (row.getKind() != Kind.SPRINT) {
            int sprints = row.getSprints().size();
            return sprints == 0 ? "No sprints" : count(sprints, "sprint");
        }
        Sprint        sprint = (Sprint) row.getEntity();
        LocalDateTime now    = ParameterOptions.getLocalNow();
        return SprintMenuGroup.of(sprint, now).map(group -> {
            if (group == SprintMenuGroup.PLANNING) {
                return sprint.getStart() == null ? "No start yet" : "Starts " + SprintKeyNumbers.formatDay(sprint.getStart(), now);
            }
            return sprint.getRemaining() == null ? "" : SprintKeyNumbers.formatHours(sprint.getRemaining()) + " left";
        }).orElse("");
    }

    @Override
    public FilterBar<?> getFilterBar() {
        return filterBar;
    }

    private static String getMenuId(Row row) {
        return switch (row.getKind()) {
            case PRODUCT -> PRODUCT_GRID_MENU_BUTTON_PREFIX;
            case VERSION -> VERSION_GRID_MENU_BUTTON_PREFIX;
            case FEATURE -> FEATURE_GRID_MENU_BUTTON_PREFIX;
            case SPRINT -> SPRINT_MENU_BUTTON_PREFIX;
        } + row.getName();
    }

    /** The words by which a row is found: its own name, type and status. */
    private String getSearchText(Row row) {
        return row.getName() + " " + describeType(row);
    }

    private static String getStatusName(Sprint sprint) {
        return SprintMenuGroup.of(sprint, ParameterOptions.getLocalNow()).map(SprintMenuGroup::getTitle).orElse(CLOSED);
    }

    private void initGrid() {
        grid.setId(PRODUCT_GRID);
        EntityListPage.styleTable(grid);
        grid.setAllRowsVisible(true);
        grid.setWidthFull();
        grid.addComponentHierarchyColumn(Products::createName).setHeader("Name").setWidth("230px").setFlexGrow(3);
        grid.addColumn(Products::describeType).setHeader("Type").setWidth("190px").setFlexGrow(0).setPartNameGenerator(row -> "soft");
        grid.addColumn(Products::describeWork).setHeader("Work").setWidth("150px").setFlexGrow(1);
        grid.addComponentColumn(row -> {
            Span text = new Span(access.getOrDefault(row.getId(), ""));
            if (row.getKind() == Kind.PRODUCT) {
                text.setId(PRODUCT_GRID_ACCESS_PREFIX + row.getName());
            }
            return text;
        }).setHeader("Access").setWidth("170px").setFlexGrow(1);
        grid.addColumn(Products::describeChange).setHeader("Changed").setWidth("130px").setFlexGrow(0).setPartNameGenerator(row -> "soft");
        EntityListPage.addRowMenu(grid, Products::getMenuId, Row::getName, this::addMenu);
        grid.addExpandListener(event -> {
            if (event.isFromClient()) {
                setOpened(event.getItems().iterator().next());
            }
        });
        grid.addCollapseListener(event -> {
            if (event.isFromClient()) {
                setOpened(event.getItems().iterator().next().getParent());
            }
        });
        grid.addItemClickListener(event -> {
            Row row = event.getItem();
            if (row.getKind() == Kind.SPRINT) {
                AbstractSprintsPage.openSprint((Sprint) row.getEntity());
            } else if (grid.isExpanded(row)) {
                grid.collapse(row);
                setOpened(row.getParent());
            } else {
                grid.expand(row);
                setOpened(row);
            }
        });
    }

    private void load() {
        List<Product> products = productApi.getAll();
        List<Sprint>  sprints  = sprintApi.getAll();
        sprintTimeService.refreshTimes(sprints);
        tree = new ProductTree(products, versionApi.getAll(), featureApi.getAll(), sprints);
        // Only administrators may read the groups, others see how many groups have access
        UUID everyone = !SecurityUtils.isAdmin() ? null : userGroupApi.getAll().stream()
                .filter(group -> DefaultEntitiesInitializer.ALL_USERS_GROUP_NAME.equals(group.getName())).map(UserGroup::getId).findFirst().orElse(null);
        access.clear();
        tree.getProducts().forEach(row -> access.put(row.getId(), describeAccess((Product) row.getEntity(), everyone)));
        filter.setEntries(tree.stream().toList());
        MainLayout.findParent(this).filter(MainLayout.class::isInstance).map(MainLayout.class::cast).ifPresent(mainLayout -> {
            mainLayout.setActiveProductIds(tree.getProducts().stream().map(Row::getId).toList());
            mainLayout.setHistoryProductIds(undoRedoApi.historyProductIds());
            mainLayout.refreshUndoRedoToolbar();
        });
    }

    /** Opens a row and the rows above it. */
    private void open(Row row) {
        grid.expand(Stream.concat(row.path(), Stream.of(row)).toList());
        setOpened(row);
    }

    private void openFeatureDialog(Feature feature, Row version) {
        FeatureDialog dialog = new FeatureDialog(feature, avatarService, stableDiffusionService, featureApi, version.getId());
        dialog.addOpenedChangeListener(event -> {
            if (!event.isOpened()) {
                refresh();
                open(version);
            }
        });
        dialog.open();
    }

    private static void openPlan(Sprint sprint) {
        UI.getCurrent().navigate(SprintPlan.class, QueryParameters.of("sprint", sprint.getId().toString()));
    }

    private void openProductDialog(Product product) {
        ProductDialog dialog = new ProductDialog(product, avatarService, stableDiffusionService, productApi, productAclApi, userApi, userGroupApi);
        dialog.addOpenedChangeListener(event -> {
            if (!event.isOpened()) {
                refresh();
            }
        });
        dialog.open();
    }

    private void openSprintDialog(Sprint sprint, Row feature) {
        SprintDialog dialog = new SprintDialog(sprint, avatarService, stableDiffusionService, sprintApi,
                List.of((Feature) feature.getEntity()), Feature::getName);
        dialog.setOnCreated(Products::openPlan);
        dialog.addOpenedChangeListener(event -> {
            if (!event.isOpened()) {
                refresh();
                open(feature);
            }
        });
        dialog.open();
    }

    private static void openSprintList(Row feature) {
        Map<String, String> parameters = new HashMap<>();
        parameters.put("feature", feature.getId().toString());
        parameters.put("version", feature.getParent().getId().toString());
        parameters.put("product", feature.getParent().getParent().getId().toString());
        UI.getCurrent().navigate(AllSprintsList.class, QueryParameters.simple(parameters));
    }

    private void openVersionDialog(Version version, Row product) {
        VersionDialog dialog = new VersionDialog(version, (savedVersion, versionDialog) -> {
            try {
                if (version != null) {
                    versionApi.update(savedVersion);
                } else {
                    savedVersion.setProductId(product.getId());
                    versionApi.persist(savedVersion);
                }
                Notification.show(version != null ? "Version updated" : "Version created", 3000, Notification.Position.BOTTOM_END);
                versionDialog.close();
                refresh();
                open(product);
            } catch (Exception e) {
                VaadinUtil.handleApiException(e, "name", versionDialog::setNameFieldError, versionDialog::showDialogError);
            }
        });
        dialog.open();
    }

    private static UUID readId(String text) {
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Loads everything again. Open rows stay open. */
    private void refresh() {
        load();
        showRows(false);
        getUI().ifPresent(UI::push);
    }

    private void showEmptyState() {
        boolean noSprint = tree.getProducts().stream().allMatch(row -> row.getSprints().isEmpty());
        emptyState.removeAll();
        emptyState.setVisible(noSprint);
        if (noSprint) {
            emptyState.add(createEmptyState());
        }
        grid.setVisible(!tree.getProducts().isEmpty());
        createButton.setThemeVariant(ButtonVariant.LUMO_PRIMARY, !noSprint); // only one button has the strong color
    }

    /**
     * Shows the rows that match the filter.
     *
     * @param openMatches true to open the way to all rows that match
     */
    private void showRows(boolean openMatches) {
        filterBar.refresh();
        showEmptyState();
        Set<Row>      visible = new HashSet<>(filter.isActive() ? tree.findVisible(filter) : tree.stream().toList());
        TreeData<Row> data    = grid.getTreeData();
        data.clear();
        data.addItems(tree.getProducts().stream().filter(visible::contains).toList(), row -> row.getChildren().stream().filter(visible::contains).toList());
        grid.getDataProvider().refreshAll();
        if (openMatches && filter.isActive()) {
            grid.expand(tree.stream().filter(filter).flatMap(Row::path).distinct().toList());
        }
        MainLayout.findParent(this).filter(MainLayout.class::isInstance).map(MainLayout.class::cast).ifPresent(mainLayout -> {
            mainLayout.setFilterContext(filterBar.describeForAgent());
        });
        setOpened(opened == null ? null : tree.find(opened.getId()));
    }

    /**
     * Remembers the row that the user opened last and tells the agent. New entries that the user asks for belong there.
     *
     * @param row the row, or null if no row is open
     */
    private void setOpened(Row row) {
        opened = row;
        String context = "The user is viewing the page of all products with their versions, features and sprints. "
                + (row == null ? "No row is open. " : "The user last opened " + row.describePath() + ". Use it if the user does not name another one. ")
                + "Look up other ids by name, or ask the user if it is not clear.";
        MainLayout.findParent(this).filter(MainLayout.class::isInstance).map(MainLayout.class::cast)
                .ifPresent(mainLayout -> mainLayout.setViewContext(context));
    }
}
