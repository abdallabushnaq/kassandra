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

import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterGenerator;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.ai.filter.dto.availability.AvailabilityFilterDto;
import de.bushnaq.abdalla.kassandra.ai.filter.dto.feature.FeatureFilterDto;
import de.bushnaq.abdalla.kassandra.ai.filter.dto.location.LocationFilterDto;
import de.bushnaq.abdalla.kassandra.ai.filter.dto.offday.OffDayFilterDto;
import de.bushnaq.abdalla.kassandra.ai.filter.dto.product.ProductFilterDto;
import de.bushnaq.abdalla.kassandra.ai.filter.dto.sprint.SprintFilterDto;
import de.bushnaq.abdalla.kassandra.ai.filter.dto.user.UserFilterDto;
import de.bushnaq.abdalla.kassandra.ai.filter.dto.version.VersionFilterDto;
import de.bushnaq.abdalla.kassandra.dto.*;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Lets the AI turn a sentence such as "sprints that end in April" into a filter for the rows of a list.
 */
@Slf4j
public final class AiRowFilter {

    private AiRowFilter() {
    }

    /**
     * Asks the AI for a filter. This takes some seconds.
     *
     * @param <T>        type of the rows
     * @param service    the AI
     * @param entityType name of the type for the AI, for example "Sprint"
     * @param rows       all rows of the list, the AI checks its answer with them
     * @param sentence   what the user wants to see
     * @return the filter; it hides rows that it cannot check
     * @throws RuntimeException if the AI does not work
     */
    public static <T> Predicate<T> create(AiFilterService service, String entityType, Collection<T> rows, String sentence) {
        LocalDate now = LocalDate.now();
        // The real filter objects are needed to check the generated JavaScript against actual data
        List<Object>    filterDtos = rows.stream().map(AiRowFilter::toFilterDto).collect(Collectors.toList());
        String          javaScript = service.parseQuery(sentence, entityType, AiFilterGenerator.FilterType.JAVASCRIPT, filterDtos, now);
        Map<T, Boolean> answers    = new IdentityHashMap<>(); // the list and its counter ask for each row several times
        return row -> answers.computeIfAbsent(row, key -> matches(service, javaScript, key, now));
    }

    private static <T> boolean matches(AiFilterService service, String javaScript, T row, LocalDate now) {
        try {
            return service.applyJavaScriptSearchQuery(javaScript, toFilterDto(row), now);
        } catch (RuntimeException e) {
            // One row that cannot be checked must not break the whole list
            log.warn("AI filter could not check a row: {}", e.getMessage());
            return false;
        }
    }

    private static Object toFilterDto(Object row) {
        return switch (row) {
            case Availability availability -> AvailabilityFilterDto.from(availability);
            case Product product -> ProductFilterDto.from(product);
            case Feature feature -> FeatureFilterDto.from(feature);
            case Location location -> LocationFilterDto.from(location);
            case OffDay offDay -> OffDayFilterDto.from(offDay);
            case Sprint sprint -> SprintFilterDto.from(sprint);
            case User user -> UserFilterDto.from(user);
            case Version version -> VersionFilterDto.from(version);
            default -> row;
        };
    }
}
