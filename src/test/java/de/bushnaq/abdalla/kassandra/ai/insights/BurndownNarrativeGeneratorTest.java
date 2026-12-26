/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.ai.insights;

import de.bushnaq.abdalla.kassandra.ai.lmstudio.LmStudioService;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue.Keys;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsService;
import de.bushnaq.abdalla.kassandra.service.insights.QualityBoardUtil;
import de.bushnaq.abdalla.kassandra.service.insights.SprintSimulationBrief;
import de.bushnaq.abdalla.kassandra.service.insights.cascadingdelay.CascadingDelaySummary;
import de.bushnaq.abdalla.kassandra.service.insights.overrun.OverrunSummary;
import de.bushnaq.abdalla.kassandra.service.insights.sickleave.SickLeaveSummary;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Flux;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@Tag("UnitTest")
class BurndownNarrativeGeneratorTest {
    @Test
    void simulationDurationsUseWorkDayUnits() {
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(new AssistantMessage("Sprint explanation")))));
        BurndownNarrativeGenerator generator = new BurndownNarrativeGenerator();
        ReflectionTestUtils.setField(generator, "chatModel", chatModel);
        QualityBoardUtil.SprintDetails details = new QualityBoardUtil.SprintDetails("Sprint", "start", "5", "2",
                "1d", "2d", "Feature", "end", "80%", "50%", "0d", "5d", "Version", "Actual release date",
                "release", "80%", "90%", "NA", "2d", "status", "status", "status", "status", "60%", "GOOD");
        SprintSimulationBrief brief = new SprintSimulationBrief(details,
                new SickLeaveSummary(Duration.ofHours(25), Duration.ofHours(23).plusMinutes(30),
                        Duration.ofHours(-1).minusMinutes(30), Duration.ofHours(10),
                        Duration.ofHours(7).plusMinutes(15), Duration.ofHours(2).plusMinutes(45)),
                new OverrunSummary(
                        Duration.ofHours(15), Duration.ofHours(7).plusMinutes(30), Duration.ofHours(3),
                        Duration.ofHours(1), 5, 2, 1, null),
                new CascadingDelaySummary(Duration.ofHours(15), Duration.ofHours(3), Duration.ofHours(4),
                        Duration.ofHours(1), 6, 3, 2));

        generator.generateWithSimulation(brief);

        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(prompt.capture());
        String evidence = prompt.getValue().getUserMessages().getFirst().getText();
        assertNotNull(evidence);
        assertTrue(evidence.contains("Effort delay after sickness-free replay: 3d 1h"));
        assertTrue(evidence.contains("Schedule delay after sickness-free replay: 7h 15m"));
        assertTrue(evidence.contains("Signed sick-leave effort-delay contribution: -1h 30m"));
        assertTrue(evidence.contains("Signed sick-leave schedule-delay contribution: 2h 45m"));
        assertTrue(evidence.contains("Effort delay after maximum-capped replay: 2d"));
        assertTrue(evidence.contains("Comparable critical-task finish shifts: 2 task-days"));
        assertTrue(evidence.contains("Tasks without comparable completion dates: 1"));
        assertTrue(evidence.contains("Cascading Delays: isolated-sprint simulation (not proof of external contention)"));
        assertTrue(evidence.contains("Comparable critical-task finish shifts: 3 task-days"));
        assertTrue(evidence.contains("Tasks without comparable completion dates: 2"));
    }

    @Test
    void sprintSummaryPromptMatchesSerializedCascadingDelayField() {
        ChatModel chatModel = mock(ChatModel.class);
        ServerSettingsService settings = mock(ServerSettingsService.class);
        when(settings.value(anyString(), anyString())).thenAnswer(invocation -> invocation.getArgument(1));
        when(settings.value(Keys.AI_INSIGHTS_MODEL, "")).thenReturn("test-model");
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.just(new ChatResponse(List.of(new Generation(new AssistantMessage("Summary"))))));
        SprintInsightsGenerator generator = new SprintInsightsGenerator(chatModel, settings);
        SprintSimulationBrief brief = new SprintSimulationBrief(null, null, null,
                new CascadingDelaySummary(null, null, null, null, 0, 0, 0));
        String json = new JsonMapper().writeValueAsString(Map.of("simulation", brief));

        assertTrue(json.contains("\"cascadingDelayImpact\""));
        generator.streamSprintSummary(json).blockLast();

        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(prompt.capture());
        String text = prompt.getValue().getUserMessages().getFirst().getText();
        assertTrue(text.contains("simulation.cascadingDelayImpact"));
        assertTrue(text.contains("It does not prove that another sprint caused a delay"));
    }
}
