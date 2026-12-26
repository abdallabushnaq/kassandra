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
import com.vaadin.flow.component.textfield.TextField;
import de.bushnaq.abdalla.kassandra.dto.SearchResult;
import de.bushnaq.abdalla.kassandra.dto.SearchWords;
import de.bushnaq.abdalla.kassandra.dto.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests what the search window offers for a text, and which row is marked for Enter.
 */
@Tag("UnitTest")
class SearchDialogTest {
    private       SearchDialog       dialog;
    private final PageFilter<String> filter = new PageFilter<>("sprint", "sprints", Function.identity());
    private       FilterBar<String>  filterBar;
    private       List<SearchResult> found  = new ArrayList<>();
    private final List<String>       searched = new ArrayList<>();

    private static Stream<Component> all(Component component) {
        return Stream.concat(Stream.of(component), component.getChildren().flatMap(SearchDialogTest::all));
    }

    private static SearchResult task(String key, String name, String sprint) {
        UUID id = UUID.randomUUID();
        return new SearchResult(SearchResult.Type.TASK, id, key, name, sprint, id, id, id, id, Status.STARTED);
    }

    private void createDialog(FilterBar<?> bar) {
        dialog = new SearchDialog(text -> {
            searched.add(text);
            return found;
        }, result -> { }, bar, question -> { });
    }

    private void enter(String text) {
        ((TextField) all(dialog).filter(TextField.class::isInstance).findFirst().orElseThrow()).setValue(text);
    }

    private String marked() {
        return all(dialog).filter(component -> component.hasClassName("search-dialog-marked")).map(component -> component.getId().orElseThrow())
                .reduce((first, second) -> fail("Two rows are marked")).orElseThrow();
    }

    private List<String> rows() {
        return all(dialog).filter(component -> component.hasClassName("search-dialog-row")).map(component -> component.getId().orElseThrow()).toList();
    }

    @BeforeEach
    void setUp() {
        UI.setCurrent(new UI());
        filter.setEntries(List.of("London", "Rome"));
        filterBar = new FilterBar<>(filter);
        createDialog(filterBar);
    }

    @AfterEach
    void tearDown() {
        UI.setCurrent(null);
    }

    @Test
    void firstResultIsMarked() {
        found = List.of(task("KAS-28", "London bridge", "London"), task("ROM-28", "London tower", "Rome"));
        enter("london");
        assertEquals(List.of("search-dialog-row-0", "search-dialog-row-1", SearchDialog.ID_ROW_FILTER, SearchDialog.ID_ROW_ASK), rows());
        assertEquals("search-dialog-row-0", marked());
    }

    @Test
    void questionGoesToTheAgent() {
        found = List.of(task("KAS-1", "London", "London"));
        enter("Why is London late?");
        assertEquals(SearchDialog.ID_ROW_ASK, marked());
        assertEquals(List.of("Why is London late"), searched);
    }

    @Test
    void withoutResultThePageFilterIsMarked() {
        enter("rome");
        assertEquals(SearchDialog.ID_ROW_FILTER, marked());
        enter("nothing");
        assertEquals(SearchDialog.ID_ROW_ASK, marked());
    }

    @Test
    void sentenceOffersTheAiOnlyOnPagesWithAi() {
        enter("sprints that end in April");
        assertFalse(rows().contains(SearchDialog.ID_ROW_AI));
        filterBar.setAiFilter(sentence -> fail("The AI must only run when the user chooses it"));
        enter("sprints that end in May");
        assertTrue(rows().contains(SearchDialog.ID_ROW_AI));
        assertEquals(SearchDialog.ID_ROW_AI, marked());
        enter("London");
        assertFalse(rows().contains(SearchDialog.ID_ROW_AI));
    }

    @Test
    void pageWithoutFilterStillFindsAndAsks() {
        createDialog(null);
        enter("rome");
        assertEquals(List.of(SearchDialog.ID_ROW_ASK), rows());
    }

    @Test
    void brokenSearchStillFiltersAndAsks() {
        dialog = new SearchDialog(text -> { throw new IllegalStateException("not available"); }, result -> { }, filterBar, question -> { });
        enter("rome");
        assertEquals(List.of(SearchDialog.ID_ROW_FILTER, SearchDialog.ID_ROW_ASK), rows());
    }

    @Test
    void wordsAreBoldInTheName() {
        List<String> bold = SearchDialog.highlight("Security Audit - Security Test", new SearchWords("security test")).getChildren()
                .filter(part -> part.hasClassName("search-dialog-match")).map(part -> part.getElement().getText()).toList();
        assertEquals(List.of("Security", "Security", "Test"), bold);
    }
}
