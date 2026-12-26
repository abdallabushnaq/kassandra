/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.repository;

import de.bushnaq.abdalla.kassandra.dao.TaskPrefixDAO;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface TaskPrefixRepository extends ListCrudRepository<TaskPrefixDAO, String> {

    /**
     * Reads the current task prefix of sprints.
     *
     * @param sprintIds the sprints
     * @return one entry for each sprint that exists
     */
    @Query("SELECT s.id AS sprintId, p.taskPrefix AS prefix FROM SprintDAO s, FeatureDAO f, VersionDAO v, ProductDAO p "
            + "WHERE f.id = s.featureId AND v.id = f.versionId AND p.id = v.productId AND s.id IN :sprintIds")
    List<SprintPrefix> findBySprintIdIn(@Param("sprintIds") Collection<UUID> sprintIds);

    /** The task prefix of one sprint. */
    interface SprintPrefix {
        String getPrefix();

        UUID getSprintId();
    }
}
