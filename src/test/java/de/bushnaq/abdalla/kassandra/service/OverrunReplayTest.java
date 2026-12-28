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

import de.bushnaq.abdalla.kassandra.ai.mcp.AiAssistantService;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.sprint.SprintTools;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.rest.api.*;
import de.bushnaq.abdalla.kassandra.service.insights.SprintDetailsUtil;
import de.bushnaq.abdalla.kassandra.service.insights.SprintDataLoader;
import de.bushnaq.abdalla.kassandra.service.insights.SprintExplanationService;
import de.bushnaq.abdalla.kassandra.service.insights.SprintSimulationBrief;
import de.bushnaq.abdalla.kassandra.service.insights.cascadingdelay.CascadingDelayImpactContributor;
import de.bushnaq.abdalla.kassandra.service.insights.cascadingdelay.CascadingDelaySimulationImpact;
import de.bushnaq.abdalla.kassandra.service.insights.overrun.OverrunImpactContributor;
import de.bushnaq.abdalla.kassandra.service.insights.overrun.OverrunSimulationImpact;
import de.bushnaq.abdalla.kassandra.service.insights.overrun.OverrunSummary;
import de.bushnaq.abdalla.kassandra.service.insights.sickleave.SickLeaveImpactContributor;
import de.bushnaq.abdalla.kassandra.service.insights.sickleave.SickLeaveSimulationImpact;
import de.bushnaq.abdalla.kassandra.service.insights.sickleave.SickLeaveSummary;
import de.bushnaq.abdalla.kassandra.service.insights.simulator.WorklogReplaySimulator;
import de.bushnaq.abdalla.kassandra.util.AbstractTestUtil;
import net.sf.mpxj.ProjectCalendar;
import net.sf.mpxj.ProjectFile;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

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
    @Autowired
    private AiAssistantService aiAssistantService;

    @Test
    @WithMockUser(username = "simulation-user", roles = "USER")
    void loaderChecksSprintAccessBeforeLoadingRelatedData() {
        SprintApi sprintApi = mock(SprintApi.class);
        UserApi userApi = mock(UserApi.class);
        TaskApi taskApi = mock(TaskApi.class);
        WorklogApi worklogApi = mock(WorklogApi.class);
        SprintDataLoader loader = new SprintDataLoader();
        ReflectionTestUtils.setField(loader, "sprintApi", sprintApi);
        ReflectionTestUtils.setField(loader, "userApi", userApi);
        ReflectionTestUtils.setField(loader, "taskApi", taskApi);
        ReflectionTestUtils.setField(loader, "worklogApi", worklogApi);
        UUID id = UUID.randomUUID();
        LocalDateTime now = MONDAY.atStartOfDay();
        when(sprintApi.getById(id)).thenThrow(new IllegalStateException("access denied"));

        assertThrows(IllegalStateException.class, () -> loader.load(id, now));
        verifyNoInteractions(userApi, taskApi, worklogApi);

        Sprint sprint = mock(Sprint.class);
        doReturn(sprint).when(sprintApi).getById(id);
        when(userApi.getAll(id)).thenAnswer(invocation -> {
            assertEquals("simulation-user", SecurityContextHolder.getContext().getAuthentication().getName());
            return List.of();
        });
        when(taskApi.getAll(id)).thenAnswer(invocation -> {
            assertEquals("simulation-user", SecurityContextHolder.getContext().getAuthentication().getName());
            return List.of();
        });
        when(worklogApi.getAll(id)).thenAnswer(invocation -> {
            assertEquals("simulation-user", SecurityContextHolder.getContext().getAuthentication().getName());
            return List.of();
        });
        assertSame(sprint, loader.load(id, now));
        verify(sprintApi, times(2)).getById(id);
        verify(userApi).getAll(id);
        verify(taskApi).getAll(id);
        verify(worklogApi).getAll(id);
        InOrder order = inOrder(sprint);
        order.verify(sprint).initialize();
        order.verify(sprint).initUserMap(anyList());
        order.verify(sprint).initTaskMap(anyList(), anyList());
        order.verify(sprint).recalculate(now);
    }

    @Test
    void sprintToolReturnsSimulationEvidenceAndInterpretationGuidance() throws Exception {
        SprintDataLoader loader = mock(SprintDataLoader.class);
        SprintExplanationService service = mock(SprintExplanationService.class);
        FeatureApi featureApi = mock(FeatureApi.class);
        VersionApi versionApi = mock(VersionApi.class);
        SprintTools tools = new SprintTools();
        ReflectionTestUtils.setField(tools, "sprintDataLoader", loader);
        ReflectionTestUtils.setField(tools, "sprintExplanationService", service);
        ReflectionTestUtils.setField(tools, "featureApi", featureApi);
        ReflectionTestUtils.setField(tools, "versionApi", versionApi);
        UUID id = UUID.randomUUID();
        UUID featureId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        Sprint sprint = mock(Sprint.class);
        Feature feature = new Feature();
        feature.setVersionId(versionId);
        Version version = new Version();
        when(sprint.getFeatureId()).thenReturn(featureId);
        when(loader.load(eq(id), any(LocalDateTime.class))).thenReturn(sprint);
        when(featureApi.getById(featureId)).thenReturn(feature);
        when(versionApi.getById(versionId)).thenReturn(version);
        var brief = new SprintSimulationBrief(mock(SprintDetailsUtil.SprintDetails.class),
                new SickLeaveSummary(DAY, Duration.ZERO, DAY, DAY, Duration.ZERO, DAY),
                new OverrunSummary(null, null, null, null, null, null, null, "Missing maximum"), null);
        when(service.explainWithSimulation(eq(sprint), any(LocalDateTime.class))).thenReturn(brief);

        String evidence = tools.explainSprintSimulation(id);

        assertNotNull(SprintTools.class.getMethod("explainSprintSimulation", UUID.class).getAnnotation(Tool.class));
        assertTrue(aiAssistantService.getAvailableTools().contains("explainSprintSimulation"));
        assertTrue(evidence.contains("independent contributions can overlap"));
        assertTrue(evidence.contains("not proof of causation"));
        assertTrue(evidence.contains("Overrun simulation unavailable: Missing maximum"));
        assertSame(version, feature.getVersion());
        verify(sprint).setFeature(feature);
        ArgumentCaptor<LocalDateTime> loadedAt = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> simulatedAt = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(loader).load(eq(id), loadedAt.capture());
        verify(service).explainWithSimulation(eq(sprint), simulatedAt.capture());
        assertEquals(loadedAt.getValue(), simulatedAt.getValue());
    }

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
    void explanationKeepsAllSimulationSummariesAndHandlesMissingMaximum() {
        Sprint sprint = mock(Sprint.class);
        Task   task   = mock(Task.class);
        when(task.isTask()).thenReturn(true);
        when(task.isImpactOnCost()).thenReturn(true);
        when(task.getMaxEstimate()).thenReturn(DAY);
        when(sprint.getTasks()).thenReturn(List.of(task));

        var now        = MONDAY.plusDays(2).atStartOfDay();
        var sickLeave  = mock(SickLeaveImpactContributor.class);
        var overrun    = mock(OverrunImpactContributor.class);
        var cascadingDelay = mock(CascadingDelayImpactContributor.class);
        var service    = new SprintExplanationService();
        ReflectionTestUtils.setField(service, "sickLeaveImpactContributor", sickLeave);
        ReflectionTestUtils.setField(service, "overrunImpactContributor", overrun);
        ReflectionTestUtils.setField(service, "cascadingDelayImpactContributor", cascadingDelay);
        var sickImpact = new SickLeaveSimulationImpact(DAY, Duration.ZERO, DAY, DAY, Duration.ZERO, DAY, null);
        var overrunImpact = new OverrunSimulationImpact(DAY, Duration.ZERO, DAY, DAY, Duration.ZERO, DAY,
                Map.of(), 2, 1, 3, null);
        var cascadingDelayImpact = new CascadingDelaySimulationImpact(DAY, Duration.ZERO, DAY, DAY, Duration.ZERO, DAY,
                Map.of(), 4, 2, 5, null);
        when(sickLeave.evaluateWithSimulation(sprint, now)).thenReturn(sickImpact);
        when(overrun.evaluateWithSimulation(sprint, now)).thenReturn(overrunImpact);
        when(cascadingDelay.evaluateWithSimulation(sprint, now)).thenReturn(cascadingDelayImpact);
        var details = mock(SprintDetailsUtil.SprintDetails.class);

        try (MockedStatic<SprintDetailsUtil> detailsUtil = mockStatic(SprintDetailsUtil.class)) {
            detailsUtil.when(() -> SprintDetailsUtil.calculateSprintDetails(sprint, now)).thenReturn(details);
            var result = service.explainWithSimulation(sprint, now);
            assertSame(details, result.sprintDetails());
            assertEquals(DAY, result.sickLeaveImpact().sickLeaveEffortDelay());
            assertEquals(2, result.overrunImpact().taskEffortDelayDays());
            assertEquals(4, result.cascadingDelayImpact().taskEffortDelayDays());
            verify(overrun).evaluateWithSimulation(sprint, now);

            when(task.getMaxEstimate()).thenReturn(Duration.ZERO);
            var missingMaximum = service.explainWithSimulation(sprint, now);
            assertNotNull(missingMaximum.overrunImpact().unavailableReason());
            assertEquals(DAY, missingMaximum.sickLeaveImpact().sickLeaveEffortDelay());
            assertEquals(4, missingMaximum.cascadingDelayImpact().taskEffortDelayDays());
            verify(overrun).evaluateWithSimulation(sprint, now);
        }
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
