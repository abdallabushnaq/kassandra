/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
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

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.rest.api.SprintApi;
import de.bushnaq.abdalla.kassandra.rest.api.TaskApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.rest.api.WorklogApi;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Loads an authorized sprint and initializes its scheduling data for analysis.
 */
@Service
public class SprintDataLoader {
    @Autowired
    @Qualifier("aiSprintApi")
    private SprintApi sprintApi;
    @Autowired
    private TaskApi taskApi;
    @Autowired
    @Qualifier("aiUserApi")
    private UserApi userApi;
    @Autowired
    private WorklogApi worklogApi;

    /**
     * Loads the sprint and its associated scheduling data as the current user.
     *
     * @param sprintId identifier of the sprint to load
     * @param now timestamp for recalculating the sprint
     * @return an initialized and recalculated sprint
     * @throws IllegalArgumentException if the sprint does not exist
     * @throws NullPointerException if either argument is null
     */
    public Sprint load(UUID sprintId, LocalDateTime now) {
        Objects.requireNonNull(sprintId, "sprintId");
        Objects.requireNonNull(now, "now");
        Sprint sprint = sprintApi.getById(sprintId);
        if (sprint == null) {
            throw new IllegalArgumentException("Sprint not found: " + sprintId);
        }
        sprint.initialize();
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        var users = loadAsync(authentication, () -> userApi.getAll(sprintId));
        var tasks = loadAsync(authentication, () -> taskApi.getAll(sprintId));
        var worklogs = loadAsync(authentication, () -> worklogApi.getAll(sprintId));
        CompletableFuture.allOf(users, tasks, worklogs).join();
        sprint.initUserMap(users.join());
        sprint.initTaskMap(tasks.join(), worklogs.join());
        sprint.recalculate(now);
        return sprint;
    }

    private static <T> CompletableFuture<T> loadAsync(Authentication authentication, Supplier<T> loader) {
        return CompletableFuture.supplyAsync(() -> {
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            try {
                return loader.get();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }
}
