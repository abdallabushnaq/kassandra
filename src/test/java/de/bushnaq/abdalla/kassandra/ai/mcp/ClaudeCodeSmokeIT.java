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

package de.bushnaq.abdalla.kassandra.ai.mcp;

import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterGenerator;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.ai.filter.dto.product.ProductFilterDto;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractUiTestUtil;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Creates, lists and deletes a product through the real Claude Code CLI. Uses the signed-in subscription.
 */
@Tag("AiUnitTest")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"kassandra.ai.provider=claude-code", "kassandra.claude-code.model=${kassandra.claude-code.test-model:haiku}"})
@AutoConfigureTestRestTemplate
public class ClaudeCodeSmokeIT extends AbstractUiTestUtil {
    @Autowired
    private AiFilterService    aiFilterService;
    @Autowired
    private AiAssistantService aiAssistantService;

    private String ask(String question) {
        return String.join("", aiAssistantService.streamQuery("admin-user", question, "claude-code-smoke",
                SecurityContextHolder.getContext()).collectList().block(Duration.ofMinutes(3)));
    }

    /**
     * Generates a JavaScript filter, which uses the validation tool, and a Java filter.
     */
    @Test
    public void generatesProductFilter() {
        ProductFilterDto orion = new ProductFilterDto();
        orion.setName("Project Orion");
        ProductFilterDto mars = new ProductFilterDto();
        mars.setName("Mars");
        LocalDate now    = LocalDate.of(2025, 6, 1);
        String    filter = aiFilterService.parseQuery("products whose name contains orion", "Product",
                AiFilterGenerator.FilterType.JAVASCRIPT, List.of(orion, mars), now);
        assertTrue(aiFilterService.applyJavaScriptSearchQuery(filter, orion, now));
        assertFalse(aiFilterService.applyJavaScriptSearchQuery(filter, mars, now));

        Product orionProduct = new Product();
        orionProduct.setName(orion.getName());
        Product marsProduct = new Product();
        marsProduct.setName(mars.getName());
        Predicate<Product> predicate = aiFilterService.parseQueryToPredicate("products whose name contains orion", "Product", now);
        assertTrue(predicate.test(orionProduct));
        assertFalse(predicate.test(marsProduct));
    }

    /**
     * Exercises write tools, read tools and conversation memory.
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void createsListsAndDeletesProduct() {
        ask("Create a product named Zephyr-4711.");
        assertTrue(peg.productApi.getByName("Zephyr-4711").isPresent());
        assertTrue(ask("Which products exist?").contains("Zephyr-4711"));
        ask("Yes, I am sure: delete the product you just created.");
        assertTrue(peg.productApi.getByName("Zephyr-4711").isEmpty());
    }
}
