/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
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

import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.data.provider.Query;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.ai.filter.java.JavaAiFilterGenerator;
import de.bushnaq.abdalla.kassandra.ai.filter.js.JavaScriptAiFilterGenerator;
import de.bushnaq.abdalla.kassandra.dto.Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Tests the AI filter above the lists. The AI itself is replaced by fixed answers.
 */
@Tag("UnitTest")
class GlobalAiFilterTest {
    private final List<String>                appliedQueries      = new ArrayList<>();
    private       GlobalAiFilter<Product>     filter;
    private final Grid<Product>               grid                = new Grid<>();
    private final JavaAiFilterGenerator       javaGenerator       = mock(JavaAiFilterGenerator.class);
    private final JavaScriptAiFilterGenerator javaScriptGenerator = mock(JavaScriptAiFilterGenerator.class);

    private void answer(String query, String javaScript) {
        when(javaScriptGenerator.generateFilter(eq(query), anyString(), any(), any())).thenReturn(javaScript);
    }

    private static Product product(String name) {
        Product product = new Product();
        product.setName(name);
        return product;
    }

    private void search(String query) {
        filter.getSearchField().setValue(query);
    }

    @BeforeEach
    void setUp() {
        grid.setDataProvider(new ListDataProvider<>(List.of(product("Orion"), product("Jupiter"))));
        // The Java filter accepts everything, so a test fails when it replaces the JavaScript filter
        when(javaGenerator.generatePredicate(anyString(), anyString(), any())).thenReturn(item -> true);
        answer("orion", "return entity.getName() === 'Orion';");
        filter = new GlobalAiFilter<>("filter", grid, new AiFilterService(javaScriptGenerator, javaGenerator),
                JsonMapper.builder().build(), "Product");
        filter.setContextChangedListener(appliedQueries::add);
    }

    private Span status() {
        return filter.getChildren().filter(Span.class::isInstance).map(Span.class::cast).findFirst().orElseThrow();
    }

    private List<String> visibleNames() {
        return grid.getDataProvider().fetch(new Query<>()).map(Product::getName).toList();
    }

    @Test
    void clearingTheFieldShowsAllRows() {
        search("orion");
        search("");
        assertEquals(List.of("Orion", "Jupiter"), visibleNames());
        assertFalse(status().isVisible());
        assertNull(appliedQueries.getLast());

        search("orion");
        assertEquals(List.of("Orion"), visibleNames());
    }

    @Test
    void failedSearchShowsAllRowsAndSaysSo() {
        search("orion");
        when(javaScriptGenerator.generateFilter(eq("broken"), anyString(), any(), any()))
                .thenThrow(new RuntimeException("AI service is not available"));
        search("broken");
        assertEquals(List.of("Orion", "Jupiter"), visibleNames());
        assertTrue(status().isVisible());
        assertEquals("The AI filter did not work. All rows are shown.", status().getText());
        assertNull(appliedQueries.getLast());

        // The same text can be tried again
        filter.performSearch();
        verify(javaScriptGenerator, times(2)).generateFilter(eq("broken"), anyString(), any(), any());
    }

    @Test
    void javaScriptFilterIsNotReplacedByJavaFilter() {
        search("orion");
        assertEquals(List.of("Orion"), visibleNames());
        verifyNoInteractions(javaGenerator);
    }

    @Test
    void rowThatCannotBeCheckedIsHidden() {
        answer("fails", "if (entity.getName() === 'Orion') { throw 'error'; } return true;");
        search("fails");
        assertEquals(List.of("Jupiter"), visibleNames());
    }

    @Test
    void sameQueryRunsOnlyOnce() {
        search("orion");
        filter.performSearch();
        filter.performSearch();
        verify(javaScriptGenerator, times(1)).generateFilter(anyString(), anyString(), any(), any());
        assertEquals(List.of("orion"), appliedQueries);
    }

    @Test
    void statusShowsTheQuery() {
        search(" orion ");
        assertTrue(status().isVisible());
        assertEquals("Filtered by \"orion\"", status().getText());
    }
}
