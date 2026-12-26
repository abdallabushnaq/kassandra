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

package de.bushnaq.abdalla.kassandra.dto;

import java.util.UUID;

/**
 * Something that the search field can open.
 *
 * @param type         what it is
 * @param id           identifier of the product, version, feature, sprint or task
 * @param key          key of a task, for example KAS-28, otherwise null
 * @param name         name to show
 * @param place        name of the parent, or null for a product
 * @param productId    the product that contains it
 * @param versionId    the version that contains it, or null
 * @param featureId    the feature that contains it, or null
 * @param sprintId     the sprint that contains it, or null
 * @param sprintStatus status of this sprint, or null
 */
public record SearchResult(Type type, UUID id, String key, String name, String place, UUID productId, UUID versionId,
                           UUID featureId, UUID sprintId, Status sprintStatus) {

    /** The kinds of results, in the order in which equally good results are shown. */
    public enum Type {
        SPRINT, FEATURE, VERSION, PRODUCT, STORY, TASK, MILESTONE;

        /**
         * Tells if the result is a story, task or milestone.
         *
         * @return true if it has a key and belongs to a sprint
         */
        public boolean isTask() {
            return this == STORY || this == TASK || this == MILESTONE;
        }
    }
}
