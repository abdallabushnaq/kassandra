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

import de.bushnaq.abdalla.kassandra.dao.TaskDAO;
import de.bushnaq.abdalla.kassandra.dao.UserDAO;
import de.bushnaq.abdalla.kassandra.dao.VersionDAO;
import de.bushnaq.abdalla.kassandra.dao.WorklogDAO;
import de.bushnaq.abdalla.kassandra.repository.*;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Service for ACL security checks.
 * Used in @PreAuthorize expressions to control access to products and their child entities.
 */
@Service
@Slf4j
public class AclSecurityService {

    @Autowired
    private FeatureRepository     featureRepository;
    @Autowired
    private ProductAclService     productAclService;
    @Autowired
    private ProductRepository     productRepository;
    @Autowired
    private PlanningChangeService planningChangeService;
    @Autowired
    private UserGroupRepository   userGroupRepository;
    @Autowired
    private SprintRepository      sprintRepository;
    @Autowired
    private TaskRepository        taskRepository;
    @Autowired
    private UserRepository        userRepository;
    @Autowired
    private VersionRepository     versionRepository;
    @Autowired
    private WorklogRepository     worklogRepository;

    /**
     * Check if current user can manage ACL for a product
     * Only admins or users with existing access can manage ACL
     *
     * @param productId the product ID
     * @return true if user can manage ACL
     */
    public boolean canManageProductAcl(UUID productId) {
        if (SecurityUtils.isAdmin()) {
            return true;
        }
        return hasProductAccess(productId);
    }

    /**
     * Gets all product IDs accessible by the current non-administrator user, including soft-deleted products.
     *
     * @return accessible product IDs, or an empty list for guests and unknown users
     */
    public List<UUID> getAccessibleProductIds() {
        String userEmail = SecurityUtils.getUserEmail();
        if (SecurityUtils.GUEST.equals(userEmail)) {
            return List.of();
        }
        return userRepository.findByEmail(userEmail)
                .map(user -> productAclService.getAccessibleProductIds(user.getId()))
                .orElseGet(List::of);
    }

    /**
     * Gets recorded product histories accessible through live or lifecycle-scoped permissions.
     *
     * @return authorized product history IDs
     */
    public List<UUID> getAccessibleHistoryProductIds() {
        return planningChangeService.historyProductIds().stream().filter(this::hasProductHistoryAccess).toList();
    }

    /**
     * Checks current permissions for live products and lifecycle permissions for absent products.
     * Historical group grants require current group membership.
     *
     * @param productId product whose history is requested
     * @return true when the current user may inspect or replay the product history
     */
    public boolean hasProductHistoryAccess(UUID productId) {
        String userEmail = SecurityUtils.getUserEmail();
        if (SecurityUtils.GUEST.equals(userEmail)) {
            return false;
        }
        if (SecurityUtils.isAdmin()) {
            return true;
        }
        if (productRepository.existsById(productId)) {
            return hasProductAccess(productId);
        }
        return userRepository.findByEmail(userEmail).map(user -> {
            List<UUID> groupIds = userGroupRepository.findGroupsByUserId(user.getId()).stream()
                    .map(group -> group.getId()).toList();
            return planningChangeService.historicalProductAcl(productId).stream()
                    .anyMatch(permission -> user.getId().equals(permission.getUserId()) || groupIds.contains(permission.getGroupId()));
        }).orElse(false);
    }

    /**
     * Get the product ID for a feature
     *
     * @param featureId the feature ID
     * @return the product ID, or null if not found
     */
    public UUID getProductIdForFeature(UUID featureId) {
        return featureRepository.findById(featureId)
                .flatMap(feature -> versionRepository.findById(feature.getVersionId()))
                .map(VersionDAO::getProductId)
                .orElse(null);
    }

    /**
     * Get the product ID for a sprint
     *
     * @param sprintId the sprint ID
     * @return the product ID, or null if not found
     */
    public UUID getProductIdForSprint(UUID sprintId) {
        return sprintRepository.findById(sprintId)
                .flatMap(sprint -> featureRepository.findById(sprint.getFeatureId()))
                .flatMap(feature -> versionRepository.findById(feature.getVersionId()))
                .map(VersionDAO::getProductId)
                .orElse(null);
    }

    /**
     * Get the product ID for a task
     *
     * @param taskId the task ID
     * @return the product ID, or null if not found
     */
    public UUID getProductIdForTask(UUID taskId) {
        return taskRepository.findById(taskId)
                .flatMap(task -> sprintRepository.findById(task.getSprintId()))
                .flatMap(sprint -> featureRepository.findById(sprint.getFeatureId()))
                .flatMap(feature -> versionRepository.findById(feature.getVersionId()))
                .map(VersionDAO::getProductId)
                .orElse(null);
    }

    /**
     * Get the product ID for a version
     *
     * @param versionId the version ID
     * @return the product ID, or null if not found
     */
    public UUID getProductIdForVersion(UUID versionId) {
        return versionRepository.findById(versionId)
                .map(VersionDAO::getProductId)
                .orElse(null);
    }

    /**
     * Check if current user has access to a feature
     *
     * @param featureId the feature ID
     * @return true if user has access
     */
    public boolean hasFeatureAccess(UUID featureId) {
        return featureRepository.findById(featureId)
                .flatMap(feature -> versionRepository.findById(feature.getVersionId()))
                .map(VersionDAO::getProductId)
                .map(this::hasProductAccess)
                .orElse(false);
    }

    /**
     * Check if current user has access to a product
     *
     * @param productId the product ID
     * @return true if user has access
     */
    public boolean hasProductAccess(UUID productId) {
        String userEmail = SecurityUtils.getUserEmail();
        if (SecurityUtils.GUEST.equals(userEmail)) {
            return false;
        }

        // Admin has access to everything
        if (SecurityUtils.isAdmin()) {
            return true;
        }

        // Check ACL
        Optional<UserDAO> user = userRepository.findByEmail(userEmail);
        return user.isPresent() && productRepository.existsById(productId)
                && productAclService.hasUserAccess(productId, user.get().getId());
    }

    /**
     * Check if current user has access to a product by its name.
     *
     * @param name the product name
     * @return true if user has access
     */
    public boolean hasProductAccessByName(String name) {
        var product = productRepository.findByName(name);
        if (product == null) {
            return false;
        }
        return hasProductAccess(product.getId());
    }

    /**
     * Check if current user has access to a sprint
     *
     * @param sprintId the sprint ID
     * @return true if user has access
     */
    public boolean hasSprintAccess(UUID sprintId) {
        return sprintRepository.findById(sprintId)
                .flatMap(sprint -> featureRepository.findById(sprint.getFeatureId()))
                .flatMap(feature -> versionRepository.findById(feature.getVersionId()))
                .map(VersionDAO::getProductId)
                .map(this::hasProductAccess)
                .orElse(false);
    }

    /**
     * Check if current user has access to a task
     *
     * @param taskId the task ID
     * @return true if user has access
     */
    public boolean hasTaskAccess(UUID taskId) {
        return taskRepository.findById(taskId)
                .flatMap(task -> sprintRepository.findById(task.getSprintId()))
                .flatMap(sprint -> featureRepository.findById(sprint.getFeatureId()))
                .flatMap(feature -> versionRepository.findById(feature.getVersionId()))
                .map(VersionDAO::getProductId)
                .map(this::hasProductAccess)
                .orElse(false);
    }

    /**
     * Check if current user may save several tasks at once. This needs access to the sprint in which each task is now
     * and to the sprint in which it is saved.
     *
     * @param tasks the changed tasks
     * @return true if user has access to all of them, false also if a task does not exist
     */
    public boolean hasAccessToTasks(List<TaskDAO> tasks) {
        Set<UUID> taskIds   = new HashSet<>();
        Set<UUID> sprintIds = new HashSet<>();
        for (TaskDAO task : tasks) {
            if (task.getId() == null || task.getSprintId() == null) {
                return false;
            }
            taskIds.add(task.getId());
            sprintIds.add(task.getSprintId());
        }
        List<TaskDAO> saved = taskRepository.findAllById(taskIds);
        saved.forEach(task -> sprintIds.add(task.getSprintId()));
        return saved.size() == taskIds.size() && sprintIds.stream().allMatch(this::hasSprintAccess);
    }

    /**
     * Check if current user has access to a version
     *
     * @param versionId the version ID
     * @return true if user has access
     */
    public boolean hasVersionAccess(UUID versionId) {
        return versionRepository.findById(versionId)
                .map(VersionDAO::getProductId)
                .map(this::hasProductAccess)
                .orElse(false);
    }

    /**
     * Check if current user has access to a saved work log
     *
     * @param worklogId the work log ID
     * @return true if user has access to its sprint
     */
    public boolean hasWorklogAccess(UUID worklogId) {
        return worklogRepository.findById(worklogId)
                .map(worklog -> hasSprintAccess(worklog.getSprintId()))
                .orElse(false);
    }

    /**
     * Check if current user may save work logs with the task and the sprint that they name. The sprint can differ from
     * the sprint of the task, because a task that moves leaves its work logs behind. So both are checked.
     *
     * @param worklogs new or changed work logs
     * @return true if user has access to all of them
     */
    public boolean canSaveWorklogs(List<WorklogDAO> worklogs) {
        return worklogs.stream().noneMatch(worklog -> worklog.getTaskId() == null || worklog.getSprintId() == null)
                && worklogs.stream().map(WorklogDAO::getSprintId).distinct().allMatch(this::hasSprintAccess)
                && worklogs.stream().map(WorklogDAO::getTaskId).distinct().allMatch(this::hasTaskAccess);
    }
}
