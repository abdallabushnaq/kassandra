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

package de.bushnaq.abdalla.kassandra.ai.insights;

import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue.Keys;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Checks when the AI is asked and which of its answers are shown.
 */
@Tag("UnitTest")
class SentenceWriterTest {
    private static final String CALCULATED = "London is 26 days behind its plan.";

    private final ChatModel             chatModel = mock(ChatModel.class);
    private final ServerSettingsService settings  = mock(ServerSettingsService.class);
    private final List<Runnable>        waiting   = new ArrayList<>();
    private final SentenceWriter        writer    = new SentenceWriter(chatModel, settings, waiting::add);

    @BeforeEach
    void switchOn() {
        when(settings.value(Keys.AI_SENTENCE)).thenReturn("true");
    }

    private void answer(String text) {
        when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(text)))));
    }

    private Optional<String> find(String calculated) {
        return writer.find(calculated, "London", List.of("Christopher Paul"));
    }

    private void write() {
        waiting.forEach(Runnable::run);
        waiting.clear();
    }

    @Test
    void theAiIsAskedOncePerFact() {
        answer("<think>26 days</think>\nLondon is now 26 days behind its plan.");
        assertEquals(Optional.empty(), find(CALCULATED), "nobody waits for the AI");
        find(CALCULATED);
        write();
        assertEquals(Optional.of("London is now 26 days behind its plan."), find(CALCULATED));
        verify(chatModel, times(1)).call(any(Prompt.class));

        find("London is 27 days behind its plan.");
        assertEquals(1, waiting.size(), "other facts need another sentence");
    }

    @Test
    void aWrongSentenceIsNotShownAndNotAskedAgain() {
        answer("London is 25 days behind its plan.");
        find(CALCULATED);
        write();
        assertEquals(Optional.empty(), find(CALCULATED));
        assertEquals(0, waiting.size());
    }

    @Test
    void withoutAi() {
        when(chatModel.call(any(Prompt.class))).thenThrow(new IllegalStateException("no connection"));
        find(CALCULATED);
        write();
        assertEquals(Optional.empty(), find(CALCULATED));

        when(settings.value(Keys.AI_SENTENCE)).thenReturn("false");
        find("London is 27 days behind its plan.");
        assertEquals(0, waiting.size(), "the AI is switched off");
    }
}
