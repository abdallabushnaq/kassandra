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
import de.bushnaq.abdalla.kassandra.service.insights.BurndownExplanationService;
import de.bushnaq.abdalla.kassandra.service.insights.QualityBoardUtil;
import de.bushnaq.abdalla.kassandra.service.insights.bottleneck.BottleneckImpactContributor;
import de.bushnaq.abdalla.kassandra.service.insights.bottleneck.BottleneckSimulationImpact;
import de.bushnaq.abdalla.kassandra.service.insights.overrun.OverrunImpactContributor;
import de.bushnaq.abdalla.kassandra.service.insights.overrun.OverrunSimulationImpact;
import de.bushnaq.abdalla.kassandra.service.insights.sickleave.SickLeaveImpactContributor;
import de.bushnaq.abdalla.kassandra.service.insights.sickleave.SickLeaveSimulationImpact;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.WorklogReplaySimulator;
import de.bushnaq.abdalla.kassandra.util.AbstractTestUtil;
import net.sf.mpxj.ProjectCalendar;
import net.sf.mpxj.ProjectFile;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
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

    @Test
    void explanationKeepsAllSimulationSummariesAndHandlesMissingMaximum() {
        Sprint sprint = mock(Sprint.class);
        Task task = mock(Task.class);
        when(task.isTask()).thenReturn(true);
        when(task.isImpactOnCost()).thenReturn(true);
        when(task.getMaxEstimate()).thenReturn(DAY);
        when(sprint.getTasks()).thenReturn(List.of(task));

        var now = MONDAY.plusDays(2).atStartOfDay();
        var sickLeave = mock(SickLeaveImpactContributor.class);
        var overrun = mock(OverrunImpactContributor.class);
        var bottleneck = mock(BottleneckImpactContributor.class);
        var service = new BurndownExplanationService();
        ReflectionTestUtils.setField(service, "sickLeaveImpactContributor", sickLeave);
        ReflectionTestUtils.setField(service, "overrunImpactContributor", overrun);
        ReflectionTestUtils.setField(service, "bottleneckImpactContributor", bottleneck);
        var sickImpact = new SickLeaveSimulationImpact(DAY, Duration.ZERO, DAY, DAY, Duration.ZERO, DAY, null);
        var overrunImpact = new OverrunSimulationImpact(DAY, Duration.ZERO, DAY, DAY, Duration.ZERO, DAY,
                Map.of(), 2, 1, 3, null);
        var bottleneckImpact = new BottleneckSimulationImpact(DAY, Duration.ZERO, DAY, DAY, Duration.ZERO, DAY,
                Map.of(), 4, 2, 5, null);
        when(sickLeave.evaluateWithSimulation(sprint, now)).thenReturn(sickImpact);
        when(overrun.evaluateWithSimulation(sprint, now)).thenReturn(overrunImpact);
        when(bottleneck.evaluateWithSimulation(sprint, now)).thenReturn(bottleneckImpact);
        var details = mock(QualityBoardUtil.SprintDetails.class);

        try (MockedStatic<QualityBoardUtil> qualityBoard = mockStatic(QualityBoardUtil.class)) {
            qualityBoard.when(() -> QualityBoardUtil.calculateSprintDetails(sprint, now)).thenReturn(details);
            var result = service.explainWithSimulation(sprint, now);
            assertSame(details, result.sprintDetails());
            assertEquals(DAY, result.sickLeaveImpact().sickLeaveEffortDelay());
            assertEquals(2, result.overrunImpact().taskEffortDelayDays());
            assertEquals(4, result.bottleneckImpact().taskEffortDelayDays());
            verify(overrun).evaluateWithSimulation(sprint, now);

            when(task.getMaxEstimate()).thenReturn(Duration.ZERO);
            var missingMaximum = service.explainWithSimulation(sprint, now);
            assertNotNull(missingMaximum.overrunImpact().unavailableReason());
            assertEquals(DAY, missingMaximum.sickLeaveImpact().sickLeaveEffortDelay());
            assertEquals(4, missingMaximum.bottleneckImpact().taskEffortDelayDays());
            verify(overrun).evaluateWithSimulation(sprint, now);
        }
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
