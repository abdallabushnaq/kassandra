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

import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.ai.filter.java.JavaAiFilterGenerator;
import de.bushnaq.abdalla.kassandra.ai.filter.js.JavaScriptAiFilterGenerator;
import de.bushnaq.abdalla.kassandra.dto.Product;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Tests the AI filter of the lists. The AI itself is replaced by fixed answers.
 */
@Tag("UnitTest")
class AiRowFilterTest {
    private final JavaAiFilterGenerator       javaGenerator       = mock(JavaAiFilterGenerator.class);
    private final JavaScriptAiFilterGenerator javaScriptGenerator = mock(JavaScriptAiFilterGenerator.class);
    private final List<Product>               products            = List.of(product("Orion"), product("Jupiter"));

    private List<String> filter(String javaScript) {
        when(javaScriptGenerator.generateFilter(anyString(), anyString(), any(), any())).thenReturn(javaScript);
        Predicate<Product> filter = AiRowFilter.create(new AiFilterService(javaScriptGenerator, javaGenerator), "Product", products, "a sentence");
        return products.stream().filter(filter).map(Product::getName).toList();
    }

    private static Product product(String name) {
        Product product = new Product();
        product.setName(name);
        return product;
    }

    @Test
    void generatedFilterIsApplied() {
        assertEquals(List.of("Orion"), filter("return entity.getName() === 'Orion';"));
        verifyNoInteractions(javaGenerator);
    }

    @Test
    void rowThatCannotBeCheckedIsHidden() {
        assertEquals(List.of("Jupiter"), filter("if (entity.getName() === 'Orion') { throw 'error'; } return true;"));
    }
}
