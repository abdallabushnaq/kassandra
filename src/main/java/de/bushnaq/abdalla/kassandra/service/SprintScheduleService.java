/*
 *
 * Copyright (C) 2026 Abdalla Bushnaq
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

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dao.SprintDAO;
import de.bushnaq.abdalla.kassandra.dao.TaskDAO;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.dto.Worklog;
import de.bushnaq.abdalla.kassandra.report.gantt.SprintDates;
import de.bushnaq.abdalla.kassandra.repository.SprintRepository;
import de.bushnaq.abdalla.kassandra.repository.TaskRepository;
import de.bushnaq.abdalla.kassandra.repository.UserRepository;
import de.bushnaq.abdalla.kassandra.repository.WorklogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Calculates the planned dates of a sprint and saves them, so that all pages show the same dates.
 */
@Service
@RequiredArgsConstructor
public class SprintScheduleService {
    private final JsonMapper            jsonMapper;
    private final PlanningChangeService planningChangeService;
    private final SprintRepository      sprintRepository;
    private final TaskRepository        taskRepository;
    private final UserRepository        userRepository;
    private final WorklogRepository     worklogRepository;

    /**
     * Calculates the dates after the plan was changed. Nothing is saved if they are still the same. The dates of a closed
     * sprint never change, and the backlog has none.
     *
     * @param sprintId the sprint
     * @throws ResponseStatusException if the sprint does not exist, or if its tasks wait for each other
     */
    @Transactional
    public void schedule(UUID sprintId) {
        SprintDAO saved = sprintRepository.findById(sprintId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sprint not found"));
        if (saved.getStatus() == Status.CLOSED || DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME.equals(saved.getName())) {
            return;
        }
        planningChangeService.lockProduct(planningChangeService.resolveProductId(saved));
        List<TaskDAO> tasks  = taskRepository.findBySprintIdOrderByOrderIdAsc(sprintId);
        LocalDateTime now    = ParameterOptions.getLocalNow();
        Sprint        sprint = copy(saved, tasks);
        if (!sprint.getTasks().isEmpty()) {
            SprintDates.calculate(sprint, now);
            if (!SprintDates.isComplete(sprint)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The dates cannot be calculated. Check if tasks wait for each other");
            }
        }
        if (!SprintDates.hasWork(sprint)) {
            // Without work there is no end. A running sprint keeps the dates that it had.
            boolean planned = saved.getStatus() == Status.CREATED;
            sprint.setStart(planned ? null : saved.getStart());
            sprint.setEnd(planned ? null : saved.getEnd());
        }
        save(saved, tasks, sprint);
    }

    /** The calculation works on the same objects as the pages. The stored ones stay as they are. */
    private Sprint copy(SprintDAO saved, List<TaskDAO> tasks) {
        Sprint sprint = jsonMapper.convertValue(saved, Sprint.class);
        sprint.initialize();
        sprint.initUserMap(copy(userRepository.findBySprintId(saved.getId()), User.class));
        sprint.initTaskMap(copy(tasks, Task.class), copy(worklogRepository.findBySprintId(saved.getId()), Worklog.class));
        // The planned start can be saved while the tasks have no dates
        sprint.setStart(saved.getStart());
        sprint.setEnd(saved.getEnd());
        return sprint;
    }

    private <T> List<T> copy(List<?> entities, Class<T> type) {
        return entities.stream().map(entity -> jsonMapper.convertValue(entity, type)).toList();
    }

    private void save(SprintDAO stored, List<TaskDAO> tasks, Sprint sprint) {
        Map<UUID, Task>    dates   = sprint.getTasks().stream().collect(Collectors.toMap(Task::getId, Function.identity()));
        Map<TaskDAO, Task> changed = new LinkedHashMap<>();
        for (TaskDAO task : tasks) {
            Task calculated = dates.get(task.getId());
            if (calculated != null && isDifferent(task, calculated)) {
                changed.put(task, calculated);
            }
        }
        if (changed.isEmpty() && Objects.equals(stored.getStart(), sprint.getStart()) && Objects.equals(stored.getEnd(), sprint.getEnd())) {
            return;
        }
        planningChangeService.changeSprint(stored, changed.keySet(), List.of(), List.of(), "Calculated dates", () -> {
            changed.forEach((task, calculated) -> {
                task.setStart(calculated.getStart());
                task.setFinish(calculated.getFinish());
                task.setDuration(calculated.getDuration());
                task.setCritical(calculated.isCritical());
                if (calculated.isDeliveryBufferTask()) {
                    task.setMinEstimate(calculated.getMinEstimate());
                }
            });
            stored.setStart(sprint.getStart());
            stored.setEnd(sprint.getEnd());
        });
    }

    private static boolean isDifferent(TaskDAO task, Task calculated) {
        return !Objects.equals(task.getStart(), calculated.getStart()) || !Objects.equals(task.getFinish(), calculated.getFinish())
                || !Objects.equals(task.getDuration(), calculated.getDuration()) || task.isCritical() != calculated.isCritical()
                || calculated.isDeliveryBufferTask() && !Objects.equals(orZero(task.getMinEstimate()), orZero(calculated.getMinEstimate()));
    }

    private static Duration orZero(Duration duration) {
        return duration == null ? Duration.ZERO : duration;
    }
}
