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

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Nav;
import com.vaadin.flow.component.textfield.IntegerField;

import java.util.function.IntConsumer;

/**
 * Lets the user move through the pages of a long list: Previous, up to ten page numbers, and Next. If there are more pages, a
 * field jumps to any of them.
 */
public class PageNavigation extends Nav {
    /** Identifier of the button that opens the next page. */
    public static final  String JUMP_FIELD_ID      = "page-navigation-jump";
    public static final  String NEXT_BUTTON_ID     = "page-navigation-next";
    /** Prefix of the page buttons, followed by the page number, starting with 1. */
    public static final  String PAGE_BUTTON_PREFIX = "page-navigation-page-";
    public static final  String PREVIOUS_BUTTON_ID = "page-navigation-previous";
    private static final int    MAX_NUMBERS        = 10;

    private final IntConsumer onPage;

    /**
     * Creates an empty navigation, {@link #show} fills it.
     *
     * @param label  what the pages belong to, for screen readers
     * @param onPage called with the index of the page that the user has chosen, starting with 0
     */
    public PageNavigation(String label, IntConsumer onPage) {
        this.onPage = onPage;
        setAriaLabel(label);
        addClassName("page-navigation");
    }

    private Button createButton(String text, String id, int page) {
        Button button = new Button(text, event -> onPage.accept(page));
        button.setId(id);
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        return button;
    }

    /**
     * Finds the first page number to show. The current page stays in the middle as long as there are pages on both sides.
     *
     * @param page  index of the current page
     * @param count number of pages
     * @return index of the first page with a number
     */
    static int findFirst(int page, int count) {
        return Math.max(0, Math.min(page - MAX_NUMBERS / 2, count - MAX_NUMBERS));
    }

    /**
     * Shows the numbers around the current page.
     *
     * @param page  index of the current page, starting with 0
     * @param count number of pages
     */
    public void show(int page, int count) {
        removeAll();
        setVisible(count > 1);
        if (page > 0) {
            add(createButton("Previous", PREVIOUS_BUTTON_ID, page - 1));
        }
        int first = findFirst(page, count);
        for (int index = first; index < Math.min(count, first + MAX_NUMBERS); index++) {
            Button button = createButton(String.valueOf(index + 1), PAGE_BUTTON_PREFIX + (index + 1), index);
            button.setAriaLabel("Page " + (index + 1));
            if (index == page) {
                button.addClassName("page-navigation-current");
                button.getElement().setAttribute("aria-current", "page");
            }
            add(button);
        }
        if (page < count - 1) {
            add(createButton("Next", NEXT_BUTTON_ID, page + 1));
        }
        if (count > MAX_NUMBERS) {
            add(createJumpField(count));
        }
    }

    private IntegerField createJumpField(int count) {
        IntegerField field = new IntegerField();
        field.setId(JUMP_FIELD_ID);
        field.setPlaceholder("Page");
        field.setAriaLabel("Go to page, 1 to " + count);
        field.setMin(1);
        field.setMax(count);
        field.setI18n(new IntegerField.IntegerFieldI18n().setMinErrorMessage("1 to " + count).setMaxErrorMessage("1 to " + count)
                .setBadInputErrorMessage("1 to " + count));
        field.addValueChangeListener(event -> {
            if (event.getValue() != null && event.getValue() >= 1 && event.getValue() <= count) {
                onPage.accept(event.getValue() - 1);
            }
        });
        return field;
    }
}
