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

import de.bushnaq.abdalla.kassandra.dao.TaskDAO;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface TaskRepository extends ListCrudRepository<TaskDAO, UUID> {
    List<TaskDAO> findAllByOrderByOrderIdAsc();

    List<TaskDAO> findBySprintId(UUID sprintId);

    List<TaskDAO> findBySprintIdOrderByOrderIdAsc(UUID sprintId);

    /**
     * Find all tasks that are direct children of the given parent task.
     *
     * @param parentTaskId the ID of the parent task
     * @return list of child tasks
     */
    List<TaskDAO> findByParentTaskId(UUID parentTaskId);

    /**
     * Find all tasks that have at least one predecessor relation pointing to one of the given task IDs.
     *
     * @param ids the set of task IDs that are being deleted
     * @return tasks with at least one matching predecessor entry
     */
    @Query("SELECT DISTINCT t FROM TaskDAO t JOIN t.predecessors r WHERE r.predecessorId IN :ids")
    List<TaskDAO> findByPredecessorIdIn(@Param("ids") Collection<UUID> ids);

    /**
     * Reads only the estimates and the plan of the tasks that count for the effort of their sprint.
     *
     * @param sprintIds the sprints
     * @return one entry for each task
     */
    @Query("SELECT t.id AS id, t.sprintId AS sprintId, t.minEstimate AS minEstimate, t.start AS start, t.finish AS finish, t.resourceId AS resourceId, t.movedTo AS movedTo FROM TaskDAO t WHERE t.impactOnCost = true AND t.sprintId IN :sprintIds")
    List<TaskEstimate> findEstimatesBySprintIdIn(@Param("sprintIds") Collection<UUID> sprintIds);

    /**
     * Finds tasks by a part of their name. Reads only what the search shows. A task that was moved out of a closed sprint is
     * only found where it is now.
     *
     * @param word a word in lower case
     * @return the tasks of all sprints, the caller must check the access
     */
    @Query("SELECT t.id AS id, t.sprintId AS sprintId, t.name AS name, t.taskNumber AS taskNumber, t.milestone AS milestone, t.minEstimate AS minEstimate FROM TaskDAO t WHERE LOCATE(:word, LOWER(t.name)) > 0 AND NOT EXISTS (SELECT n.id FROM TaskDAO n WHERE n.id = t.movedTo)")
    List<TaskName> findNamesContaining(@Param("word") String word);

    /**
     * Finds the tasks with a number, at most one in each product. A task that was moved out of a closed sprint is found where
     * it is now, unless it got another number there.
     *
     * @param taskNumber for example 28 for KAS-28
     * @return the tasks of all sprints, the caller must check the access
     */
    @Query("SELECT t.id AS id, t.sprintId AS sprintId, t.name AS name, t.taskNumber AS taskNumber, t.milestone AS milestone, t.minEstimate AS minEstimate FROM TaskDAO t WHERE t.taskNumber = :taskNumber AND NOT EXISTS (SELECT n.id FROM TaskDAO n WHERE n.id = t.movedTo AND n.taskNumber = t.taskNumber)")
    List<TaskName> findNamesByTaskNumber(@Param("taskNumber") Integer taskNumber);

    /**
     * Finds the unfinished tasks of a person. Milestones have no work and are left out.
     *
     * @param userId       the person
     * @param sprintStatus status of the sprints
     * @param finished     the status of finished tasks
     * @param now          sprints that start later are left out, the menu shows them as planned
     * @return the tasks of all sprints with this status, the caller must check the access
     */
    @Query("SELECT t FROM TaskDAO t WHERE t.resourceId = :userId AND t.taskStatus <> :finished AND t.milestone = false AND t.sprintId IN (SELECT s.id FROM SprintDAO s WHERE s.status = :sprintStatus AND s.start <= :now)")
    List<TaskDAO> findOpenTasks(@Param("userId") UUID userId, @Param("sprintStatus") Status sprintStatus, @Param("finished") TaskStatus finished, @Param("now") LocalDateTime now);

    /** The part of a task that the search shows. */
    interface TaskName {
        UUID getId();

        Boolean getMilestone();

        Duration getMinEstimate();

        String getName();

        UUID getSprintId();

        Integer getTaskNumber();
    }

    /** The estimate of one task. */
    interface TaskEstimate {
        LocalDateTime getFinish();

        UUID getId();

        Duration getMinEstimate();

        UUID getMovedTo();

        UUID getResourceId();

        UUID getSprintId();

        LocalDateTime getStart();
    }

    @Query("SELECT COALESCE(MAX(t.orderId), -1) FROM TaskDAO t where sprintId=:sprintId")
    Integer findMaxOrderId(UUID sprintId);
}