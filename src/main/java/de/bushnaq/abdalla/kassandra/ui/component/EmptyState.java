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

package de.bushnaq.abdalla.kassandra.ui.component;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;

/**
 * Takes the place of missing content. It says what is missing and offers the next step.
 */
public class EmptyState extends Div {
    /** Identifier of the message. */
    public static final String ID               = "empty-state";
    /** Prefix of the buttons, followed by their number. The first one is 1. */
    public static final String ID_ACTION_PREFIX = "empty-state-action-";
    private final       Div    actions          = new Div();

    /**
     * Creates a message without a button.
     *
     * @param title what is missing, or what to do first
     * @param text  explains it
     */
    public EmptyState(String title, String text) {
        setId(ID);
        addClassName("empty-state");
        actions.addClassName("empty-state-actions");
        add(new H3(title), new Paragraph(text), actions);
    }

    /**
     * Offers a next step. The first one gets the strong color.
     *
     * @param text   text of the button
     * @param action called after a click
     * @return this message
     */
    public EmptyState addAction(String text, Runnable action) {
        int    number = actions.getComponentCount() + 1;
        Button button = new Button(text, event -> action.run());
        button.setId(ID_ACTION_PREFIX + number);
        if (number == 1) {
            button.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        }
        actions.add(button);
        return this;
    }
}
