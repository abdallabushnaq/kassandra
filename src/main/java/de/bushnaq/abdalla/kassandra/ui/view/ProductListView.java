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
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.router.*;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.AvatarService;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.ProductAclEntry;
import de.bushnaq.abdalla.kassandra.rest.api.*;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.AbstractMainGrid;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.dialog.ConfirmDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.ProductDialog;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Route(value = "product-list", layout = MainLayout.class)
@PageTitle("Product List Page")
@Menu(order = 1, icon = "vaadin:factory", title = "Products")
@PermitAll
@RolesAllowed({"USER", "ADMIN"})
public class ProductListView extends AbstractMainGrid<Product> implements AfterNavigationObserver {
    public static final  String                 CREATE_PRODUCT_BUTTON             = "create-product-button";
    public static final  String                 MENU_ITEM_ID                      = "/product-list";
    public static final  String                 PRODUCT_AI_PANEL_BUTTON           = MainLayout.ID_AI_PANEL_BUTTON;
    public static final  String                 PRODUCT_GLOBAL_FILTER             = "product-global-filter";
    /**
     * Stable ID of the Products help button.
     */
    public static final  String                 PRODUCT_HELP_BUTTON               = "product-help-button";
    public static final  String                 PRODUCT_GRID                      = "product-grid";
    public static final  String                 PRODUCT_GRID_ACCESS_PREFIX        = "product-grid-access-";
    public static final  String                 PRODUCT_GRID_DELETE_BUTTON_PREFIX = "product-grid-delete-button-prefix-";
    public static final  String                 PRODUCT_GRID_EDIT_BUTTON_PREFIX   = "product-grid-edit-button-prefix-";
    public static final  String                 PRODUCT_GRID_NAME_PREFIX          = "product-grid-name-";
    public static final  String                 PRODUCT_LIST_PAGE_TITLE           = "product-list-page-title";
    public static final  String                 PRODUCT_ROW_COUNTER               = "product-row-counter";
    public static final  String                 ROUTE                             = "product-list";
    private final        AvatarService          avatarService;
    private final        ProductAclApi          productAclApi;
    private final        ProductApi             productApi;
    private final        StableDiffusionService stableDiffusionService;
    private final        UndoRedoApi            undoRedoApi;
    private final        UserApi                userApi;
    private final        UserGroupApi           userGroupApi;

    public ProductListView(ProductApi productApi, ProductAclApi productAclApi, UndoRedoApi undoRedoApi, UserApi userApi,
                           UserGroupApi userGroupApi,
                           Clock clock, AiFilterService aiFilterService, JsonMapper mapper,
                           AvatarService avatarService,
                           StableDiffusionService stableDiffusionService) {
        super(clock);
        this.productApi             = productApi;
        this.productAclApi          = productAclApi;
        this.undoRedoApi            = undoRedoApi;
        this.userApi                = userApi;
        this.userGroupApi           = userGroupApi;
        this.avatarService          = avatarService;
        this.stableDiffusionService = stableDiffusionService;

        // Build the smart header
        add(
                createSmartHeader(
                        "Products",
                        PRODUCT_LIST_PAGE_TITLE,
                        (Image) null,
                        CREATE_PRODUCT_BUTTON,
                        () -> openProductDialog(null),
                        PRODUCT_ROW_COUNTER,
                        PRODUCT_GLOBAL_FILTER,
                        aiFilterService, mapper, "Product"
                )
        );

        HelpDrawer helpDrawer = new HelpDrawer("Products", "help/product-list.md", true);
        getSmartHeader().setHelpButton(helpDrawer.createToggleButton(PRODUCT_HELP_BUTTON));
        add(helpDrawer);

        add(getGridPanelWrapper());
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        MainLayout.findParent(this)
                .ifPresent(component -> {
                    if (component instanceof MainLayout mainLayout) {
                        mainLayout.getChatAgentPanel().setOnAiReply(this::refreshGrid);
                        mainLayout.setActiveProductIds(productApi.getAll().stream()
                                .filter(product -> !DefaultEntitiesInitializer.DEFAULT_NAME.equals(product.getName()))
                                .map(Product::getId)
                                .toList());
                        mainLayout.setHistoryProductIds(undoRedoApi.historyProductIds());
                        mainLayout.getBreadcrumbs().clear();
                        mainLayout.getBreadcrumbs().addItem("Products", ProductListView.class);
                    }
                });

        refreshGrid();
    }

    private void confirmDelete(Product product) {
        String message = "Are you sure you want to delete product \"" + product.getName() + "\"?";
        ConfirmDialog dialog = new ConfirmDialog(
                "Confirm Delete",
                message,
                "Delete",
                () -> {
                    productApi.deleteById(product.getId());
                    refreshGrid();
                    Notification.show("Product deleted", 3000, Notification.Position.BOTTOM_START);
                }
        );
        dialog.open();
    }

    /**
     * Creates a searchable text string from a Product for global filtering
     */
    private String getSearchableText(Product product) {
        if (product == null) return "";

        StringBuilder searchText = new StringBuilder();

        if (product.getKey() != null) {
            searchText.append(product.getKey()).append(" ");
        }

        if (product.getName() != null) {
            searchText.append(product.getName()).append(" ");
        }

        DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG)
                .withZone(Clock.systemDefaultZone().getZone())
                .withLocale(getLocale());

        if (product.getCreated() != null) {
            searchText.append(dateTimeFormatter.format(product.getCreated())).append(" ");
        }

        if (product.getUpdated() != null) {
            searchText.append(dateTimeFormatter.format(product.getUpdated())).append(" ");
        }

        return searchText.toString().trim();
    }

    protected void initGrid(Clock clock) {
        DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG).withZone(clock.getZone()).withLocale(getLocale());

        getGrid().setId(PRODUCT_GRID);

        getGrid().addItemClickListener(event -> {
            Product             selectedProduct = event.getItem();
            Map<String, String> params          = new HashMap<>();
            params.put("product", String.valueOf(selectedProduct.getId()));
            UI.getCurrent().navigate(VersionListView.class, QueryParameters.simple(params));
        });

        {
            Grid.Column<Product> keyColumn = getGrid().addColumn(Product::getKey);
            VaadinUtil.addSimpleHeader(keyColumn, "Key", VaadinIcon.KEY);
        }
        {
            Grid.Column<Product> avatarColumn = getGrid().addColumn(new ComponentRenderer<>(product -> {
                com.vaadin.flow.component.html.Image avatar = new com.vaadin.flow.component.html.Image();
                avatar.setWidth("24px");
                avatar.setHeight("24px");
                avatar.getStyle()
                        .set("border-radius", "var(--lumo-border-radius)")
                        .set("object-fit", "cover")
                        .set("display", "block")
                        .set("margin", "0")
                        .set("padding", "0");
                boolean isDark = UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK);
                avatar.setSrc(product.getAvatarUrl(isDark));
                avatar.setAlt(product.getName());
                return avatar;
            }));
            avatarColumn.setWidth("48px");
            avatarColumn.setFlexGrow(0);
            avatarColumn.setHeader("");
        }
        {
            Grid.Column<Product> nameColumn = getGrid().addColumn(new ComponentRenderer<>(product -> {
                Div div = new Div();
                div.add(product.getName());
                div.setId(PRODUCT_GRID_NAME_PREFIX + product.getName());
                return div;
            }));
            nameColumn.setComparator((product1, product2) ->
                    product1.getName().compareToIgnoreCase(product2.getName()));
            VaadinUtil.addSimpleHeader(nameColumn, "Name", VaadinIcon.CUBE);
        }
        {
            Grid.Column<Product> aclColumn = getGrid().addColumn(new ComponentRenderer<>(product -> {
                List<ProductAclEntry> aclEntries = productAclApi.getAcl(product.getId());

                if (aclEntries.isEmpty()) {
                    Span badge = new Span("Owner only");
                    badge.getStyle()
                            .set("display", "inline-block")
                            .set("padding", "2px 8px")
                            .set("border-radius", "12px")
                            .set("background-color", "var(--lumo-contrast-10pct)")
                            .set("font-size", "var(--lumo-font-size-s)")
                            .set("color", "var(--lumo-secondary-text-color)");
                    return badge;
                }

                long userCount  = aclEntries.stream().filter(ProductAclEntry::isUserEntry).count();
                long groupCount = aclEntries.stream().filter(ProductAclEntry::isGroupEntry).count();

                HorizontalLayout layout = new HorizontalLayout();
                layout.setId(PRODUCT_GRID_ACCESS_PREFIX + product.getName());
                layout.setSpacing(true);
                layout.setPadding(false);
                layout.getStyle().set("flex-wrap", "wrap");

                if (userCount > 0) {
                    Span userBadge = new Span(userCount + " " + (userCount == 1 ? "user" : "users"));
                    userBadge.getElement().getThemeList().add("badge");
                    userBadge.getStyle()
                            .set("display", "inline-block")
                            .set("padding", "2px 8px")
                            .set("border-radius", "12px")
                            .set("background-color", "var(--lumo-primary-color-10pct)")
                            .set("color", "var(--lumo-primary-text-color)")
                            .set("font-size", "var(--lumo-font-size-s)")
                            .set("font-weight", "500");
                    layout.add(userBadge);
                }

                if (groupCount > 0) {
                    Span groupBadge = new Span(groupCount + " " + (groupCount == 1 ? "group" : "groups"));
                    groupBadge.getElement().getThemeList().add("badge");
                    groupBadge.getStyle()
                            .set("display", "inline-block")
                            .set("padding", "2px 8px")
                            .set("border-radius", "12px")
                            .set("background-color", "var(--lumo-success-color-10pct)")
                            .set("color", "var(--lumo-success-text-color)")
                            .set("font-size", "var(--lumo-font-size-s)")
                            .set("font-weight", "500");
                    layout.add(groupBadge);
                }

                return layout;
            }));
            VaadinUtil.addSimpleHeader(aclColumn, "Access", VaadinIcon.LOCK);
        }
        {
            Grid.Column<Product> createdColumn = getGrid().addColumn(product -> dateTimeFormatter.format(product.getCreated()));
            VaadinUtil.addSimpleHeader(createdColumn, "Created", VaadinIcon.CALENDAR);
        }
        {
            Grid.Column<Product> updatedColumn = getGrid().addColumn(product -> dateTimeFormatter.format(product.getUpdated()));
            VaadinUtil.addSimpleHeader(updatedColumn, "Updated", VaadinIcon.CALENDAR);
        }
        VaadinUtil.addActionColumn(
                getGrid(),
                PRODUCT_GRID_EDIT_BUTTON_PREFIX,
                PRODUCT_GRID_DELETE_BUTTON_PREFIX,
                Product::getName,
                this::openProductDialog,
                this::confirmDelete
        );
    }

    private void openProductDialog(Product product) {
        ProductDialog dialog = new ProductDialog(product, avatarService, stableDiffusionService, productApi, productAclApi, userApi, userGroupApi);
        dialog.addOpenedChangeListener(event -> {
            if (!event.isOpened()) {
                refreshGrid();
            }
        });
        dialog.open();
    }

    private void refreshGrid() {
        getDataProvider().getItems().clear();
        productApi.getAll().stream()
                .filter(p -> !DefaultEntitiesInitializer.DEFAULT_NAME.equals(p.getName()))
                .forEach(p -> getDataProvider().getItems().add(p));
        getDataProvider().refreshAll();
        getGrid().getDataProvider().refreshAll();
        getUI().ifPresent(ui -> ui.push());
    }

}
