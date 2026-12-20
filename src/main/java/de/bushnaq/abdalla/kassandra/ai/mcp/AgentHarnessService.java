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
 *   distributed under the License is distributed on an "AS IS" BASIS,
 *   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *   See the License for the specific language governing permissions and
 *   limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.ai.mcp;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.core.Ordered;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Retries explicit claims of completed actions when no tool was called.
 */
@Slf4j
class AgentHarnessService implements StreamAdvisor {
    private static final int     MAX_RETRIES         = 2;
    private static final String  ACTIONS             = "created|added|updated|renamed|deleted|removed|granted|assigned|changed";
    private static final Pattern FIRST_PERSON_ACTION = Pattern.compile(
            "\\b(?:i|we)(?:['’]ve| have)?\\s+(?:(?:just|successfully)\\s+)*(?:" + ACTIONS + ")\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PASSIVE_ACTION      = Pattern.compile(
            "\\b(?:products?|versions?|features?|sprints?|users?|groups?|access|permissions?)\\b"
                    + "(?:(?!\\b(?:can|could|will|would|should|may|might|not|be)\\b)[^\\n!?]){0,120}"
                    + "\\b(?:" + ACTIONS + ")\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern COMPLETED_ACTION    = Pattern.compile(
            "\\b(?:has|have|was|were)\\s+been\\s+(?:successfully\\s+)?(?:" + ACTIONS + ")\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern ACTION_REQUEST      = Pattern.compile(
            "\\b(?:create|add|update|rename|delete|remove|grant|assign|change)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern COMPLETION_STATUS   = Pattern.compile(
            "^\\s*(?:\\*{1,2})?(?:all\\s+)?(?:done|completed|successful|successfully|" + ACTIONS + ")\\b",
            Pattern.CASE_INSENSITIVE);
    private static final String  RETRY_MESSAGE       = "Your previous answer claimed an action was completed, "
            + "but you did not call a tool. Call the appropriate tool before claiming success, "
            + "or ask the user for any information you need.";

    private final AtomicBoolean            toolCalled;
    private final Function<String, String> answerExtractor;

    AgentHarnessService(AtomicBoolean toolCalled, Function<String, String> answerExtractor) {
        this.toolCalled      = toolCalled;
        this.answerExtractor = answerExtractor;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        boolean actionRequested = request.prompt().getInstructions().stream()
                .filter(UserMessage.class::isInstance)
                .reduce((first, second) -> second)
                .map(message -> ACTION_REQUEST.matcher(message.getText()).find())
                .orElse(false);
        return Flux.defer(() -> attempt(request, chain, 0, actionRequested));
    }

    private Flux<ChatClientResponse> attempt(ChatClientRequest request, StreamAdvisorChain chain, int retries,
                                             boolean actionRequested) {
        return chain.copy(this).nextStream(request).collectList().flatMapMany(responses -> {
            StringBuilder text = new StringBuilder();
            for (ChatClientResponse response : responses) {
                if (response.chatResponse() != null && response.chatResponse().getResult() != null
                        && response.chatResponse().getResult().getOutput() != null
                        && response.chatResponse().getResult().getOutput().getText() != null) {
                    text.append(response.chatResponse().getResult().getOutput().getText());
                }
            }
            String answer = answerExtractor.apply(text.toString());
            if (toolCalled.get() || !claimsCompletedAction(answer, actionRequested)) {
                return Flux.fromIterable(responses);
            }
            if (retries >= MAX_RETRIES) {
                return Flux.error(new IllegalStateException(
                        "The assistant claimed an action without calling a tool and could not correct its response."));
            }
            log.warn("Assistant claimed an action without calling a tool; retrying ({}/{})", retries + 1, MAX_RETRIES);
            List<Message> messages = new ArrayList<>(request.prompt().getInstructions());
            messages.add(new AssistantMessage(text.toString()));
            messages.add(new UserMessage(RETRY_MESSAGE));
            ChatClientRequest retryRequest = request.mutate()
                    .prompt(request.prompt().mutate().messages(messages).build())
                    .build();
            return attempt(retryRequest, chain, retries + 1, actionRequested);
        });
    }

    static boolean claimsCompletedAction(String answer, boolean actionRequested) {
        if (answer == null || answer.isBlank()) {
            return false;
        }
        if (actionRequested && !answer.contains("?") && COMPLETION_STATUS.matcher(answer).find()) {
            return true;
        }
        for (String sentence : answer.split("(?<=[!?\\n])|(?<=\\.)(?=\\s|$)")) {
            if (!sentence.stripTrailing().endsWith("?")
                    && (FIRST_PERSON_ACTION.matcher(sentence).find() || PASSIVE_ACTION.matcher(sentence).find()
                    || COMPLETED_ACTION.matcher(sentence).find())) {
                return true;
            }
        }
        return false;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getName() {
        return "AgentHarnessService";
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 250;
    }
}
