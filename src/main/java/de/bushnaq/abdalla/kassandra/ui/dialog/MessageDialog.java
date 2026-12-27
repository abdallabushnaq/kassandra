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

import com.vaadin.flow.component.html.Span;

/**
 * Tells the user something that needs no decision.
 */
public class MessageDialog extends FormDialog {
    /** ID of the dialog. */
    public static final String MESSAGE_DIALOG = "message-dialog";

    /**
     * Creates the dialog.
     *
     * @param title    title of the dialog
     * @param message  the message
     * @param buttonId ID of the button that closes the dialog
     */
    public MessageDialog(String title, String message, String buttonId) {
        super(MESSAGE_DIALOG, title, null, null);
        addFields(new Span(message));
        setButtons("OK", buttonId, null, null, this::close);
    }
}
