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
import de.bushnaq.abdalla.kassandra.service.insights.SentenceCheck;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Lets the AI write a calculated sentence in its own words.
 *
 * <p>Nobody waits for it: the calculated sentence is shown until the other one is ready. A sentence is written once and
 * only again when its facts change, which is at most once a day or after a change of the sprint. Only the calculated
 * sentence is sent, so the AI gets no names and no other data.
 */
@Component
@Slf4j
public class SentenceWriter {
    private static final String INSTRUCTIONS = """
            Rewrite the sentence about a sprint in simple, friendly and clear English.
            Keep the name of the sprint, every number and every date exactly as they are, written with digits.
            Add no facts, no reasons, no advice and no other numbers. Do not blame anybody.
            Answer with the rewritten sentence only.
            """;
    private static final int    MAX_ENTRIES  = 500;

    private final ChatModel             chatModel;
    private final Executor              executor;
    private final ServerSettingsService settings;
    /** The calculated sentences with the ones of the AI. An empty value is not ready, or was not correct. */
    private final Map<String, String>   written = Collections.synchronizedMap(new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > MAX_ENTRIES;
        }
    });

    @Autowired
    public SentenceWriter(ChatModel chatModel, ServerSettingsService settings) {
        this(chatModel, settings, Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("sentence-writer").factory()));
    }

    SentenceWriter(ChatModel chatModel, ServerSettingsService settings, Executor executor) {
        this.chatModel = chatModel;
        this.settings  = settings;
        this.executor  = executor;
    }

    /**
     * Returns the sentence of the AI and starts to write it if there is none yet.
     *
     * @param calculated the calculated sentence
     * @param sprintName name of the sprint in it
     * @param people     names that the sentence must not contain
     * @return the sentence, or empty if the AI is switched off, not ready or was not correct
     */
    public Optional<String> find(String calculated, String sprintName, Collection<String> people) {
        if (!Boolean.parseBoolean(settings.value(Keys.AI_SENTENCE))) {
            return Optional.empty();
        }
        String known = written.putIfAbsent(calculated, "");
        if (known == null) {
            List<String> names = List.copyOf(people);
            executor.execute(() -> write(calculated, sprintName, names));
            known = written.getOrDefault(calculated, "");
        }
        return known.isEmpty() ? Optional.empty() : Optional.of(known);
    }

    private void write(String calculated, String sprintName, List<String> people) {
        try {
            var    response = chatModel.call(new Prompt(List.of(new SystemMessage(INSTRUCTIONS), new UserMessage(calculated))));
            String text     = response == null || response.getResult() == null ? null : response.getResult().getOutput().getText();
            // Local models can show their thoughts first
            String sentence = text == null ? "" : text.replaceAll("(?s)<think>.*?</think>", "").strip();
            if (SentenceCheck.isCorrect(sentence, calculated, sprintName, people)) {
                written.put(calculated, sentence);
            } else {
                log.info("The sentence of the AI does not fit the facts. The calculated one is shown: {}", calculated);
            }
        } catch (Exception e) {
            log.warn("The AI could not write a sentence. The calculated one is shown. {}", e.getMessage());
        }
    }
}
