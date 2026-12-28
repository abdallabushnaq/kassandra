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

import de.bushnaq.abdalla.kassandra.ui.component.EntryCard;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AnonymousAllowed;
import de.bushnaq.abdalla.kassandra.dao.OidcProviderDAO;
import de.bushnaq.abdalla.kassandra.service.OidcProviderService;
import de.bushnaq.abdalla.kassandra.service.SecurityConfigurationService;

import java.util.List;


/**
 * Login view that lets users choose from the currently enabled OIDC providers.
 */
@Route(LoginView.ROUTE)
@PageTitle("Login | Kassandra")
@AnonymousAllowed
public class LoginView extends Div implements BeforeEnterObserver {

    /**
     * Identifier of the login view root component.
     */
    public static final String LOGIN_VIEW = "login-view";
    /**
     * Identifier used for the sole provider button to preserve existing UI test integration.
     */
    public static final String OIDC_LOGIN_BUTTON = "oidc-login-button";
    /**
     * Identifier of the provider selector shown when more than one provider is enabled.
     */
    public static final String OIDC_PROVIDER_SELECTOR = "oidc-provider-selector";
    /**
     * Identifier of the sign-in action shown with the multi-provider selector.
     */
    public static final String OIDC_PROVIDER_SIGN_IN_BUTTON = "oidc-provider-sign-in-button";
    /**
     * Identifier of the link that opens the first-run setup wizard.
     */
    public static final String SETUP_LINK        = "setup-link";
    /**
     * The public login route.
     */
    public static final String ROUTE      = "login";

    /**
     * Identifier of the message after a failed sign-in.
     */
    public static final String ERROR_ID   = "login-error";

    private final Paragraph failed = new Paragraph("Signing in did not work. Please try again.");

    /**
     * Creates the dynamic provider selection page.
     *
     * @param oidcProviderService provider configuration service
     */
    public LoginView(OidcProviderService oidcProviderService, SecurityConfigurationService securityConfigurationService) {
        addClassName("entry-page");
        EntryCard card = new EntryCard("Sign in", "Use the account of your organization.");
        card.setId(LOGIN_VIEW);
        failed.setId(ERROR_ID);
        failed.getElement().setAttribute("role", "alert");
        failed.setVisible(false);
        card.add(failed);
        addProviders(card, oidcProviderService, securityConfigurationService);
        add(card);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent beforeEnterEvent) {
        failed.setVisible(beforeEnterEvent.getLocation().getQueryParameters().getParameters().containsKey("error"));
    }

    private Anchor createProviderButton(OidcProviderDAO provider) {
        Anchor loginButton = new Anchor("/oauth2/authorization/" + provider.getRegistrationId(),
                "Sign in with " + provider.getDisplayName());
        loginButton.setRouterIgnore(true);
        loginButton.setId(OIDC_LOGIN_BUTTON);
        loginButton.addClassName("entry-card-button");
        return loginButton;
    }

    private void addProviderSelection(EntryCard container, List<OidcProviderDAO> providers) {
        ComboBox<OidcProviderDAO> providerSelector = new ComboBox<>("Login provider");
        providerSelector.setId(OIDC_PROVIDER_SELECTOR);
        providerSelector.setItems(providers);
        providerSelector.setItemLabelGenerator(OidcProviderDAO::getDisplayName);
        providerSelector.setWidthFull();

        Anchor signIn = new Anchor();
        signIn.setText("Sign in");
        signIn.setRouterIgnore(true);
        signIn.setId(OIDC_PROVIDER_SIGN_IN_BUTTON);
        signIn.getElement().setAttribute("aria-disabled", "true");
        signIn.addClassName("entry-card-button");
        providerSelector.addValueChangeListener(event -> {
            OidcProviderDAO provider = event.getValue();
            boolean selected = provider != null;
            signIn.setHref(selected ? "/oauth2/authorization/" + provider.getRegistrationId() : null);
            signIn.getElement().setAttribute("aria-disabled", Boolean.toString(!selected));
        });
        container.add(providerSelector, signIn);
    }

    private void addProviders(EntryCard container, OidcProviderService oidcProviderService, SecurityConfigurationService securityConfigurationService) {
        List<OidcProviderDAO> providers = oidcProviderService.getProviders().stream()
                .filter(OidcProviderDAO::isEnabled)
                .toList();
        if (providers.size() == 1) {
            container.add(createProviderButton(providers.getFirst()));
        } else if (providers.size() > 1) {
            addProviderSelection(container, providers);
        }
        if (providers.isEmpty()) {
            Anchor setupLink = new Anchor("/ui/" + SetupView.ROUTE, "Set up Kassandra");
            setupLink.setRouterIgnore(true);
            setupLink.setId(SETUP_LINK);
            container.add(new Paragraph("No sign-in provider has been configured yet."), setupLink);
        }
        if (securityConfigurationService.hasRecoveryCredential()) {
            Anchor recoveryLink = new Anchor("/ui/" + RecoveryView.ROUTE, "Use the recovery account");
            recoveryLink.setRouterIgnore(true);
            container.add(recoveryLink);
        }
    }
}
