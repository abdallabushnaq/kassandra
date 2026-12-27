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

package de.bushnaq.abdalla.kassandra.ui.dialog;

import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.value.ValueChangeMode;
import de.bushnaq.abdalla.kassandra.dto.Version;

/**
 * A reusable dialog for creating and editing versions.
 */
public class VersionDialog extends FormDialog {
    /** Stable ID of the dialog help button. */
    public static final String HELP_BUTTON_ID = "version-dialog-help-button";

    public static final String          CANCEL_BUTTON      = "cancel-version-button";
    public static final String          CONFIRM_BUTTON     = "save-version-button";
    public static final String          VERSION_DIALOG     = "version-dialog";
    public static final String          VERSION_NAME_FIELD = "version-name-field";
    private final       Binder<Version> binder;
    private final       boolean         isEditMode;
    private final       TextField       nameField;
    private final       SaveCallback    saveCallback;
    private final       Version         version;

    /**
     * Creates a dialog for creating or editing a version.
     *
     * @param version      The version to edit, or null for creating a new version
     * @param saveCallback Callback that receives the version with updated values and a reference to this dialog
     */
    public VersionDialog(Version version, SaveCallback saveCallback) {
        super(VERSION_DIALOG, version != null ? "Edit version" : "New version", "help/version-dialog.md", HELP_BUTTON_ID);
        this.version      = version;
        this.saveCallback = saveCallback;
        isEditMode        = version != null;
        this.binder       = new Binder<>(Version.class);

        nameField = new TextField("Name");
        nameField.setId(VERSION_NAME_FIELD);
        nameField.setValueChangeMode(ValueChangeMode.EAGER);
        binder.forField(nameField).asRequired("Give the version a name").withValidator(name -> !name.isBlank(), "Give the version a name").bind(Version::getName, Version::setName);

        addFields(nameField);
        setButtons("Save", CONFIRM_BUTTON, "Cancel", CANCEL_BUTTON, this::save);
        binder.readBean(isEditMode ? version : new Version());
        setFirstField(nameField);
    }

    private void save() {
        if (!check(binder)) {
            return;
        }

        Version versionToSave;
        if (isEditMode) {
            versionToSave = version;
            versionToSave.setName(nameField.getValue().trim());
        } else {
            versionToSave = new Version();
            versionToSave.setName(nameField.getValue().trim());
        }

        // Call the save callback with the version and a reference to this dialog
        saveCallback.save(versionToSave, this);
    }

    /**
     * Sets an error message on the version name field.
     *
     * @param errorMessage The error message to display, or null to clear the error
     */
    public void setNameFieldError(String errorMessage) {
        setFieldError(nameField, errorMessage);
    }

    /**
     * Functional interface for the save callback that receives both the version and a reference to this dialog
     */
    @FunctionalInterface
    public interface SaveCallback {
        void save(Version version, VersionDialog dialog);
    }
}
