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

package de.bushnaq.abdalla.kassandra.ui.component;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.theme.lumo.Lumo;

/** The card in the middle of the pages that are shown before somebody is signed in: login, first setup and recovery. */
public class EntryCard extends Div {

    /**
     * Creates the card with the logo.
     *
     * @param title   what the user does here
     * @param text    one or two sentences about it
     * @param content fields and buttons
     */
    public EntryCard(String title, String text, Component... content) {
        addClassName("entry-card");
        // The style sheet shows the one that fits the theme
        Image logo = new Image("images/logo.svg", "Kassandra");
        logo.addClassNames("entry-card-logo", "for-light");
        Image darkLogo = new Image("images/logo-dark.svg", "Kassandra");
        darkLogo.addClassNames("entry-card-logo", "for-dark");
        Paragraph description = new Paragraph(text);
        description.addClassName("entry-card-text");
        add(logo, darkLogo, new H1(title), description);
        add(content);
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        // These pages have no switch for the theme, but follow the one that was chosen in this browser
        attachEvent.getUI().getPage().executeJs("return localStorage.getItem('theme') || ''").then(String.class, theme -> {
            if ("dark".equals(theme)) {
                attachEvent.getUI().getElement().getThemeList().add(Lumo.DARK);
            }
        });
    }
}
