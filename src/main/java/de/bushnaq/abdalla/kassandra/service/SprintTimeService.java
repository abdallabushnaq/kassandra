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

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.repository.TaskRepository;
import de.bushnaq.abdalla.kassandra.repository.WorklogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Calculates the worked and remaining time of sprints without loading their tasks completely.
 */
@Service
@RequiredArgsConstructor
public class SprintTimeService {
    private final TaskRepository    taskRepository;
    private final WorklogRepository worklogRepository;

    /**
     * Replaces the saved times of the started sprints by the logged times, like the Quality Board does. The saved
     * times can be old, because they are not updated when somebody logs work.
     *
     * @param sprints sprints that the user may see; they are changed, but not saved
     */
    public void refreshTimes(List<Sprint> sprints) {
        Map<UUID, Sprint> started = sprints.stream().filter(sprint -> sprint.getStatus() == Status.STARTED)
                .collect(Collectors.toMap(Sprint::getId, Function.identity()));
        if (started.isEmpty()) {
            return;
        }
        started.values().forEach(sprint -> {
            sprint.setWorked(Duration.ZERO);
            sprint.setRemaining(Duration.ZERO);
        });
        Map<UUID, Duration> worked    = new HashMap<>();
        Map<UUID, Duration> remaining = new HashMap<>();
        for (WorklogRepository.LoggedTime time : worklogRepository.findTimesBySprintIdIn(started.keySet())) {
            worked.merge(time.getTaskId(), time.getTimeSpent(), Duration::plus);
            remaining.put(time.getTaskId(), time.getRemaining()); // the newest work log is the last one
        }
        for (TaskRepository.TaskEstimate task : taskRepository.findEstimatesBySprintIdIn(started.keySet())) {
            Sprint   sprint  = started.get(task.getSprintId());
            Duration planned = task.getMinEstimate() == null ? Duration.ZERO : task.getMinEstimate();
            sprint.setWorked(sprint.getWorked().plus(worked.getOrDefault(task.getId(), Duration.ZERO)));
            sprint.setRemaining(sprint.getRemaining().plus(remaining.getOrDefault(task.getId(), planned)));
        }
    }
}
