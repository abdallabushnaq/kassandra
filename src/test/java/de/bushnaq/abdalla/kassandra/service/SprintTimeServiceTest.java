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
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.repository.TaskRepository;
import de.bushnaq.abdalla.kassandra.repository.WorklogRepository;
import de.bushnaq.abdalla.kassandra.service.insights.SprintDataLoader;
import de.bushnaq.abdalla.kassandra.service.insights.SprintDelay;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Checks that the times of a sprint come from the logged work.
 */
@Tag("UnitTest")
class SprintTimeServiceTest {
    private final SprintDataLoader  sprintDataLoader  = mock(SprintDataLoader.class);
    private final TaskRepository    taskRepository    = mock(TaskRepository.class);
    private final WorklogRepository worklogRepository = mock(WorklogRepository.class);
    private final SprintTimeService service           = new SprintTimeService(sprintDataLoader, taskRepository, worklogRepository);

    private static Sprint createSprint(Status status) {
        Sprint sprint = new Sprint();
        sprint.setId(UUID.randomUUID());
        sprint.setStatus(status);
        sprint.setWorked(Duration.ofHours(99));
        sprint.setRemaining(Duration.ofHours(99));
        return sprint;
    }

    private static TaskRepository.TaskEstimate createTask(UUID id, Sprint sprint, int hours) {
        TaskRepository.TaskEstimate task = mock(TaskRepository.TaskEstimate.class);
        when(task.getId()).thenReturn(id);
        when(task.getSprintId()).thenReturn(sprint.getId());
        when(task.getMinEstimate()).thenReturn(Duration.ofHours(hours));
        return task;
    }

    private static WorklogRepository.LoggedTime createLog(UUID taskId, int spent, int remaining) {
        WorklogRepository.LoggedTime log = mock(WorklogRepository.LoggedTime.class);
        when(log.getTaskId()).thenReturn(taskId);
        when(log.getTimeSpent()).thenReturn(Duration.ofHours(spent));
        when(log.getRemaining()).thenReturn(Duration.ofHours(remaining));
        return log;
    }

    @Test
    void newestLogGivesTheRemainingTimeAndTasksWithoutLogsKeepTheirEstimate() {
        Sprint sprint = createSprint(Status.STARTED);
        UUID   first  = UUID.randomUUID();
        var    tasks  = List.of(createTask(first, sprint, 10), createTask(UUID.randomUUID(), sprint, 5));
        var    logs   = List.of(createLog(first, 4, 6), createLog(first, 3, 1));
        when(taskRepository.findEstimatesBySprintIdIn(any())).thenReturn(tasks);
        when(worklogRepository.findTimesBySprintIdIn(any())).thenReturn(logs);
        service.refreshTimes(List.of(sprint));
        assertEquals(Duration.ofHours(7), sprint.getWorked());
        assertEquals(Duration.ofHours(6), sprint.getRemaining());
    }

    @Test
    void theRestOfAMovedTaskIsNotLeft() {
        Sprint sprint = createSprint(Status.STARTED);
        UUID   moved  = UUID.randomUUID();
        var    task   = createTask(moved, sprint, 10);
        when(task.getMovedTo()).thenReturn(UUID.randomUUID());
        var    tasks  = List.of(task, createTask(UUID.randomUUID(), sprint, 5));
        var    logs   = List.of(createLog(moved, 4, 6));
        when(taskRepository.findEstimatesBySprintIdIn(any())).thenReturn(tasks);
        when(worklogRepository.findTimesBySprintIdIn(any())).thenReturn(logs);
        service.refreshTimes(List.of(sprint));
        assertEquals(Duration.ofHours(4), sprint.getWorked());
        assertEquals(Duration.ofHours(5), sprint.getRemaining());
    }

    @Test
    void delayIsOnlyCalculatedAgainAfterAChange() {
        LocalDateTime now    = ParameterOptions.getLocalNow();
        Sprint        sprint = createSprint(Status.STARTED);
        sprint.setStart(now.minusDays(14));
        sprint.setEnd(now.plusDays(14));
        UUID id       = UUID.randomUUID();
        var  tasks    = List.of(createTask(id, sprint, 10));
        var  firstLog = List.of(createLog(id, 1, 9));
        var  moreLogs = List.of(createLog(id, 1, 9), createLog(id, 1, 8));
        when(taskRepository.findEstimatesBySprintIdIn(any())).thenReturn(tasks);
        when(worklogRepository.findTimesBySprintIdIn(any())).thenReturn(firstLog);
        Sprint loaded = createSprint(Status.STARTED);
        loaded.setStart(sprint.getStart());
        loaded.setEnd(sprint.getEnd());
        loaded.setWorked(Duration.ofHours(1));
        loaded.setRemaining(Duration.ofHours(9));
        when(sprintDataLoader.load(any(), any())).thenReturn(loaded);

        service.refreshTimes(List.of(sprint));
        service.refreshTimes(List.of(sprint));
        verify(sprintDataLoader, times(1)).load(any(), any());
        assertEquals(SprintDelay.of(loaded, now).scheduleFraction(), sprint.getPlanDelayFraction(), 0.01);

        when(worklogRepository.findTimesBySprintIdIn(any())).thenReturn(moreLogs);
        service.refreshTimes(List.of(sprint));
        verify(sprintDataLoader, times(2)).load(any(), any());
    }

    @Test
    void aLateSprintGetsItsForecastAndTheReasonIfThereIsNone() {
        LocalDateTime now    = ParameterOptions.getLocalNow();
        Sprint        sprint = createSprint(Status.STARTED);
        sprint.setStart(now.minusDays(28));
        sprint.setEnd(now.minusDays(7));
        sprint.setReleaseDate(now.minusDays(20)); // saved long ago
        Sprint loaded = createSprint(Status.STARTED);
        loaded.setStart(sprint.getStart());
        loaded.setEnd(sprint.getEnd());
        loaded.setReleaseDate(now.plusDays(3));
        when(sprintDataLoader.load(any(), any())).thenReturn(loaded);
        service.refreshTimes(List.of(sprint));
        assertEquals(now.plusDays(3), sprint.getReleaseDate());

        var tasks = List.of(createTask(UUID.randomUUID(), sprint, 10));
        when(taskRepository.findEstimatesBySprintIdIn(any())).thenReturn(tasks);
        loaded.setReleaseDate(null);
        loaded.setForecastProblem("no person");
        service.refreshTimes(List.of(sprint));
        assertNull(sprint.getReleaseDate());
        assertEquals("no person", sprint.getForecastProblem());
    }

    @Test
    void onlyStartedSprintsAreRead() {
        Sprint closed = createSprint(Status.CLOSED);
        service.refreshTimes(List.of(closed));
        assertEquals(Duration.ofHours(99), closed.getWorked());
        verifyNoInteractions(taskRepository, worklogRepository);
    }
}
