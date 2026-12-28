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

package de.bushnaq.abdalla.kassandra.rest.controller;

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dao.TaskDAO;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;
import de.bushnaq.abdalla.kassandra.repository.FeatureRepository;
import de.bushnaq.abdalla.kassandra.repository.SprintRepository;
import de.bushnaq.abdalla.kassandra.repository.TaskRepository;
import de.bushnaq.abdalla.kassandra.repository.UserRepository;
import de.bushnaq.abdalla.kassandra.repository.VersionRepository;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.service.AclSecurityService;
import de.bushnaq.abdalla.kassandra.service.ProductAclService;
import de.bushnaq.abdalla.kassandra.service.PlanningChangeService;
import de.bushnaq.abdalla.kassandra.service.SprintScheduleService;
import de.bushnaq.abdalla.kassandra.service.TaskKeyService;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/task")
public class TaskController {

    @Autowired
    EntityManager entityManager;
    @Autowired
    private AclSecurityService aclSecurityService;
    @Autowired
    private FeatureRepository featureRepository;
    @Autowired
    private ProductAclService productAclService;
    @Autowired
    private PlanningChangeService planningChangeService;
    @Autowired
    private SprintRepository  sprintRepository;
    @Autowired
    private SprintScheduleService sprintScheduleService;
    @Autowired
    private TaskKeyService    taskKeyService;
    @Autowired
    private TaskRepository    taskRepository;
    @Autowired
    private UserRepository    userRepository;
    @Autowired
    private VersionRepository versionRepository;

    /**
     * Recursively collects the IDs of a task and all of its descendants.
     *
     * @param taskId the root task ID to start from
     * @param ids    the set to accumulate IDs into
     */
    private void collectDescendantIds(UUID taskId, Set<UUID> ids) {
        if (!ids.add(taskId)) {
            return; // already processed, avoid infinite loops
        }
        taskRepository.findByParentTaskId(taskId)
                .forEach(child -> collectDescendantIds(child.getId(), ids));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@aclSecurityService.hasTaskAccess(#id) or hasRole('ADMIN')")
    @Transactional
    public void delete(@PathVariable UUID id) {
        planningChangeService.deleteTaskTree(id, "Deleted task hierarchy");
    }

    @GetMapping("/{id}")
    @PreAuthorize("@aclSecurityService.hasTaskAccess(#id) or hasRole('ADMIN')")
    public Optional<TaskDAO> get(@PathVariable UUID id) {
        Optional<TaskDAO> task = taskRepository.findById(id);
        task.ifPresent(found -> taskKeyService.fillKeys(List.of(found)));
        return task;
    }

    @GetMapping("/sprint/{sprintId}")
    @PreAuthorize("@aclSecurityService.hasSprintAccess(#sprintId) or hasRole('ADMIN')")
    public List<TaskDAO> getAll(@PathVariable UUID sprintId) {
//        {
//            for (TaskDAO task : taskRepository.findAllByOrderByOrderIdAsc()) {
//                if (task.getName().equals("Data Export - Technical Design")) {
//                    Duration t = task.getTimeSpent();
//                }
//
//                if (!isDeliveryBufferTask(task) && !isStory(task) && !task.isMilestone() && task.getRemainingEstimate().isZero() && task.getTimeSpent().isZero()) {
//                    Duration t = task.getTimeSpent();
//                }
//            }
//
//        }
        return taskKeyService.fillKeys(taskRepository.findBySprintIdOrderByOrderIdAsc(sprintId));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public List<TaskDAO> getAll() {
        // Admin can see all tasks
        if (SecurityUtils.isAdmin()) {
            return taskKeyService.fillKeys(taskRepository.findAllByOrderByOrderIdAsc());
        }

        // Regular users only see tasks of products they have access to
        return taskKeyService.fillKeys(taskRepository.findAllByOrderByOrderIdAsc().stream()
                .filter(task -> {
                    UUID productId = sprintRepository.findById(task.getSprintId())
                            .flatMap(sprint -> featureRepository.findById(sprint.getFeatureId()))
                            .flatMap(feature -> versionRepository.findById(feature.getVersionId()))
                            .map(version -> version.getProductId())
                            .orElse(null);
                    return productId != null && productAclService.hasAccess(productId, SecurityUtils.getUserEmail());
                })
                .collect(Collectors.toList()));
    }

    /**
     * Finds the tasks that the current user has to do: assigned to them, not finished, and in a running sprint.
     *
     * @return the tasks in sprints that the user may see
     */
    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public List<TaskDAO> getMine() {
        List<TaskDAO> tasks = userRepository.findByEmail(SecurityUtils.getUserEmail())
                .map(user -> taskRepository.findOpenTasks(user.getId(), Status.STARTED, TaskStatus.DONE, ParameterOptions.getLocalNow())).orElse(List.of());
        // Each sprint is checked once
        Map<UUID, Boolean> access = new HashMap<>();
        return taskKeyService.fillKeys(tasks.stream()
                .filter(task -> task.isImpactOnCost() && task.getMinEstimate() != null && !task.getMinEstimate().isZero()) // no buffer, no story
                .filter(task -> access.computeIfAbsent(task.getSprintId(), aclSecurityService::hasSprintAccess))
                .toList());
    }

    @PostMapping
    @PreAuthorize("@aclSecurityService.hasSprintAccess(#task.sprintId) or hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<TaskDAO> save(@RequestBody TaskDAO task) {
        // Assign the next available orderId if not set or set to 0

        if (task.getOrderId() == null || task.getOrderId() == -1) {
            Integer maxOrderId = taskRepository.findMaxOrderId(task.getSprintId());
            task.setOrderId(maxOrderId + 1);
        }
        planningChangeService.persist(task, "Created task");
        taskKeyService.fillKeys(List.of(task));
        return ResponseEntity.ok(task);
    }

    @PutMapping()
    @PreAuthorize("(@aclSecurityService.hasTaskAccess(#task.id) and @aclSecurityService.hasSprintAccess(#task.sprintId)) or hasRole('ADMIN')")
    @Transactional
    public void update(@RequestBody TaskDAO task) {
        planningChangeService.update(task, "Updated task");
    }

    /**
     * Batch-updates a list of tasks in a single transaction. A task may move to another sprint.
     * <p>
     * The user needs access to the given sprint, to the sprints in which the tasks are now and to the sprints in which
     * they are saved. Each sprint is checked once.
     * </p>
     *
     * @param tasks    the tasks to update
     * @param sprintId the sprint that the user works on
     */
    @PutMapping("/sprint/{sprintId}/batch")
    @PreAuthorize("(@aclSecurityService.hasSprintAccess(#sprintId) and @aclSecurityService.hasAccessToTasks(#tasks)) or hasRole('ADMIN')")
    @Transactional
    public void updateBatch(@RequestBody List<TaskDAO> tasks, @PathVariable UUID sprintId) {
        planningChangeService.updateBatch(tasks, "Updated task batch");
    }

    /**
     * Calculates the dates of a sprint and its tasks and saves them. Clients call this after they have changed the plan.
     *
     * @param sprintId the sprint
     */
    @PutMapping("/sprint/{sprintId}/schedule")
    @PreAuthorize("@aclSecurityService.hasSprintAccess(#sprintId) or hasRole('ADMIN')")
    public void schedule(@PathVariable UUID sprintId) {
        sprintScheduleService.schedule(sprintId);
    }

    @PutMapping("/{id}/status/{status}")
    @PreAuthorize("@aclSecurityService.hasTaskAccess(#id) or hasRole('ADMIN')")
    @Transactional
    public void updateStatus(@PathVariable UUID id, @PathVariable de.bushnaq.abdalla.kassandra.dto.TaskStatus status) {
        planningChangeService.update(TaskDAO.class, id, "Updated task status", task -> task.setTaskStatus(status));
    }
}