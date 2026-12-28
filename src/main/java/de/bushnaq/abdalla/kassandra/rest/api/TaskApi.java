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

package de.bushnaq.abdalla.kassandra.rest.api;

import de.bushnaq.abdalla.kassandra.dto.Task;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Service
public class TaskApi extends AbstractApi {

    public TaskApi(RestTemplate restTemplate, JsonMapper jsonMapper, String baseUrl) {
        super(restTemplate, jsonMapper, baseUrl);
    }

    @Autowired
    public TaskApi(RestTemplate restTemplate, JsonMapper jsonMapper) {
        super(restTemplate, jsonMapper);
    }

    public TaskApi() {

    }


    public void deleteById(UUID taskId) throws org.springframework.web.client.RestClientException {
        executeWithErrorHandling(() -> restTemplate.exchange(
                getBaseUrl() + "/task/{id}",
                HttpMethod.DELETE,
                createHttpEntity(),
                Void.class,
                taskId
        ));
    }

    public List<Task> getAll(UUID sprintId) {
        ResponseEntity<Task[]> response = executeWithErrorHandling(() -> restTemplate.exchange(
                getBaseUrl() + "/task/sprint/{sprintId}",
                HttpMethod.GET,
                createHttpEntity(),
                Task[].class,
                sprintId
        ));
        Task[] body = response.getBody();
        if (body == null) {
            return new ArrayList<>();
        }
        return new ArrayList<>(Arrays.asList(body));
    }

    public List<Task> getAll() {
        ResponseEntity<Task[]> response = executeWithErrorHandling(() -> restTemplate.exchange(
                getBaseUrl() + "/task",
                HttpMethod.GET,
                createHttpEntity(),
                Task[].class
        ));
        Task[] body = response.getBody();
        if (body == null) {
            return new ArrayList<>();
        }
        return new ArrayList<>(Arrays.asList(body));
    }

    public Task getById(UUID id) {
        ResponseEntity<Task> response = executeWithErrorHandling(() -> restTemplate.exchange(
                getBaseUrl() + "/task/{id}",
                HttpMethod.GET,
                createHttpEntity(),
                Task.class,
                id
        ));
        return response.getBody();
    }

    /**
     * Reads the tasks that the current user has to do: assigned to them, not finished, and in a running sprint.
     *
     * @return the tasks, without their work logs
     */
    public List<Task> getMine() {
        ResponseEntity<Task[]> response = executeWithErrorHandling(() -> restTemplate.exchange(
                getBaseUrl() + "/task/mine",
                HttpMethod.GET,
                createHttpEntity(),
                Task[].class
        ));
        Task[] body = response.getBody();
        return body == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(body));
    }

    public Task persist(Task task) {
        ResponseEntity<Task> response = executeWithErrorHandling(() -> restTemplate.exchange(
                getBaseUrl() + "/task",
                HttpMethod.POST,
                createHttpEntity(task),
                Task.class
        ));
        return response.getBody();
    }

    public void update(Task task) {
        String a = task.getName();
        executeWithErrorHandling(() -> restTemplate.exchange(
                getBaseUrl() + "/task",
                HttpMethod.PUT,
                createHttpEntity(task),
                Void.class
        ));
    }

    /**
     * Batch-updates a list of tasks belonging to the given sprint in a single HTTP call.
     * <p>
     * Prefer this over calling {@link #update(Task)} in a loop whenever all tasks share the same sprint.
     * </p>
     *
     * @param tasks    the tasks to update
     * @param sprintId the sprint all tasks belong to (used for server-side ACL check)
     */
    public void updateBatch(List<Task> tasks, UUID sprintId) {
        if (tasks == null || tasks.isEmpty()) {
            return;
        }
        executeWithErrorHandling(() -> restTemplate.exchange(
                getBaseUrl() + "/task/sprint/{sprintId}/batch",
                HttpMethod.PUT,
                createHttpEntity(tasks),
                Void.class,
                sprintId
        ));
    }

    /**
     * Calculates the dates of a sprint and its tasks and saves them. Call this after a change of the plan.
     *
     * @param sprintId the sprint
     */
    public void schedule(UUID sprintId) {
        executeWithErrorHandling(() -> restTemplate.exchange(
                getBaseUrl() + "/task/sprint/{sprintId}/schedule",
                HttpMethod.PUT,
                createHttpEntity(),
                Void.class,
                sprintId
        ));
    }

    public void updateTaskStatus(UUID taskId, de.bushnaq.abdalla.kassandra.dto.TaskStatus newStatus) {
        executeWithErrorHandling(() -> restTemplate.exchange(
                getBaseUrl() + "/task/{id}/status/{status}",
                HttpMethod.PUT,
                createHttpEntity(),
                Void.class,
                taskId,
                newStatus
        ));
    }
}
