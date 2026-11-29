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

import de.bushnaq.abdalla.kassandra.service.insights.QualityBoardUtil;
import de.bushnaq.abdalla.kassandra.service.insights.SprintSimulationBrief;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.test.util.ReflectionTestUtils;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
                "release", "80%", "90%", "NA", "2d", "status", "status", "status");
        SprintSimulationBrief brief = new SprintSimulationBrief(details, Duration.ofHours(23).plusMinutes(30),
                Duration.ofHours(7).plusMinutes(15), Duration.ofHours(-1).minusMinutes(30),
                Duration.ofHours(2).plusMinutes(45));

        generator.generateWithSimulation(brief);

        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(prompt.capture());
        String evidence = prompt.getValue().getUserMessages().getFirst().getText();
        assertNotNull(evidence);
        assertTrue(evidence.contains("Effort delay after sickness-free replay: 3d 1h"));
        assertTrue(evidence.contains("Schedule delay after sickness-free replay: 7h 15m"));
        assertTrue(evidence.contains("Signed sick-leave effort-delay contribution: -1h 30m"));
        assertTrue(evidence.contains("Signed sick-leave schedule-delay contribution: 2h 45m"));
    }
}
