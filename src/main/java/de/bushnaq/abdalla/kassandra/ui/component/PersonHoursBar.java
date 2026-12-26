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

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.service.insights.PersonHours;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;

/**
 * Shows the planned and the available hours of one person.
 */
public class PersonHoursBar extends Div {

    /**
     * Creates the bar.
     *
     * @param hours the hours of the person
     */
    public PersonHoursBar(PersonHours hours) {
        addClassName("person-hours");
        setClassName("person-hours-late", hours.isTooMuch());
        Image avatar = new Image(hours.user().getAvatarUrl(UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK)), "");
        Span  name   = new Span(hours.user().getName());
        name.addClassName("person-hours-name");
        Span numbers = new Span(SprintKeyNumbers.formatHours(hours.planned()) + " of " + SprintKeyNumbers.formatHours(hours.available()));
        Div  header  = new Div(avatar, name, numbers);
        header.addClassName("person-hours-header");

        double part = hours.available().isZero() ? 1 : Math.min(1, (double) hours.planned().toSeconds() / hours.available().toSeconds());
        Div    fill = new Div();
        fill.getStyle().set("width", Math.round(100 * part) + "%");
        Div bar = new Div(fill);
        bar.addClassName("person-hours-bar");
        Div note = new Div(hours.describe());
        note.addClassName("person-hours-note");
        add(header, bar, note);
    }
}
