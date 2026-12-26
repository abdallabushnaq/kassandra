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

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Span;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the labels and the counter above the entries of a page.
 */
@Tag("UnitTest")
class FilterBarTest {
    private       FilterBar<String>  bar;
    private       int                changes;
    private final PageFilter<String> filter = new PageFilter<>("sprint", "sprints", Function.identity());

    private static Stream<Component> all(Component component) {
        return Stream.concat(Stream.of(component), component.getChildren().flatMap(FilterBarTest::all));
    }

    private Component find(String id) {
        return all(bar).filter(component -> component.getId().filter(id::equals).isPresent()).findFirst().orElseThrow();
    }

    private List<String> labels() {
        return all(bar).filter(component -> component.hasClassName("filter-label-text")).map(component -> ((Span) component).getText()).toList();
    }

    private void remove(String labelId) {
        ((Button) all(find(labelId)).filter(Button.class::isInstance).findFirst().orElseThrow()).click();
    }

    @BeforeEach
    void setUp() {
        UI.setCurrent(new UI());
        filter.addChoice("names", "Names", Function.identity());
        filter.setOptions("names", List.of(new PageFilter.Option("London", "London"), new PageFilter.Option("Rome", "Rome")));
        filter.setEntries(List.of("London", "Rome", "Paris"));
        bar = new FilterBar<>(filter);
        bar.setOnChange(() -> changes++);
    }

    @AfterEach
    void tearDown() {
        UI.setCurrent(null);
    }

    @Test
    void aiFilterReplacesTheText() {
        bar.setAiFilter(sentence -> name -> name.equals("Paris"));
        bar.applyText("london");
        bar.applyAi(" the capital of France ");
        assertEquals(List.of("the capital of France"), labels());
        assertEquals("1 of 3 sprints", ((Span) find(FilterBar.ID_COUNT)).getText());
        remove(FilterBar.ID_LABEL_PREFIX + "ai-0");
        assertEquals("3 sprints", ((Span) find(FilterBar.ID_COUNT)).getText());
    }

    @Test
    void labelsCanBeRemovedOneByOne() {
        filter.setSelected("names", List.of("London", "Rome"));
        bar.applyText("o");
        assertEquals(List.of("London", "Rome", "\"o\""), labels());
        assertTrue(find(FilterBar.ID_CLEAR_BUTTON).isVisible());
        assertEquals("2 of 3 sprints", ((Span) find(FilterBar.ID_COUNT)).getText());

        remove(FilterBar.ID_LABEL_PREFIX + "names-0");
        assertEquals(List.of("Rome", "\"o\""), labels());
        remove(FilterBar.ID_LABEL_PREFIX + "search-0");
        assertEquals(List.of("Rome"), labels());
        assertEquals(3, changes);

        ((Button) find(FilterBar.ID_CLEAR_BUTTON)).click();
        assertEquals(List.of(), labels());
        assertFalse(find(FilterBar.ID_CLEAR_BUTTON).isVisible());
        assertEquals("3 sprints", ((Span) find(FilterBar.ID_COUNT)).getText());
    }

    @Test
    void agentHearsAboutTheFilters() {
        assertNull(bar.describeForAgent());
        filter.setSelected("names", List.of("Rome"));
        bar.applyText("o");
        assertEquals("The page is filtered by Names: Rome; text 'o'. Visible are 1 of 3 sprints.", bar.describeForAgent());
    }
}
