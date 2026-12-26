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

import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Version;
import de.bushnaq.abdalla.kassandra.ui.component.ProductTree.Row;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Tests the table of products with their versions, features and sprints. */
public class ProductTreeTest {
    private static final OffsetDateTime DAY     = OffsetDateTime.parse("2026-12-01T10:00:00Z");
    private final        Product        apollo  = product("apollo");
    private final        Product        jupiter = product("Jupiter");
    private final        Version        version = version("1.0.0", jupiter);
    private final        Feature        config  = feature("Config server", version);
    private final        Sprint         first   = sprint("First", config);
    private final        Sprint         second  = sprint("Second", config);
    private final        ProductTree    tree    = new ProductTree(List.of(jupiter, apollo, product("Default")), List.of(version),
            List.of(config), List.of(second, first, sprint("Backlog", config)));

    private static Feature feature(String name, Version version) {
        Feature feature = new Feature();
        feature.setId(UUID.randomUUID());
        feature.setName(name);
        feature.setVersionId(version.getId());
        feature.setUpdated(DAY);
        return feature;
    }

    private static List<String> names(Stream<Row> rows) {
        return rows.map(Row::getName).toList();
    }

    private static Product product(String name) {
        Product product = new Product();
        product.setId(UUID.randomUUID());
        product.setName(name);
        product.setUpdated(DAY);
        return product;
    }

    private static Sprint sprint(String name, Feature feature) {
        Sprint sprint = new Sprint();
        sprint.setId(UUID.randomUUID());
        sprint.setName(name);
        sprint.setFeatureId(feature.getId());
        sprint.setUpdated(DAY);
        return sprint;
    }

    @Test
    public void testChangeBelowCounts() {
        second.setUpdated(DAY.plusDays(3));
        assertEquals(DAY.plusDays(3), tree.find(jupiter.getId()).getChanged());
        assertEquals(DAY, tree.find(first.getId()).getChanged());
    }

    @Test
    public void testDescriptionForAgent() {
        assertEquals("product \"Jupiter\" (productId " + jupiter.getId() + "), version \"1.0.0\" (versionId " + version.getId() + ")",
                tree.find(version.getId()).describePath());
    }

    /** A match keeps the way to it and everything below it, but not its neighbors. */
    @Test
    public void testFilterKeepsParentsAndChildren() {
        assertEquals(List.of("Jupiter", "1.0.0", "Config server", "First"), names(tree.findVisible(row -> row.getName().equals("First")).stream()));
        assertEquals(List.of("Jupiter", "1.0.0", "Config server", "First", "Second"), names(tree.findVisible(row -> row.getName().equals("1.0.0")).stream()));
        assertTrue(tree.findVisible(row -> false).isEmpty());
    }

    /** Sorted by name; the internal product and the internal backlog are not shown. */
    @Test
    public void testLevels() {
        assertEquals(List.of("apollo", "Jupiter", "1.0.0", "Config server", "First", "Second"), names(tree.stream()));
        assertEquals(List.of("Config server", "1.0.0", "Jupiter"), names(tree.find(first.getId()).path()));
        assertEquals(2, tree.find(jupiter.getId()).getSprints().size());
        assertNull(tree.find(UUID.randomUUID()));
    }

    /** A row is found again after the data was loaded again, so that it stays open. */
    @Test
    public void testSameRowAfterReload() {
        ProductTree again = new ProductTree(List.of(jupiter), List.of(), List.of(), List.of());
        assertEquals(tree.find(jupiter.getId()), again.find(jupiter.getId()));
        assertNotEquals(tree.find(jupiter.getId()), tree.find(apollo.getId()));
    }

    private static Version version(String name, Product product) {
        Version version = new Version();
        version.setId(UUID.randomUUID());
        version.setName(name);
        version.setProductId(product.getId());
        version.setUpdated(DAY);
        return version;
    }
}
