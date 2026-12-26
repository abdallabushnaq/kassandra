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

import de.bushnaq.abdalla.kassandra.dto.SearchWords;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests how the filters of a page work together.
 */
@Tag("UnitTest")
class PageFilterTest {
    private final PageFilter<Entry> filter = new PageFilter<>("task", "tasks", Entry::name);

    private record Entry(String name, String person) {
    }

    @BeforeEach
    void setUp() {
        filter.addChoice("users", "People", Entry::person);
        filter.setOptions("users", List.of(new PageFilter.Option("1", "Grace"), new PageFilter.Option("2", "Paul")));
        filter.setEntries(List.of(new Entry("Security design", "1"), new Entry("Security test", "2"),
                new Entry("Manual", "1"), new Entry("Release", null)));
    }

    @Test
    void addressContainsTheFiltersAndRestoresThem() {
        filter.setText("security & more");
        filter.setSelected("users", List.of("2", "1"));
        filter.setAi("end in April", entry -> true);
        Map<String, String> parameters = filter.toParameters();
        assertEquals(Map.of("users", "1,2", "search", "security & more", "ai", "end in April"), parameters);

        filter.clear();
        assertEquals(Map.of(), filter.toParameters());
        filter.readParameters(Map.of("users", List.of("1,2"), "search", List.of("security & more")));
        assertEquals(Set.of("1", "2"), filter.getSelected("users"));
        assertEquals("security & more", filter.getText());
    }

    @Test
    void allFiltersMustMatch() {
        filter.setText("security");
        assertEquals("2 of 4 tasks", filter.describe());
        filter.setSelected("users", List.of("1"));
        assertEquals("1 of 4 tasks", filter.describe());
        filter.setText("");
        assertEquals("2 of 4 tasks", filter.describe());
        filter.setAi("the manual", entry -> entry.name().equals("Manual"));
        assertEquals("1 of 4 tasks", filter.describe());
        filter.clear();
        assertEquals("4 tasks", filter.describe());
    }

    @Test
    void otherTextReplacesTheTextButKeepsTheOtherFilters() {
        filter.setText("manual");
        filter.setSelected("users", List.of("1"));
        assertEquals(1, filter.countWithText(new SearchWords("security")));
        assertEquals("1 of 4 tasks", filter.describeWithText("security"));
        assertEquals("manual", filter.getText());
    }

    @Test
    void unknownValuesAreIgnored() {
        filter.readParameters(Map.of("users", List.of("7,1")));
        assertEquals(Set.of("1"), filter.getSelected("users"));
        filter.setOptions("users", List.of(new PageFilter.Option("2", "Paul")));
        assertFalse(filter.isActive());
        assertEquals("4 tasks", filter.describe());
    }
}
