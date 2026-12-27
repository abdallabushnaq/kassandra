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

import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.notification.NotificationVariant;
import de.bushnaq.abdalla.kassandra.ui.component.ButtonMenu;
import de.bushnaq.abdalla.kassandra.ui.dialog.ConfirmDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.OidcProviderDialog;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import de.bushnaq.abdalla.kassandra.dto.OidcProvider;
import de.bushnaq.abdalla.kassandra.rest.api.OidcProviderApi;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.SmartHeader;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.web.server.ResponseStatusException;


/**
 * Allows Kassandra administrators to manage trusted OIDC providers.
 */
@Route(value = OidcProviderManagementView.ROUTE, layout = MainLayout.class)
@PageTitle("Login providers")
@RolesAllowed("ADMIN")
public class OidcProviderManagementView extends Main {
    /** Identifier of the page help button. */
    public static final String HELP_BUTTON_ID = "identity-provider-help-button";
    /**
     * Identifier of the identity-provider page title.
     */
    public static final String PAGE_TITLE_ID = "identity-providers-page-title";

    /**
     * Identifier of the add-provider button.
     */
    public static final String ADD_BUTTON_ID          = "identity-provider-add-button";
    /**
     * Identifier of the providers grid.
     */
    public static final String GRID_ID                = "identity-providers-grid";
    /** Prefix of the button that opens the menu of a provider, followed by its ID. */
    public static final String MENU_BUTTON_PREFIX     = "identity-provider-menu-";
    /**
     * Prefix for provider enable/disable buttons, followed by the provider ID.
     */
    public static final String STATE_BUTTON_PREFIX    = "identity-provider-state-";
    /**
     * Prefix for provider delete buttons, followed by the provider ID.
     */
    public static final String DELETE_BUTTON_PREFIX   = "identity-provider-delete-";

    /**
     * Route for OIDC provider administration.
     */
    public static final String ROUTE = "identity-providers";

    private final Grid<OidcProvider> grid = new Grid<>(OidcProvider.class, false);
    private final OidcProviderApi    oidcProviderApi;

    /**
     * Creates the identity-provider management view.
     *
     * @param oidcProviderApi OIDC provider REST client
     */
    public OidcProviderManagementView(OidcProviderApi oidcProviderApi) {
        this.oidcProviderApi = oidcProviderApi;

        addClassNames("list-page", "audit-page");
        HelpDrawer  helpDrawer = new HelpDrawer("Login providers", "help/oidc-provider-management.md", true);
        SmartHeader header     = new SmartHeader("Login providers", PAGE_TITLE_ID, null);
        header.setId("page-header");
        header.setHelpButton(helpDrawer.createToggleButton(HELP_BUTTON_ID));
        Button add = new Button("Provider", VaadinIcon.PLUS.create(), event -> new OidcProviderDialog(this.oidcProviderApi, this::refreshGrid).open());
        add.setId(ADD_BUTTON_ID);
        add.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        header.addActions(add);
        configureGrid();
        add(header, grid, helpDrawer);
        refreshGrid();
    }

    private void change(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException | IllegalStateException | ResponseStatusException e) {
            Notification.show(e.getMessage(), 5000, Notification.Position.MIDDLE).addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
        refreshGrid();
    }

    private void configureGrid() {
        grid.setId(GRID_ID);
        grid.addClassName("list-table");
        grid.addThemeVariants(GridVariant.LUMO_NO_BORDER, GridVariant.LUMO_NO_ROW_BORDERS);
        grid.setAllRowsVisible(true);
        grid.addColumn(OidcProvider::getDisplayName).setHeader("Name").setWidth("180px").setFlexGrow(1);
        grid.addColumn(OidcProvider::getIssuerUri).setHeader("Address").setWidth("260px").setFlexGrow(3).setTooltipGenerator(OidcProvider::getIssuerUri)
                .setPartNameGenerator(provider -> "soft");
        grid.addColumn(provider -> provider.isEnabled() ? "Enabled" : "Disabled").setHeader("Status").setWidth("120px").setFlexGrow(0);
        grid.addComponentColumn(this::createMenu).setWidth("64px").setFlexGrow(0);
    }

    private Button createMenu(OidcProvider provider) {
        Button button = new Button(VaadinIcon.ELLIPSIS_DOTS_H.create());
        button.setId(MENU_BUTTON_PREFIX + provider.getId());
        button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        button.setAriaLabel("More for " + provider.getDisplayName());
        button.addClickListener(event -> {
            ButtonMenu menu = new ButtonMenu(button, "More for " + provider.getDisplayName());
            menu.addItem(provider.isEnabled() ? "Disable" : "Enable", STATE_BUTTON_PREFIX + provider.getId(),
                    () -> change(() -> {
                        if (provider.isEnabled()) {
                            oidcProviderApi.disable(provider.getId());
                        } else {
                            oidcProviderApi.enable(provider.getId());
                        }
                    }));
            menu.addItem("Delete", DELETE_BUTTON_PREFIX + provider.getId(), () -> new ConfirmDialog("Confirm delete",
                    "Nobody can sign in with \"" + provider.getDisplayName() + "\" any more. Delete it?", "Delete",
                    () -> change(() -> oidcProviderApi.deleteById(provider.getId()))).open());
            menu.openOnce();
        });
        return button;
    }

    private void refreshGrid() {
        grid.setItems(oidcProviderApi.getAll());
    }
}
