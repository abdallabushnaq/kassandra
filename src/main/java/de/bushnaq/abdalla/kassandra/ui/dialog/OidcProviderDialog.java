/*
 *
 * Copyright (C) 2026-2026 Abdalla Bushnaq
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

package de.bushnaq.abdalla.kassandra.ui.dialog;

import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import de.bushnaq.abdalla.kassandra.rest.api.OidcProviderApi;
import de.bushnaq.abdalla.kassandra.dto.OidcProviderCreateRequest;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Adds a provider that people can use to sign in. */
public class OidcProviderDialog extends FormDialog {
    public static final String CANCEL_BUTTON          = "identity-provider-cancel-button";
    public static final String CLIENT_ID_FIELD_ID     = "identity-provider-client-id";
    public static final String CLIENT_SECRET_FIELD_ID = "identity-provider-client-secret";
    public static final String CONFIRM_BUTTON         = "identity-provider-save-button";
    /** Stable ID of the dialog help button. */
    public static final String HELP_BUTTON_ID         = "identity-provider-dialog-help-button";
    public static final String ISSUER_FIELD_ID        = "identity-provider-issuer";
    public static final String NAME_FIELD_ID          = "identity-provider-name";
    public static final String PROVIDER_DIALOG        = "identity-provider-dialog";
    public static final String SCOPES_FIELD_ID        = "identity-provider-scopes";

    private final TextField       clientId     = new TextField("Client ID");
    private final PasswordField   clientSecret = new PasswordField("Client secret");
    private final TextField       displayName  = new TextField("Name");
    private final TextField       issuerUri    = new TextField("Issuer URI");
    private final OidcProviderApi oidcProviderApi;
    private final Runnable        onSaved;
    private final TextField       scopes       = new TextField("Scopes");

    /**
     * Creates the dialog.
     *
     * @param oidcProviderApi saves the provider
     * @param onSaved         called after the provider was added
     */
    public OidcProviderDialog(OidcProviderApi oidcProviderApi, Runnable onSaved) {
        super(PROVIDER_DIALOG, "Add login provider", "help/oidc-provider-dialog.md", HELP_BUTTON_ID);
        this.oidcProviderApi = oidcProviderApi;
        this.onSaved         = onSaved;
        displayName.setId(NAME_FIELD_ID);
        displayName.setHelperText("Shown on the sign-in page");
        issuerUri.setId(ISSUER_FIELD_ID);
        issuerUri.setHelperText("Kassandra checks this address before saving");
        clientId.setId(CLIENT_ID_FIELD_ID);
        clientSecret.setId(CLIENT_SECRET_FIELD_ID);
        clientSecret.setHelperText("Stored encrypted and never shown again");
        scopes.setId(SCOPES_FIELD_ID);
        scopes.setValue("openid,profile,email");
        addFields(displayName, issuerUri, clientId, clientSecret, scopes);
        setFirstField(displayName);
        setButtons("Add", CONFIRM_BUTTON, "Cancel", CANCEL_BUTTON, this::save);
    }

    private void save() {
        boolean valid = true;
        for (TextField field : List.of(displayName, issuerUri, clientId)) {
            boolean empty = field.getValue().isBlank();
            setFieldError(field, empty ? "Enter a value" : null);
            valid &= !empty;
        }
        if (!valid) {
            return;
        }
        OidcProviderCreateRequest request = new OidcProviderCreateRequest();
        request.setDisplayName(displayName.getValue());
        request.setIssuerUri(issuerUri.getValue());
        request.setClientId(clientId.getValue());
        request.setClientSecret(clientSecret.getValue());
        request.setScopes(List.of(scopes.getValue().split(",")));
        try {
            oidcProviderApi.create(request);
            showSuccess("Login provider added");
            close();
            onSaved.run();
        } catch (IllegalArgumentException | IllegalStateException | ResponseStatusException e) {
            showDialogError(e instanceof ResponseStatusException status && status.getReason() != null ? status.getReason() : e.getMessage());
        }
    }
}
