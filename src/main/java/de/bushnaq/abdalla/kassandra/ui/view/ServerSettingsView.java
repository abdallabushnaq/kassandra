/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.ui.view;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasEnabled;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import de.bushnaq.abdalla.kassandra.dto.ServerSetting;
import de.bushnaq.abdalla.kassandra.dto.ServerSettingTestResult;
import de.bushnaq.abdalla.kassandra.dto.ServerSettingUpdateRequest;
import de.bushnaq.abdalla.kassandra.rest.api.ServerSettingsApi;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.SmartHeader;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Provides a category-first administrator experience for persisted server settings.
 */
@Route(value = ServerSettingsView.ROUTE, layout = MainLayout.class)
@PageTitle("Server Settings")
@RolesAllowed("ADMIN")
public class ServerSettingsView extends Main {
    /** Identifier of the page help button. */
    public static final String HELP_BUTTON_ID = "server-settings-help-button";
    private final HelpDrawer helpDrawer = new HelpDrawer("Server Settings", "help/server-settings.md", true);
    private final Button helpButton = helpDrawer.createToggleButton(HELP_BUTTON_ID);
    private final SmartHeader header = new SmartHeader("Server Settings", PAGE_TITLE_ID, null);
    /**
     * Identifier of the server-settings page title.
     */
    public static final String PAGE_TITLE_ID           = "server-settings-page-title";
    /**
     * Prefix for category buttons, followed by the category key.
     */
    public static final String CATEGORY_BUTTON_PREFIX  = "server-settings-category-";
    /**
     * Prefix for category headings, followed by the category key.
     */
    public static final String CATEGORY_TITLE_PREFIX   = "server-settings-category-title-";
    /**
     * Prefix for category enablement checkboxes, followed by the category key.
     */
    public static final String CATEGORY_ENABLED_PREFIX = "server-settings-category-enabled-";
    /**
     * Identifier of the scrollable category details.
     */
    public static final String DETAILS_ID              = "server-settings-details";

    /**
     * Prefix for setting editors, followed by the setting key.
     */
    public static final String SETTING_FIELD_PREFIX = "server-setting-field-";
    /**
     * Prefix for setting save buttons, followed by the setting key.
     */
    public static final String SAVE_BUTTON_PREFIX   = "server-setting-save-";
    /**
     * Prefix for connection-test buttons, followed by the setting key.
     */
    public static final String TEST_BUTTON_PREFIX   = "server-setting-test-";
    /**
     * Prefix for stored-secret clearing buttons, followed by the setting key.
     */
    public static final String CLEAR_BUTTON_PREFIX  = "server-setting-clear-";

    /**
     * Route for server settings administration.
     */
    public static final String ROUTE = "server-settings";

    private       Div                 detail;
    private       String              selectedCategory;
    private final ServerSettingsApi   serverSettingsApi;
    private       List<ServerSetting> settings = List.of();

    /**
     * Creates the dynamically generated server settings view.
     *
     * @param serverSettingsApi settings REST client
     */
    public ServerSettingsView(ServerSettingsApi serverSettingsApi) {
        this.serverSettingsApi = serverSettingsApi;
        addClassNames("list-page", "settings-page");
        refresh();
    }

    private Component createCategoryRow(String category, List<ServerSetting> categorySettings) {
        ServerSetting categoryDefinition = categorySettings.getFirst();
        Button categoryButton = new Button(categoryDefinition.getCategoryLabel(), event -> {
            selectedCategory = category;
            render();
        });
        categoryButton.setId(CATEGORY_BUTTON_PREFIX + category);
        categoryButton.setIcon(VaadinIcon.valueOf(categoryDefinition.getCategoryIcon()).create());
        categoryButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        categoryButton.addClassName("settings-category");
        if (category.equals(selectedCategory)) {
            categoryButton.addClassName("settings-category-current");
            categoryButton.getElement().setAttribute("aria-current", "true");
        }
        return categoryButton;
    }

    private Component createEditor(ServerSetting setting, boolean categoryEnabled) {
        if ("BOOLEAN".equals(setting.getType())) {
            Checkbox field = new Checkbox();
            field.setValue(Boolean.parseBoolean(setting.getValue()));
            return saveRow(setting, field, () -> Boolean.toString(field.getValue()), categoryEnabled);
        }
        if ("LOG_LEVEL".equals(setting.getType()) || "TEXT".equals(setting.getType()) && !setting.getOptions().isEmpty()) {
            Select<String> field = new Select<>();
            field.setItems(setting.getOptions());
            field.setValue(setting.getValue());
            return saveRow(setting, field, field::getValue, categoryEnabled);
        }
        HasValue<?, String> field;
        if (setting.isSecret()) {
            PasswordField passwordField = new PasswordField();
            if (setting.isConfigured()) {
                passwordField.setPlaceholder("Configured; leave empty to retain");
            }
            field = passwordField;
        } else {
            TextField textField = new TextField();
            textField.setValue(setting.getValue() == null ? "" : setting.getValue());
            field = textField;
        }
        return saveRow(setting, (Component) field, field::getValue, categoryEnabled);
    }

    private Component createSetting(ServerSetting setting, boolean categoryEnabled) {
        Paragraph description = new Paragraph(setting.getDescription() + (setting.isRestartRequired() ? " Needs a restart." : ""));
        Div       row         = new Div(new H3(setting.getLabel()), description, createEditor(setting, categoryEnabled));
        row.addClassName("settings-row");
        if (!categoryEnabled) {
            row.addClassName("settings-disabled");
        }
        return row;
    }

    private Map<String, List<ServerSetting>> groupedSettings() {
        Map<String, List<ServerSetting>> result = new LinkedHashMap<>();
        for (ServerSetting setting : settings) {
            result.computeIfAbsent(setting.getCategoryKey(), ignored -> new ArrayList<>()).add(setting);
        }
        return result;
    }

    private void refresh() {
        settings = serverSettingsApi.getAll();
        render();
    }

    private void render() {
        removeAll();
        header.setHelpButton(helpButton);
        Div categories = new Div();
        categories.addClassName("settings-categories");
        groupedSettings().forEach((category, categorySettings) -> categories.add(createCategoryRow(category, categorySettings)));
        detail = new Div();
        detail.setId(DETAILS_ID);
        detail.addClassName("settings-details");
        Div content = new Div(categories, detail);
        content.addClassName("settings-content");
        add(header, content, helpDrawer);
        if (selectedCategory == null) {
            selectedCategory = "general";
        }
        renderDetail();
    }

    private void renderDetail() {
        detail.removeAll();
        settings.stream()
                .filter(setting -> selectedCategory.equals(setting.getCategoryKey()))
                .findFirst()
                .ifPresent(setting -> {
                    H2 title = new H2(setting.getCategoryLabel());
                    title.setId(CATEGORY_TITLE_PREFIX + selectedCategory);
                    Div heading = new Div(title);
                    heading.addClassName("settings-heading");
                    if (setting.isCategoryAllowDisable()) {
                        Checkbox enabled = new Checkbox("Enabled", setting.isCategoryEnabled());
                        enabled.setId(CATEGORY_ENABLED_PREFIX + selectedCategory);
                        enabled.addValueChangeListener(event -> updateCategoryEnabled(selectedCategory, event.getValue()));
                        heading.add(enabled);
                    }
                    detail.add(heading);
                });
        settings.stream()
                .filter(setting -> selectedCategory.equals(setting.getCategoryKey()))
                .forEach(setting -> detail.add(createSetting(setting, setting.isCategoryEnabled())));
        updateAgentContext();
    }

    private void updateAgentContext() {
        String category = settings.stream()
                .filter(setting -> selectedCategory.equals(setting.getCategoryKey()))
                .map(ServerSetting::getCategoryLabel)
                .findFirst()
                .orElse(selectedCategory);
        MainLayout.findParent(this)
                .filter(MainLayout.class::isInstance)
                .map(MainLayout.class::cast)
                .ifPresent(mainLayout -> mainLayout.setViewContext(
                        "The user is viewing the server settings category '" + category + "'. Secret setting values are not included in this context."));
    }

    private Component saveRow(ServerSetting setting, Component field, java.util.function.Supplier<String> value, boolean categoryEnabled) {
        field.setId(SETTING_FIELD_PREFIX + setting.getKey());
        Button save = new Button("Save", event -> save(setting, value.get(), false));
        save.setId(SAVE_BUTTON_PREFIX + setting.getKey());
        if (field instanceof HasEnabled enabledField) {
            enabledField.setEnabled(categoryEnabled);
        }
        save.setEnabled(categoryEnabled);
        Div result = new Div(field, save);
        result.addClassName("settings-editor");
        if (setting.isTestable()) {
            Button test = new Button("Test connection", event -> test(setting, value.get()));
            test.setId(TEST_BUTTON_PREFIX + setting.getKey());
            test.setEnabled(categoryEnabled);
            result.add(test);
        }
        if (setting.isSecret() && setting.isConfigured()) {
            Button clear = new Button("Clear stored secret", event -> save(setting, "", true));
            clear.setId(CLEAR_BUTTON_PREFIX + setting.getKey());
            clear.setEnabled(categoryEnabled);
            result.add(clear);
        }
        return result;
    }

    private void save(ServerSetting setting, String value, boolean clearSecret) {
        try {
            ServerSettingUpdateRequest request = new ServerSettingUpdateRequest();
            request.setClearSecret(clearSecret);
            request.setValue(value);
            ServerSetting saved = serverSettingsApi.update(setting.getKey(), request);
            Notification.show(saved.isRestartRequired() ? "Saved. Restart Kassandra to apply this setting." : "Setting saved.", 5000, Notification.Position.BOTTOM_END);
            refresh();
        } catch (IllegalArgumentException | ResponseStatusException e) {
            Notification.show(e.getMessage(), 5000, Notification.Position.MIDDLE);
        }
    }

    private void updateCategoryEnabled(String category, boolean enabled) {
        try {
            serverSettingsApi.updateCategoryEnabled(category, enabled);
            refresh();
        } catch (IllegalArgumentException | ResponseStatusException e) {
            Notification.show(e.getMessage(), 5000, Notification.Position.MIDDLE);
        }
    }

    private void test(ServerSetting setting, String value) {
        try {
            ServerSettingUpdateRequest request = new ServerSettingUpdateRequest();
            request.setValue(value);
            ServerSettingTestResult result       = serverSettingsApi.test(setting.getKey(), request);
            Notification            notification = Notification.show(result.getMessage(), 5000, Notification.Position.MIDDLE);
            notification.addThemeVariants(result.isSuccessful() ? NotificationVariant.LUMO_SUCCESS : NotificationVariant.LUMO_ERROR);
        } catch (IllegalArgumentException | ResponseStatusException e) {
            Notification notification = Notification.show(e.getMessage(), 5000, Notification.Position.MIDDLE);
            notification.addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }
}
