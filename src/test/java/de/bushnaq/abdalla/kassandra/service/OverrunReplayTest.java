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

package de.bushnaq.abdalla.kassandra.service;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.Worklog;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.WorklogReplaySimulator;
import de.bushnaq.abdalla.kassandra.util.AbstractTestUtil;
import net.sf.mpxj.ProjectCalendar;
import net.sf.mpxj.ProjectFile;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies maximum-capped replay and restoration independently of external services.
 */
@Tag("UnitTest")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OverrunReplayTest extends AbstractTestUtil {
    private static final Duration  DAY    = Duration.ofMinutes(450);
    private static final LocalDate MONDAY = LocalDate.of(2026, 3, 2);

    @Test
    void capsOverrunAndReusesCapacityForDependentWork() {
        Sprint          sprint   = mock(Sprint.class);
        ProjectCalendar calendar = new ProjectFile().addDefaultBaseCalendar();
        when(sprint.getStart()).thenReturn(MONDAY.atTime(8, 0));
        when(sprint.getCalendar()).thenReturn(calendar);
        when(sprint.getUserMap()).thenReturn(Map.of());
        Task first  = task(sprint, "first", Duration.ofHours(3), Duration.ofHours(6), Duration.ZERO, MONDAY);
        Task second = task(sprint, "second", Duration.ofHours(4), Duration.ofHours(4), Duration.ZERO, MONDAY);
        second.addPredecessor(first, true);
        when(sprint.getTasks()).thenReturn(List.of(first, second));
        when(sprint.getTaskById(first.getId())).thenReturn(first);
        when(sprint.getTaskById(second.getId())).thenReturn(second);

        var result = WorklogReplaySimulator.replayWithoutOverrun(sprint, MONDAY.plusDays(4).atStartOfDay());

        assertEquals(Duration.ofHours(3), result.tasksById().get(first.getId()).timeSpent());
        assertEquals(MONDAY, result.tasksById().get(first.getId()).lastWorklogDate());
        assertEquals(MONDAY, result.tasksById().get(second.getId()).firstWorklogDate());
        assertEquals(Duration.ofHours(4), result.tasksById().get(second.getId()).timeSpent());
        assertEquals(Duration.ofHours(6), first.getTimeSpent());
        assertEquals(Duration.ZERO, first.getRemainingEstimate());
        assertEquals(1, first.getWorklogs().size());
        assertEquals(Duration.ofHours(6), first.getWorklogs().getFirst().getTimeSpent());
    }

    @Test
    void isolatedReplayRetainsAbsencesAndUncappedEffort() {
        Sprint          sprint   = mock(Sprint.class);
        ProjectCalendar calendar = new ProjectFile().addDefaultBaseCalendar();
        calendar.addCalendarException(MONDAY, MONDAY);
        when(sprint.getStart()).thenReturn(MONDAY.atTime(8, 0));
        when(sprint.getCalendar()).thenReturn(calendar);
        when(sprint.getUserMap()).thenReturn(Map.of());
        Task task = task(sprint, "task", Duration.ofHours(3), Duration.ofHours(6), Duration.ZERO, MONDAY);
        when(sprint.getTasks()).thenReturn(List.of(task));
        when(sprint.getTaskById(task.getId())).thenReturn(task);

        var result = WorklogReplaySimulator.replayWithoutExternalContention(sprint, MONDAY.plusDays(3).atStartOfDay());
        assertEquals(MONDAY.plusDays(1), result.tasksById().get(task.getId()).firstWorklogDate());
        assertEquals(Duration.ofHours(6), result.tasksById().get(task.getId()).timeSpent());
        assertEquals(Duration.ofHours(6), task.getTimeSpent());
        assertEquals(Duration.ZERO, task.getRemainingEstimate());
        assertSame(calendar, sprint.getCalendar());
    }

    @Test
    void retainsBelowMaximumAndRejectsMissingMaximum() {
        Sprint sprint = mock(Sprint.class);
        when(sprint.getStart()).thenReturn(MONDAY.atTime(8, 0));
        when(sprint.getCalendar()).thenReturn(new ProjectFile().addDefaultBaseCalendar());
        when(sprint.getUserMap()).thenReturn(Map.of());
        Task task = task(sprint, "task", DAY.multipliedBy(2), DAY, Duration.ZERO, MONDAY);
        task.getWorklogs().getFirst().setStart(MONDAY.plusDays(1).atTime(8, 0));
        when(sprint.getTasks()).thenReturn(List.of(task));
        when(sprint.getTaskById(task.getId())).thenReturn(task);

        var result = WorklogReplaySimulator.replayWithoutOverrun(sprint, MONDAY.plusDays(2).atStartOfDay());
        assertEquals(DAY, result.tasksById().get(task.getId()).timeSpent());
        assertEquals(MONDAY.plusDays(1), result.tasksById().get(task.getId()).lastWorklogDate());
        task.setMaxEstimate(Duration.ZERO);
        assertThrows(IllegalStateException.class,
                () -> WorklogReplaySimulator.replayWithoutOverrun(sprint, MONDAY.plusDays(2).atStartOfDay()));
        assertEquals(DAY, task.getTimeSpent());
        assertEquals(Duration.ZERO, task.getRemainingEstimate());
    }

    @Test
    void retainsCalendarAbsences() {
        Sprint          sprint   = mock(Sprint.class);
        ProjectCalendar calendar = new ProjectFile().addDefaultBaseCalendar();
        calendar.addCalendarException(MONDAY, MONDAY);
        when(sprint.getStart()).thenReturn(MONDAY.atTime(8, 0));
        when(sprint.getCalendar()).thenReturn(calendar);
        when(sprint.getUserMap()).thenReturn(Map.of());
        Task task = task(sprint, "task", DAY, DAY.multipliedBy(2), Duration.ZERO, MONDAY);
        when(sprint.getTasks()).thenReturn(List.of(task));
        when(sprint.getTaskById(task.getId())).thenReturn(task);

        var result = WorklogReplaySimulator.replayWithoutOverrun(sprint, MONDAY.plusDays(3).atStartOfDay());
        assertEquals(MONDAY.plusDays(1), result.tasksById().get(task.getId()).firstWorklogDate());
        assertSame(calendar, sprint.getCalendar());
    }

    @Test
    void sicknessFreeReplayStillKeepsWorkAboveMaximum() {
        Sprint sprint = mock(Sprint.class);
        when(sprint.getStart()).thenReturn(MONDAY.atTime(8, 0));
        when(sprint.getCalendar()).thenReturn(new ProjectFile().addDefaultBaseCalendar());
        when(sprint.getUserMap()).thenReturn(Map.of());
        Task task = task(sprint, "task", Duration.ofHours(3), Duration.ofHours(6), Duration.ZERO, MONDAY);
        when(sprint.getTasks()).thenReturn(List.of(task));
        when(sprint.getTaskById(task.getId())).thenReturn(task);

        var result = WorklogReplaySimulator.replayWithoutSickLeave(sprint, MONDAY.plusDays(2).atStartOfDay());
        assertEquals(Duration.ofHours(6), result.tasksById().get(task.getId()).timeSpent());
        assertEquals(Duration.ofHours(6), task.getTimeSpent());
    }

    private Task task(Sprint sprint, String key, Duration maximum, Duration spent, Duration remaining, LocalDate start) {
        Task task = new Task();
        task.setName(key);
        task.setMinEstimate(DAY);
        task.setMaxEstimate(maximum);
        task.setStart(start.atTime(8, 0));
        task.setFinish(start.atTime(16, 30));
        task.setSprint(sprint);
        task.setTimeSpent(spent);
        task.setRemainingEstimate(remaining);
        Worklog worklog = new Worklog();
        worklog.setStart(start.atTime(8, 0));
        worklog.setTimeSpent(spent);
        task.setWorklogs(List.of(worklog));
        return task;
    }
}
