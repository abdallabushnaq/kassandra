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

package de.bushnaq.abdalla.kassandra.service;

import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dao.FeatureDAO;
import de.bushnaq.abdalla.kassandra.dao.ProductDAO;
import de.bushnaq.abdalla.kassandra.dao.SprintDAO;
import de.bushnaq.abdalla.kassandra.dao.VersionDAO;
import de.bushnaq.abdalla.kassandra.dto.SearchResult;
import de.bushnaq.abdalla.kassandra.dto.SearchResult.Type;
import de.bushnaq.abdalla.kassandra.dto.SearchWords;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.repository.*;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Finds products, versions, features, sprints and tasks by name, and tasks by key. Only looks into the products that
 * the current user may see.
 */
@Service
@RequiredArgsConstructor
public class SearchService {
    /** Never more results than this. */
    public static final int                 MAX_RESULTS = 8;
    private final       FeatureRepository   featureRepository;
    private final       ProductAclService   productAclService;
    private final       ProductRepository   productRepository;
    private final       SprintRepository    sprintRepository;
    private final       TaskRepository      taskRepository;
    private final       VersionRepository   versionRepository;

    /**
     * Searches everything that the current user may see.
     *
     * @param text            words that must all be part of the name, or the key of a task such as T-28
     * @param currentSprintId sprint that the user looks at, its tasks come first; may be null
     * @return the best results first
     */
    public List<SearchResult> search(String text, UUID currentSprintId) {
        SearchWords words = new SearchWords(text);
        if (words.isEmpty()) {
            return List.of();
        }
        Map<UUID, ProductDAO> products = visibleProducts();
        Map<UUID, VersionDAO> versions = byId(versionRepository.findAll().stream()
                .filter(version -> products.containsKey(version.getProductId())).toList(), VersionDAO::getId);
        Map<UUID, FeatureDAO> features = byId(featureRepository.findAll().stream()
                .filter(feature -> versions.containsKey(feature.getVersionId())).toList(), FeatureDAO::getId);
        Map<UUID, SprintDAO> sprints = byId(sprintRepository.findAll().stream()
                .filter(sprint -> features.containsKey(sprint.getFeatureId())).toList(), SprintDAO::getId);

        List<SearchResult> results = new ArrayList<>();
        if (words.getTaskNumber().isEmpty()) {
            products.values().stream().filter(product -> !isDefault(product.getName()))
                    .map(product -> new SearchResult(Type.PRODUCT, product.getId(), null, product.getName(), null,
                            product.getId(), null, null, null, null)).forEach(results::add);
            versions.values().stream().filter(version -> !isDefault(products.get(version.getProductId()).getName()))
                    .map(version -> new SearchResult(Type.VERSION, version.getId(), null, version.getName(),
                            products.get(version.getProductId()).getName(), version.getProductId(), version.getId(), null, null, null))
                    .forEach(results::add);
            features.values().stream()
                    .map(feature -> createFeatureResult(feature, versions.get(feature.getVersionId()), products))
                    .filter(result -> !isDefault(products.get(result.productId()).getName())).forEach(results::add);
            sprints.values().stream().filter(sprint -> !DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME.equals(sprint.getName()))
                    .map(sprint -> createSprintResult(sprint, features, versions)).forEach(results::add);
            results.removeIf(result -> !words.matches(result.name()));
        }
        if (!sprints.isEmpty()) {
            findTasks(words).stream()
                    .filter(task -> sprints.containsKey(task.getSprintId()))
                    .filter(task -> words.matches("T-" + task.getOrderId() + " " + task.getName()))
                    .map(task -> createTaskResult(task, sprints.get(task.getSprintId()), features, versions))
                    .forEach(results::add);
        }
        String start = words.getWords().getFirst();
        return results.stream().sorted(Comparator
                        .comparingInt((SearchResult result) -> rankName(result.name(), start))
                        .thenComparing(result -> currentSprintId == null || !currentSprintId.equals(result.sprintId()))
                        .thenComparingInt(result -> rankStatus(result.sprintStatus()))
                        .thenComparing(SearchResult::type)
                        .thenComparing(SearchResult::name, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(result -> String.valueOf(result.place())))
                .limit(MAX_RESULTS).toList();
    }

    private Map<UUID, ProductDAO> visibleProducts() {
        boolean admin = SecurityUtils.isAdmin();
        String  email = SecurityUtils.getUserEmail();
        return byId(productRepository.findAll().stream()
                .filter(product -> admin || productAclService.hasAccess(product.getId(), email)).toList(), ProductDAO::getId);
    }

    /**
     * The database only compares the longest word, the caller checks the others.
     */
    private List<TaskRepository.TaskName> findTasks(SearchWords words) {
        return words.getTaskNumber().map(taskRepository::findNamesByOrderId)
                .orElseGet(() -> taskRepository.findNamesContaining(
                        words.getWords().stream().max(Comparator.comparingInt(String::length)).orElseThrow()));
    }

    private static SearchResult createFeatureResult(FeatureDAO feature, VersionDAO version, Map<UUID, ProductDAO> products) {
        return new SearchResult(Type.FEATURE, feature.getId(), null, feature.getName(),
                products.get(version.getProductId()).getName() + " " + version.getName(),
                version.getProductId(), version.getId(), feature.getId(), null, null);
    }

    private static SearchResult createSprintResult(SprintDAO sprint, Map<UUID, FeatureDAO> features, Map<UUID, VersionDAO> versions) {
        FeatureDAO feature = features.get(sprint.getFeatureId());
        VersionDAO version = versions.get(feature.getVersionId());
        return new SearchResult(Type.SPRINT, sprint.getId(), null, sprint.getName(), feature.getName(),
                version.getProductId(), version.getId(), feature.getId(), sprint.getId(), sprint.getStatus());
    }

    private static SearchResult createTaskResult(TaskRepository.TaskName task, SprintDAO sprint, Map<UUID, FeatureDAO> features,
                                                 Map<UUID, VersionDAO> versions) {
        Type type = task.getMilestone() ? Type.MILESTONE
                : task.getMinEstimate() == null || task.getMinEstimate().isZero() ? Type.STORY : Type.TASK;
        SearchResult parent = createSprintResult(sprint, features, versions);
        return new SearchResult(type, task.getId(), "T-" + task.getOrderId(), task.getName(), sprint.getName(),
                parent.productId(), parent.versionId(), parent.featureId(), sprint.getId(), sprint.getStatus());
    }

    private static boolean isDefault(String productName) {
        return DefaultEntitiesInitializer.DEFAULT_NAME.equals(productName);
    }

    /** Names that start with the first word are better than names that only contain it. */
    private static int rankName(String name, String firstWord) {
        return name.toLowerCase(Locale.ROOT).startsWith(firstWord) ? 0 : 1;
    }

    private static int rankStatus(Status status) {
        return status == null || status == Status.STARTED ? 0 : status == Status.CREATED ? 1 : 2;
    }

    private static <T> Map<UUID, T> byId(List<T> entities, Function<T, UUID> id) {
        return entities.stream().collect(Collectors.toMap(id, Function.identity()));
    }
}
