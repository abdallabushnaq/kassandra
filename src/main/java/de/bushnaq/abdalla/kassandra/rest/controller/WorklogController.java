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

import de.bushnaq.abdalla.kassandra.dao.WorklogDAO;
import de.bushnaq.abdalla.kassandra.repository.UserRepository;
import de.bushnaq.abdalla.kassandra.repository.WorklogRepository;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.service.AclSecurityService;
import de.bushnaq.abdalla.kassandra.service.PlanningChangeService;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/worklog")
public class WorklogController {

    @Autowired
    EntityManager entityManager;
    @Autowired
    private AclSecurityService aclSecurityService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private WorklogRepository worklogRepository;
    @Autowired
    private PlanningChangeService planningChangeService;

    @DeleteMapping("/{id}")
    @PreAuthorize("@aclSecurityService.hasWorklogAccess(#id) or hasRole('ADMIN')")
    public void delete(@PathVariable UUID id) {
        planningChangeService.delete(WorklogDAO.class, id, "Deleted worklog");
    }

    @GetMapping("/{id}")
    @PreAuthorize("@aclSecurityService.hasWorklogAccess(#id) or hasRole('ADMIN')")
    public Optional<WorklogDAO> get(@PathVariable UUID id) {
        Optional<WorklogDAO> task = worklogRepository.findById(id);
        return task;
    }

    @GetMapping()
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public List<WorklogDAO> getAll() {
        List<WorklogDAO> worklogs = worklogRepository.findAll();
        if (SecurityUtils.isAdmin()) {
            return worklogs;
        }
        // Each sprint is checked once
        Map<UUID, Boolean> access = new HashMap<>();
        return worklogs.stream()
                .filter(worklog -> access.computeIfAbsent(worklog.getSprintId(), aclSecurityService::hasSprintAccess))
                .toList();
    }

    /**
     * Finds the work that the current user has logged. It is their own work, so the access to the sprints does not matter.
     *
     * @param from the first day
     * @return the work logs since this day, also those of closed sprints
     */
    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public List<WorklogDAO> getMine(@RequestParam LocalDate from) {
        return userRepository.findByEmail(SecurityUtils.getUserEmail())
                .map(user -> worklogRepository.findByAuthorIdAndStartGreaterThanEqual(user.getId(), from.atStartOfDay())).orElse(List.of());
    }

    @GetMapping("/sprint/{sprintId}")
    @PreAuthorize("@aclSecurityService.hasSprintAccess(#sprintId) or hasRole('ADMIN')")
    public List<WorklogDAO> getBySprintId(@PathVariable UUID sprintId) {
        return worklogRepository.findBySprintId(sprintId);
    }

    @PostMapping
    @PreAuthorize("@aclSecurityService.canSaveWorklogs({#worklog}) or hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<WorklogDAO> save(@RequestBody WorklogDAO worklog) {
        planningChangeService.persist(worklog, "Created worklog");
        return ResponseEntity.ok(worklog);
    }

    /**
     * Batch-saves a list of worklogs in a single transaction.
     * <p>
     * The user needs access to the tasks and sprints of all worklogs. Each of them is checked once.
     * </p>
     *
     * @param worklogs list of worklogs to persist
     * @return the saved worklogs including their server-assigned IDs
     */
    @PostMapping("/batch")
    @PreAuthorize("@aclSecurityService.canSaveWorklogs(#worklogs) or hasRole('ADMIN')")
    public ResponseEntity<List<WorklogDAO>> saveBatch(@RequestBody List<WorklogDAO> worklogs) {
        return ResponseEntity.ok(planningChangeService.persistBatch(worklogs, "Created worklog batch"));
    }

    @PutMapping
    @PreAuthorize("(@aclSecurityService.hasWorklogAccess(#worklog.id) and @aclSecurityService.canSaveWorklogs({#worklog})) or hasRole('ADMIN')")
    public WorklogDAO update(@RequestBody WorklogDAO worklog) {
        return planningChangeService.update(worklog, "Updated worklog");
    }

}