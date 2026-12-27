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

package de.bushnaq.abdalla.kassandra.repository;

import de.bushnaq.abdalla.kassandra.dao.WorklogDAO;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface WorklogRepository extends ListCrudRepository<WorklogDAO, UUID> {
    List<WorklogDAO> findByAuthorIdAndStartGreaterThanEqual(UUID authorId, LocalDateTime start);

    List<WorklogDAO> findBySprintId(UUID sprintId);

    /**
     * Reads only the times of the work logs.
     *
     * @param sprintIds the sprints
     * @return one entry for each work log, the oldest first
     */
    @Query("SELECT w.taskId AS taskId, w.timeSpent AS timeSpent, w.timeRemainingEstimate AS remaining FROM WorklogDAO w WHERE w.sprintId IN :sprintIds ORDER BY w.start")
    List<LoggedTime> findTimesBySprintIdIn(@Param("sprintIds") Collection<UUID> sprintIds);

    /** The times of one work log. */
    interface LoggedTime {
        /** The remaining time of the task after this work. */
        Duration getRemaining();

        UUID getTaskId();

        Duration getTimeSpent();
    }
}