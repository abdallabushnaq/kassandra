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

import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dto.AbstractTimeAware;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Version;
import lombok.Getter;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * All products with their versions, features and sprints as rows of one table.
 */
public class ProductTree {
    @Getter
    private final List<Row> products = new ArrayList<>();

    /**
     * Builds the tree, sorted by name. The internal product "Default" and the internal backlog are left out.
     *
     * @param products the products that the user may see
     * @param versions the versions
     * @param features the features
     * @param sprints  the sprints
     */
    public ProductTree(Collection<Product> products, Collection<Version> versions, Collection<Feature> features, Collection<Sprint> sprints) {
        Map<UUID, Row> rows = new HashMap<>();
        products.stream().filter(product -> !DefaultEntitiesInitializer.DEFAULT_NAME.equals(product.getName()))
                .forEach(product -> this.products.add(add(rows, new Row(Kind.PRODUCT, product.getId(), product.getName(), product, null))));
        versions.forEach(version -> addTo(rows, version.getProductId(), Kind.VERSION, version.getId(), version.getName(), version));
        features.forEach(feature -> addTo(rows, feature.getVersionId(), Kind.FEATURE, feature.getId(), feature.getName(), feature));
        sprints.stream().filter(sprint -> !DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME.equals(sprint.getName()))
                .forEach(sprint -> addTo(rows, sprint.getFeatureId(), Kind.SPRINT, sprint.getId(), sprint.getName(), sprint));
        Comparator<Row> byName = Comparator.comparing(Row::getName, String.CASE_INSENSITIVE_ORDER);
        this.products.sort(byName);
        rows.values().forEach(row -> row.children.sort(byName));
    }

    private static Row add(Map<UUID, Row> rows, Row row) {
        rows.put(row.id, row);
        return row;
    }

    private static void addTo(Map<UUID, Row> rows, UUID parentId, Kind kind, UUID id, String name, AbstractTimeAware entity) {
        Row parent = rows.get(parentId);
        if (parent != null) {
            parent.children.add(add(rows, new Row(kind, id, name, entity, parent)));
        }
    }

    /**
     * Finds a row.
     *
     * @param id identifier of the product, version, feature or sprint
     * @return the row, or null
     */
    public Row find(UUID id) {
        return stream().filter(row -> row.id.equals(id)).findFirst().orElse(null);
    }

    /**
     * Finds the rows that must be visible with a filter: the matching ones, everything below them, and the way to them.
     *
     * @param filter the filter
     * @return the visible rows
     */
    public List<Row> findVisible(Predicate<Row> filter) {
        return stream().filter(row -> row.stream().anyMatch(filter) || row.path().anyMatch(filter)).toList();
    }

    /**
     * Lists all rows.
     *
     * @return each row before its children
     */
    public Stream<Row> stream() {
        return products.stream().flatMap(Row::stream);
    }

    /** What a row shows. */
    public enum Kind {
        PRODUCT, VERSION, FEATURE, SPRINT
    }

    /** One row. Two rows are equal if they show the same entry, so a row stays open when the data is loaded again. */
    @Getter
    public static final class Row {
        private final List<Row>         children = new ArrayList<>();
        private final AbstractTimeAware entity;
        private final UUID              id;
        private final Kind              kind;
        private final String            name;
        private final Row               parent;

        private Row(Kind kind, UUID id, String name, AbstractTimeAware entity, Row parent) {
            this.kind   = kind;
            this.id     = id;
            this.name   = name;
            this.entity = entity;
            this.parent = parent;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Row row && row.id.equals(id);
        }

        /**
         * Finds the last change of this entry or of an entry below it.
         *
         * @return the time, or null
         */
        public OffsetDateTime getChanged() {
            return stream().map(row -> row.entity.getUpdated()).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null);
        }

        /**
         * Lists the sprints of this entry.
         *
         * @return the sprints at any level below, or the sprint itself
         */
        public List<Sprint> getSprints() {
            return stream().filter(row -> row.kind == Kind.SPRINT).map(row -> (Sprint) row.entity).toList();
        }

        @Override
        public int hashCode() {
            return id.hashCode();
        }

        /** The rows above this one, the nearest first. */
        public Stream<Row> path() {
            return Stream.iterate(parent, Objects::nonNull, row -> row.parent);
        }

        /**
         * Names this entry and the entries above it for the agent.
         *
         * @return for example {@code product "Lion" (productId 1), version "1.0.0" (versionId 2)}
         */
        public String describePath() {
            String type = kind.name().toLowerCase(Locale.ROOT);
            String text = type + " \"" + name + "\" (" + type + "Id " + id + ")";
            return parent == null ? text : parent.describePath() + ", " + text;
        }

        /** This row and all rows below it. */
        public Stream<Row> stream() {
            return Stream.concat(Stream.of(this), children.stream().flatMap(Row::stream));
        }
    }
}
