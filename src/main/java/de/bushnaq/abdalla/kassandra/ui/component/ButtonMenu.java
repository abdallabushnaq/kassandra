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
import com.vaadin.flow.component.popover.Popover;
import com.vaadin.flow.component.popover.PopoverPosition;

/**
 * A small menu below a button. A choice closes it.
 */
public class ButtonMenu {
    private final Div     content = new Div();
    private final Popover popover = new Popover(content);
    private final Button  target;

    /**
     * Creates an empty menu.
     *
     * @param target the button that opens the menu
     * @param label  name of the menu for screen readers
     */
    public ButtonMenu(Button target, String label) {
        this.target = target;
        content.addClassName("button-menu");
        popover.setTarget(target);
        popover.setPosition(PopoverPosition.BOTTOM_END);
        popover.setAriaLabel(label);
        popover.setAutofocus(true);
    }

    /**
     * Adds a choice.
     *
     * @param text   its text
     * @param id     its identifier, or null
     * @param action what it does
     * @return the choice, for example to change its text later
     */
    public Button addItem(String text, String id, Runnable action) {
        Button item = new Button(text, event -> {
            popover.close();
            action.run();
        });
        if (id != null) {
            item.setId(id);
        }
        item.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        content.add(item);
        return item;
    }

    /**
     * Opens a menu that was made for this click. Later clicks need a new one, so a long table has no hidden menus.
     */
    public void openOnce() {
        popover.addOpenedChangeListener(event -> {
            if (!event.isOpened()) {
                popover.setTarget(null);
            }
        });
        popover.open();
    }

    /**
     * Gets the button that opens the menu.
     *
     * @return the button
     */
    public Button getTarget() {
        return target;
    }
}
