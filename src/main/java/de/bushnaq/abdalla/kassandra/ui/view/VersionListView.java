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
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBoxVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.router.*;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.Version;
import de.bushnaq.abdalla.kassandra.rest.api.ProductApi;
import de.bushnaq.abdalla.kassandra.rest.api.VersionApi;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.AbstractMainGrid;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.SmartHeader;
import de.bushnaq.abdalla.kassandra.ui.dialog.ConfirmDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.VersionDialog;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import jakarta.annotation.security.PermitAll;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.*;
import java.util.stream.Collectors;

@Route(value = "version-list", layout = MainLayout.class)
@PageTitle("Version List Page")
@Menu(order = 2, icon = "vaadin:tag", title = "Versions")
@PermitAll // When security is enabled, allow all authenticated users
@Slf4j
public class VersionListView extends AbstractMainGrid<Version> implements AfterNavigationObserver {
    public static final String                              CREATE_VERSION_BUTTON             = "create-version-button";
    /**
     * Identifier of the page help button.
     */
    public static final String                              HELP_BUTTON_ID                    = "version-help-button";
    public static final String                              PRODUCT_SELECTOR                  = "product-selector";
    public static final String                              ROUTE                             = "version-list";
    public static final String                              VERSION_AI_PANEL_BUTTON           = MainLayout.ID_AI_PANEL_BUTTON;
    public static final String                              VERSION_GLOBAL_FILTER             = "version-global-filter";
    public static final String                              VERSION_GRID                      = "version-grid";
    public static final String                              VERSION_GRID_DELETE_BUTTON_PREFIX = "version-grid-delete-button-prefix-";
    public static final String                              VERSION_GRID_EDIT_BUTTON_PREFIX   = "version-grid-edit-button-prefix-";
    public static final String                              VERSION_GRID_NAME_PREFIX          = "version-grid-name-";
    public static final String                              VERSION_LIST_PAGE_TITLE           = "version-list-page-title";
    public static final String                              VERSION_ROW_COUNTER               = "version-row-counter";
    private final       AiFilterService                     aiFilterService;
    private             List<Version>                       allVersions                       = new ArrayList<>();
    private final       VerticalLayout                      gridPanel;
    private             Image                               headerAvatar;
    private             Product                             headerAvatarProduct;
    private             com.vaadin.flow.component.Component headerComponent;
    private final       HelpDrawer                          helpDrawer                        = new HelpDrawer("Versions", "help/version-list.md", true);
    private final       Button                              helpButton                        = helpDrawer.createToggleButton(HELP_BUTTON_ID);
    private             boolean                             isRestoringFromUrl                = false;
    private final       JsonMapper                          mapper;
    private final       ProductApi                          productApi;
    private             UUID                                productId;
    private final       Map<UUID, Product>                  productMap                        = new HashMap<>();
    private             MultiSelectComboBox<Product>        productSelector;
    private             String                              requestedProductIds;
    private             Set<Product>                        selectedProducts                  = new HashSet<>();
    private final       VersionApi                          versionApi;

    public VersionListView(VersionApi versionApi, ProductApi productApi, Clock clock,
                           AiFilterService aiFilterService, JsonMapper mapper) {
        super(clock);
        this.versionApi      = versionApi;
        this.productApi      = productApi;
        this.aiFilterService = aiFilterService;
        this.mapper          = mapper;
        add(helpDrawer);

        gridPanel = getGridPanelWrapper();
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        Location        location        = event.getLocation();
        QueryParameters queryParameters = location.getQueryParameters();
        log.info("=== afterNavigation called {} parameters", queryParameters.getParameters().size());
        if (queryParameters.getParameters().containsKey("product")) {
            this.productId = UUID.fromString(queryParameters.getParameters().get("product").getFirst());
        }
        // Resolve default product when navigated directly from the menu (no URL params)
        if (productId == null) {
            productId = productApi.getAll().stream()
                    .filter(p -> !DefaultEntitiesInitializer.DEFAULT_NAME.equals(p.getName()))
                    .map(Product::getId)
                    .findFirst()
                    .orElse(null);
            if (productId == null) {
                log.warn("No non-default product found; VersionListView will show empty state");
            }
        }
        // Capture requested products from URL for initial ComboBox preselection.
        // Cleared here so each navigation cycle starts fresh.
        requestedProductIds = null;
        if (queryParameters.getParameters().containsKey("products")) {
            requestedProductIds = queryParameters.getParameters().get("products").getFirst();
        }

        MainLayout.findParent(this)
                .ifPresent(component -> {
                    if (component instanceof MainLayout mainLayout) {
                        mainLayout.getChatAgentPanel().setOnAiReply(this::refreshGrid);
                        mainLayout.setActiveProductId(productId);
                        if (productId == null) {
                            if (headerComponent == null) {
                                SmartHeader header = new SmartHeader("Versions", VERSION_LIST_PAGE_TITLE, VaadinIcon.ARCHIVE.create());
                                header.setHelpButton(helpButton);
                                headerComponent = header;
                                add(headerComponent, gridPanel);
                            }
                            return;
                        }
                        mainLayout.getBreadcrumbs().clear();
                        Product product = productApi.getById(productId);
                        mainLayout.getBreadcrumbs().addItem("Products (" + product.getName() + ")", ProductListView.class);
                        Map<String, String> params = new HashMap<>();
                        params.put("product", String.valueOf(productId));
                        mainLayout.getBreadcrumbs().addItem("Versions", VersionListView.class, params);

                        // Build header now that we have the product — remove previous one if navigating back
                        if (headerComponent != null) remove(headerComponent);
                        remove(gridPanel);

                        Image avatar = new Image();
                        headerAvatar        = avatar;
                        headerAvatarProduct = product;
                        if (product.getLightAvatarHash() != null && !product.getLightAvatarHash().isEmpty()) {
                            boolean isDark = UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK);
                            avatar.setSrc(product.getAvatarUrl(isDark));
                        }
                        headerComponent = createSmartHeader(
                                product.getName(), VERSION_LIST_PAGE_TITLE, avatar,
                                CREATE_VERSION_BUTTON, () -> openVersionDialog(null),
                                VERSION_ROW_COUNTER, VERSION_GLOBAL_FILTER,
                                aiFilterService, mapper, "Version");
                        add(headerComponent);

                        // Create a fresh product selector and insert it at the far left of the header
                        productSelector = new MultiSelectComboBox<>();
                        productSelector.addThemeVariants(MultiSelectComboBoxVariant.LUMO_SMALL);
                        productSelector.setId(PRODUCT_SELECTOR);
                        // Product names are unique server-wide — no prefix needed.
                        productSelector.setItemLabelGenerator(Product::getName);
                        productSelector.setPlaceholder("All products");
                        productSelector.setClearButtonVisible(true);
                        productSelector.setWidth("220px");
                        productSelector.addValueChangeListener(e -> {
                            if (e.isFromClient()) {
                                selectedProducts = new HashSet<>(e.getValue());
                                updateHeaderForSelection();
                                updateUrlParameters();
                                applyVersionFilter();
                                updateAgentContext();
                            }
                        });
                        getSmartHeader().addFilters(productSelector);

                        getSmartHeader().setHelpButton(helpButton);
                        add(gridPanel);

                    }
                });

        refreshGrid();
    }

    /**
     * Applies a data-provider filter so the grid shows only versions whose product is
     * selected in the MultiSelectComboBox.  When the selection is empty the filter is
     * cleared and all versions are shown.
     */
    private void applyVersionFilter() {
        if (!selectedProducts.isEmpty()) {
            Set<UUID> productIds = selectedProducts.stream().map(Product::getId).collect(Collectors.toSet());
            getDataProvider().setFilter(v -> productIds.contains(v.getProductId()));
        } else {
            getDataProvider().setFilter(null);
        }
    }

    private void confirmDelete(Version version) {
        String message = "Are you sure you want to delete version \"" + version.getName() + "\"?";
        ConfirmDialog dialog = new ConfirmDialog(
                "Confirm Delete",
                message,
                "Delete",
                () -> {
                    versionApi.deleteById(version.getId());
                    refreshGrid();
                    Notification.show("Version deleted", 3000, Notification.Position.BOTTOM_START);
                }
        );
        dialog.open();
    }

    /**
     * Creates a searchable text string from a Version for global filtering
     */
    private String getSearchableText(Version version) {
        if (version == null) return "";

        StringBuilder searchText = new StringBuilder();

        // Add key
        if (version.getKey() != null) {
            searchText.append(version.getKey()).append(" ");
        }

        // Add name
        if (version.getName() != null) {
            searchText.append(version.getName()).append(" ");
        }

        // Add formatted dates
        DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG)
                .withZone(Clock.systemDefaultZone().getZone())
                .withLocale(getLocale());

        if (version.getCreated() != null) {
            searchText.append(dateTimeFormatter.format(version.getCreated())).append(" ");
        }

        if (version.getUpdated() != null) {
            searchText.append(dateTimeFormatter.format(version.getUpdated())).append(" ");
        }

        return searchText.toString().trim();
    }

    protected void initGrid(Clock clock) {
        DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG).withZone(clock.getZone()).withLocale(getLocale());

        getGrid().setId(VERSION_GRID);

        // Add click listener to navigate to FeatureListView with the selected version ID
        getGrid().addItemClickListener(event -> {
            Version             selectedVersion = event.getItem();
            Map<String, String> params          = new HashMap<>();
            params.put("product", String.valueOf(productId));
            params.put("version", String.valueOf(selectedVersion.getId()));
            UI.getCurrent().navigate(FeatureListView.class, QueryParameters.simple(params));
        });

        {
            Grid.Column<Version> keyColumn = getGrid().addColumn(Version::getKey);
            VaadinUtil.addSimpleHeader(keyColumn, "Key", VaadinIcon.KEY);
        }
        {
            // product
            Grid.Column<Version> productColumn = getGrid().addColumn(version -> {
                Product p = productMap.get(version.getProductId());
                return p != null ? p.getName() : "";
            });
            VaadinUtil.addSimpleHeader(productColumn, "Product", VaadinIcon.PACKAGE);
        }
        {
            // Add name column with filtering and sorting
            Grid.Column<Version> nameColumn = getGrid().addColumn(new ComponentRenderer<>(version -> {
                Div div = new Div();
                div.add(version.getName());
                div.setId(VERSION_GRID_NAME_PREFIX + version.getName());
                return div;
            }));
            nameColumn.setComparator((version1, version2) -> version1.getName().compareToIgnoreCase(version2.getName()));
            VaadinUtil.addSimpleHeader(nameColumn, "Name", VaadinIcon.TAG);
        }
        {
            Grid.Column<Version> createdColumn = getGrid().addColumn(version -> dateTimeFormatter.format(version.getCreated()));
            VaadinUtil.addSimpleHeader(createdColumn, "Created", VaadinIcon.CALENDAR);
        }
        {
            Grid.Column<Version> updatedColumn = getGrid().addColumn(version -> dateTimeFormatter.format(version.getUpdated()));
            VaadinUtil.addSimpleHeader(updatedColumn, "Updated", VaadinIcon.CALENDAR);
        }

        // Add actions column using VaadinUtil
        VaadinUtil.addActionColumn(
                getGrid(),
                VERSION_GRID_EDIT_BUTTON_PREFIX,
                VERSION_GRID_DELETE_BUTTON_PREFIX,
                Version::getName,
                this::openVersionDialog,
                this::confirmDelete
        );
    }

    private void openVersionDialog(Version version) {
        VersionDialog dialog = new VersionDialog(version, (savedVersion, versionDialog) -> {
            try {
                if (version != null) {
                    // Edit mode
                    versionApi.update(savedVersion);
                    Notification.show("Version updated", 3000, Notification.Position.BOTTOM_START);
                    versionDialog.close();
                } else {
                    // Create mode
                    savedVersion.setProductId(productId);
                    versionApi.persist(savedVersion);
                    Notification.show("Version created", 3000, Notification.Position.BOTTOM_START);
                    versionDialog.close();
                }
                refreshGrid();
            } catch (Exception e) {
                // Handle both field-specific and dialog-level errors
                VaadinUtil.handleApiException(e, "name", versionDialog::setNameFieldError, versionDialog::showDialogError);
            }
        });
        dialog.open();
    }

    private void refreshGrid() {
        // Load all versions and rebuild the product lookup map
        List<Version> freshVersions = versionApi.getAll();
        allVersions = freshVersions;

        List<Product> freshProducts = productApi.getAll();
        productMap.clear();
        freshProducts.forEach(p -> productMap.put(p.getId(), p));

        // Replace data-provider items
        getDataProvider().getItems().clear();
        getDataProvider().getItems().addAll(freshVersions);

        // Update ComboBox items while preserving / establishing selection
        if (productSelector != null) {
            Set<Product> currentSelection = productSelector.getValue();
            isRestoringFromUrl = true;
            productSelector.setItems(freshProducts);
            if (!currentSelection.isEmpty()) {
                // Preserve the previously selected products (match by ID)
                Set<UUID> selectedIds = currentSelection.stream().map(Product::getId).collect(Collectors.toSet());
                Set<Product> toRestore = freshProducts.stream()
                        .filter(p -> selectedIds.contains(p.getId()))
                        .collect(Collectors.toSet());
                if (!toRestore.isEmpty()) {
                    selectedProducts = toRestore;
                    productSelector.setValue(toRestore);
                }
            } else if (requestedProductIds != null) {
                // URL contained a 'products' key — it is authoritative.
                // Non-empty → restore those IDs; empty string → user explicitly cleared, leave empty.
                if (!requestedProductIds.isEmpty()) {
                    Set<Product> toSelect = new HashSet<>();
                    for (String idStr : requestedProductIds.split(",")) {
                        try {
                            UUID id = UUID.fromString(idStr.trim());
                            freshProducts.stream().filter(p -> p.getId().equals(id)).findFirst().ifPresent(toSelect::add);
                        } catch (NumberFormatException e) {
                            log.warn("Invalid product ID in URL: {}", idStr);
                        }
                    }
                    if (!toSelect.isEmpty()) {
                        selectedProducts = toSelect;
                        productSelector.setValue(toSelect);
                    }
                }
                // else: empty string → leave selector empty (applyVersionFilter will clear the filter)
            } else if (productId != null) {
                // Default: preselect the navigation-context product
                freshProducts.stream()
                        .filter(p -> productId.equals(p.getId()))
                        .findFirst()
                        .ifPresent(p -> {
                            selectedProducts = new HashSet<>(Set.of(p));
                            productSelector.setValue(selectedProducts);
                        });
            } else if (!freshProducts.isEmpty()) {
                // No context ID given → select all products
                selectedProducts = new HashSet<>(freshProducts);
                productSelector.setValue(selectedProducts);
            }
            isRestoringFromUrl = false;
        }

        // Apply ComboBox-driven filter
        applyVersionFilter();

        getDataProvider().refreshAll();

        // Sync header title/avatar to the current selection (also covers re-navigation via updateUrlParameters)
        updateHeaderForSelection();
        updateAgentContext();
    }

    /**
     * Updates the header title text and avatar to reflect the current product-selector state.
     * <ul>
     *   <li>Exactly one product selected → show that product's avatar and name.</li>
     *   <li>Zero or multiple products selected → hide avatar and show "Versions".</li>
     * </ul>
     */
    private void updateHeaderForSelection() {
        if (getHeaderPageTitle() == null || headerAvatar == null) {
            return;
        }
        if (selectedProducts.size() == 1) {
            Product single = selectedProducts.iterator().next();
            getHeaderPageTitle().setText(single.getName());
            if (single.getLightAvatarHash() != null && !single.getLightAvatarHash().isEmpty()) {
                boolean isDark = UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK);
                headerAvatar.setSrc(single.getAvatarUrl(isDark));
                headerAvatar.setVisible(true);
            } else {
                headerAvatar.setVisible(false);
            }
            if (single.getLightHeaderHash() != null && !single.getLightHeaderHash().isEmpty()) {
                setSmartHeaderBackgroundUrls(single.getHeaderUrl(false), single.getHeaderUrl(true));
            } else {
                setSmartHeaderBackgroundUrls(null, null);
            }
        } else {
            getHeaderPageTitle().setText("Versions");
            headerAvatar.setVisible(false);
            setSmartHeaderBackgroundUrls(null, null);
        }
    }

    private void updateAgentContext() {
        // Describe only the live selector state; the navigation productId from the URL may be stale.
        String context = "The user is viewing the version list";
        if (selectedProducts.isEmpty()) {
            context += ". The visible versions are not restricted by the product selector (versions of all products are shown).";
        } else {
            String selectedProductNames = selectedProducts.stream()
                    .map(product -> product.getName() + " (productId=" + product.getId() + ")")
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .collect(Collectors.joining(", "));
            context += ". The visible versions are filtered to these products: " + selectedProductNames + ".";
        }
        if (selectedProducts.size() == 1) {
            context += " Use productId=" + selectedProducts.iterator().next().getId() + " when calling createVersion or another version tool that requires a productId.";
        } else {
            context += " If a version tool requires a productId, ask the user which product to use unless it is clear from the request.";
        }
        String viewContext = context;
        MainLayout.findParent(this)
                .filter(MainLayout.class::isInstance)
                .map(MainLayout.class::cast)
                .ifPresent(mainLayout -> mainLayout.setViewContext(viewContext));
    }

    /**
     * Pushes the current {@code product} and selected {@code versions} into the URL
     * so that the filter state survives browser refresh and can be bookmarked.
     * No-op while restoring state from a URL to prevent feedback loops.
     */
    private void updateUrlParameters() {
        if (isRestoringFromUrl) {
            return;
        }
        Map<String, String> params = new HashMap<>();
        if (productId != null) {
            params.put("product", String.valueOf(productId));
        }
        // Always write the key — empty string signals "user intentionally cleared".
        String productIds = selectedProducts.stream()
                .map(p -> String.valueOf(p.getId()))
                .collect(Collectors.joining(","));
        params.put("products", productIds);
        getUI().ifPresent(ui -> ui.navigate(VersionListView.class, QueryParameters.simple(params)));
    }
}
