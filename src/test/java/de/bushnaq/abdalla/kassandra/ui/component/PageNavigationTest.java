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

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Checks which page numbers are shown. */
class PageNavigationTest {
    private final List<Integer>  chosen     = new ArrayList<>();
    private final PageNavigation navigation = new PageNavigation("Pages", chosen::add);

    private String read() {
        return String.join(" ", navigation.getChildren().filter(Button.class::isInstance).map(Button.class::cast).map(Button::getText).toList());
    }

    private List<String> readCurrent() {
        return navigation.getChildren().map(Component::getElement).filter(element -> "page".equals(element.getAttribute("aria-current")))
                .map(element -> element.getText()).toList();
    }

    @Test
    void firstAndLastPageHaveOneDirection() {
        navigation.show(0, 3);
        assertEquals("1 2 3 Next", read());
        navigation.show(2, 3);
        assertEquals("Previous 1 2 3", read());
        assertEquals(List.of("3"), readCurrent());
    }

    @Test
    void numbersMoveWithTheCurrentPage() {
        navigation.show(4, 300);
        assertEquals("Previous 1 2 3 4 5 6 7 8 9 10 Next", read());
        navigation.show(149, 300);
        assertEquals("Previous 145 146 147 148 149 150 151 152 153 154 Next", read());
        assertEquals(List.of("150"), readCurrent());
        navigation.show(299, 300);
        assertEquals("Previous 291 292 293 294 295 296 297 298 299 300", read());
    }

    @Test
    void onePageNeedsNoNavigation() {
        navigation.show(0, 1);
        assertFalse(navigation.isVisible());
    }

    @Test
    void buttonsReportThePage() {
        navigation.show(1, 3);
        navigation.getChildren().map(Button.class::cast).forEach(Button::click);
        assertEquals(List.of(0, 0, 1, 2, 2), chosen);
    }
}
