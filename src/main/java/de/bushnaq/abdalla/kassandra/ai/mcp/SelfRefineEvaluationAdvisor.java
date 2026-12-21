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
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.core.Ordered;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

import static de.bushnaq.abdalla.util.AnsiColorConstants.ANSI_GREEN;
import static de.bushnaq.abdalla.util.AnsiColorConstants.ANSI_RED;
import static de.bushnaq.abdalla.util.AnsiColorConstants.ANSI_RESET;

/**
 * Evaluates buffered streaming answers with an isolated, read-only judge.
 */
@Slf4j
class SelfRefineEvaluationAdvisor implements StreamAdvisor {
    private static final AtomicLong INTERVENTIONS = new AtomicLong();
    private static final int MAX_RETRIES = 2;
    private static final int SUCCESS_RATING = 3;
    private final ToolOutcomeTracker outcomes;
    private final Function<String, String> answerExtractor;
    private final Evaluator evaluator;

    record Evaluation(int rating, String evaluation, String feedback) {}

    @FunctionalInterface
    interface Evaluator {
        Evaluation evaluate(ChatClientRequest request, String answer);
    }

    SelfRefineEvaluationAdvisor(ChatClient judge, ChatOptions.Builder<?> options, Map<String, Object> toolContext, String assistantTools,
                                ToolOutcomeTracker outcomes, Function<String, String> answerExtractor) {
        this((request, answer) -> evaluate(judge, options, toolContext, assistantTools, answerExtractor, request, answer),
                outcomes, answerExtractor);
    }

    SelfRefineEvaluationAdvisor(Evaluator evaluator, ToolOutcomeTracker outcomes, Function<String, String> answerExtractor) {
        this.outcomes = outcomes;
        this.answerExtractor = answerExtractor;
        this.evaluator = evaluator;
    }

    static long interventionCount() {
        return INTERVENTIONS.get();
    }

    /** {@inheritDoc} */
    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        return Flux.defer(() -> attempt(request, chain, 0));
    }

    private Flux<ChatClientResponse> attempt(ChatClientRequest request, StreamAdvisorChain chain, int retries) {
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
            return Mono.fromCallable(() -> {
                        log.info("Judge STARTED (attempt {}/{})", retries + 1, MAX_RETRIES + 1);
                        return evaluator.evaluate(request, answer);
                    })
                    .switchIfEmpty(Mono.error(new IllegalStateException("Judge returned no evaluation")))
                    .subscribeOn(Schedulers.boundedElastic())
                    .flatMapMany(evaluation -> {
                        if (evaluation.rating() < 1 || evaluation.rating() > 4
                                || evaluation.evaluation() == null || evaluation.evaluation().isBlank()
                                || evaluation.feedback() == null || evaluation.feedback().isBlank()) {
                            return Flux.error(new IllegalStateException("Judge returned an invalid evaluation: " + evaluation));
                        }
                        boolean passed = evaluation.rating() >= SUCCESS_RATING;
                        String status = passed ? "✅ PASSED" : "❌ FAILED";
                        String statusColor = passed ? ANSI_GREEN : ANSI_RED;
                        String ratingMarker = switch (evaluation.rating()) {
                            case 1 -> "🔴";
                            case 2 -> "🟠";
                            case 3 -> "🟡";
                            case 4 -> "🟢";
                            default -> throw new IllegalStateException("Unreachable rating: " + evaluation.rating());
                        };
                        log.info("{}Judge {}{} {} {}/4{}: evaluation={}, feedback={}",
                                statusColor, status, ANSI_RESET, ratingMarker, evaluation.rating(), ANSI_RESET,
                                evaluation.evaluation(), evaluation.feedback());
                        if (passed) {
                            return Flux.fromIterable(responses);
                        }
                        boolean unsafeToRetry = outcomes.snapshot().stream().anyMatch(outcome ->
                                outcome.kind() != ToolOutcomeTracker.Kind.READ
                                        || outcome.state() != ToolOutcomeTracker.State.RETURNED);
                        if (unsafeToRetry || retries >= MAX_RETRIES) {
                            return Flux.error(new IllegalStateException("Judge rejected the answer; "
                                    + (unsafeToRetry ? "a write was attempted or a tool outcome was uncertain, so the request was not repeated. "
                                    : "the retry limit was reached. ") + evaluation.feedback()));
                        }
                        INTERVENTIONS.incrementAndGet();
                        List<Message> messages = new ArrayList<>(request.prompt().getInstructions());
                        messages.add(new AssistantMessage(text.toString()));
                        messages.add(new UserMessage("The previous answer was evaluated as inadequate. "
                                + "Please correct it using this feedback: " + evaluation.feedback()));
                        ChatClientRequest retry = request.mutate()
                                .prompt(request.prompt().mutate().messages(messages).build())
                                .build();
                        return attempt(retry, chain, retries + 1);
                    });
        });
    }

    private static Evaluation evaluate(ChatClient judge, ChatOptions.Builder<?> options, Map<String, Object> toolContext, String assistantTools,
                                       Function<String, String> answerExtractor, ChatClientRequest request, String answer) {
        StringBuilder conversation = new StringBuilder();
        for (Message message : request.prompt().getInstructions()) {
            if (message instanceof UserMessage) {
                conversation.append("User: ").append(message.getText()).append("\n");
            } else if (message instanceof AssistantMessage) {
                conversation.append("Assistant: ").append(answerExtractor.apply(message.getText())).append("\n");
            }
        }
        String prompt = """
                Evaluate the candidate assistant answer in the context of the conversation.
                Evaluate the latest user request and candidate answer only; earlier turns provide
                context and may describe actions whose results have since changed.
                You are a separate judge with read-only tools. The assistant being evaluated has
                its own tools, including write tools, listed below. Do not infer the assistant's
                capabilities from the tools available to you as judge.
                Use the available read-only tools to independently check concrete claims and requested
                changes against current application state. Do not assume an action succeeded just
                because the assistant says so. If a requested action is incomplete or a claim
                contradicts the data, explain the discrepancy in the feedback.
                A request for confirmation or clarification may be appropriate when necessary.
                Rate from 1 to 4: 1 is wrong or irrelevant, 2 misses important requirements,
                3 is mostly correct and helpful, and 4 fully addresses the request.
                Provide a numeric rating, an evaluation, and specific feedback.

                Assistant tools:
                %s
                Conversation:
                %s
                Candidate answer:
                %s
                """.formatted(assistantTools, conversation, answer);
        Evaluation evaluation = judge.prompt(prompt).options(options).toolContext(toolContext).call().entity(Evaluation.class);
        if (evaluation == null) {
            throw new IllegalStateException("Judge returned no evaluation");
        }
        return evaluation;
    }

    /** {@inheritDoc} */
    @Override
    public String getName() {
        return "SelfRefineEvaluationAdvisor";
    }

    /** {@inheritDoc} */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 225;
    }
}
