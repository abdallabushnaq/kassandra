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

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Span;

/**
 * A reusable dialog for confirming delete operations.
 */
public class ConfirmDialog extends FormDialog {

    public static final String CANCEL_BUTTON  = "cancel-confirm-button";
    public static final String CONFIRM_BUTTON = "confirm-button";
    public static final String CONFIRM_DIALOG = "confirm-dialog";

    /**
     * Creates a confirmation dialog for delete operations with a plain text message.
     *
     * @param title             The dialog title
     * @param message           The confirmation message to display
     * @param confirmButtonText Text for the delete/confirm button
     * @param action            Runnable to execute when confirmed
     */
    public ConfirmDialog(String title, String message, String confirmButtonText, Runnable action) {
        this(title, new Span(message), confirmButtonText, action);
    }

    /**
     * Creates a confirmation dialog for delete operations with a rich component as content.
     * Use this overload when the confirmation message contains multiple paragraphs or
     * other structured content.
     *
     * @param title             The dialog title
     * @param content           A Vaadin {@link Component} to use as the dialog body
     * @param confirmButtonText Text for the delete/confirm button
     * @param action            Runnable to execute when confirmed
     */
    public ConfirmDialog(String title, Component content, String confirmButtonText, Runnable action) {
        super(CONFIRM_DIALOG, title, null, null);
        addFields(content);
        setButtons(confirmButtonText, CONFIRM_BUTTON, "Cancel", CANCEL_BUTTON, () -> {
            action.run();
            close();
        }).addThemeVariants(ButtonVariant.LUMO_ERROR);
    }
}
