/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.ai;

import de.bushnaq.abdalla.kassandra.ai.claudecode.ClaudeCodeChatModel;
import de.bushnaq.abdalla.kassandra.ai.claudecode.ClaudeCodeToolRuns;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsService;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue.Keys;
import io.micrometer.observation.ObservationRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.observation.ChatModelObservationConvention;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.List;
import java.util.Locale;

/**
 * Creates the selected chat client from persisted administrator settings.
 */
@Configuration
@Slf4j
public class OpenAiConfiguration {

    /**
     * Chat provider selected at application startup.
     */
    public enum AiProvider {
        LM_STUDIO, UNSLOTH, CLAUDE_CODE;

        /**
         * Gets the prompt line asking local models to show their reasoning. Claude reasons on its own, and its
         * safeguards refuse requests to write that reasoning out.
         *
         * @return complete prompt line, or an empty string for Claude Code
         */
        public String thinkTagInstruction() {
            return this == CLAUDE_CODE ? ""
                    : "- Explain your thought process within <think></think> tags to indicate your thinking process.\n";
        }
    }

    @Autowired
    private ServerSettingsService serverSettingsService;

    /**
     * Captures the provider selection for the lifetime of the chat client.
     *
     * @return configured provider
     */
    @Bean
    public AiProvider aiProvider() {
        String provider = value(Keys.AI_PROVIDER).trim().toLowerCase(Locale.ROOT);
        return switch (provider) {
            case "lm-studio", "lmstudio" -> AiProvider.LM_STUDIO;
            case "unsloth" -> AiProvider.UNSLOTH;
            case "claude-code" -> AiProvider.CLAUDE_CODE;
            case "openai" -> {
                log.warn("Migrating legacy AI provider 'openai' to LM Studio model management");
                yield AiProvider.LM_STUDIO;
            }
            default -> throw new IllegalStateException("Unsupported AI provider '" + provider
                    + "'. Choose LM Studio, Unsloth or Claude Code.");
        };
    }

    /**
     * Creates the chat model used by Kassandra's AI features.
     *
     * @param observationRegistry               observation registry provider
     * @param observationConvention             observation convention provider
     * @param provider                          provider selected at startup
     * @return configured OpenAI chat model
     */
    @Bean
    public OpenAiChatModel openAiChatModel(ObjectProvider<ObservationRegistry> observationRegistry,
                                           ObjectProvider<ChatModelObservationConvention> observationConvention,
                                           AiProvider provider) {
        OpenAiChatModel chatModel = OpenAiChatModel.builder()
                .options(defaultChatOptions(provider))
                .observationRegistry(observationRegistry.getIfUnique(() -> ObservationRegistry.NOOP))
                .build();
        observationConvention.ifAvailable(chatModel::setObservationConvention);
        return chatModel;
    }

    /**
     * Selects the chat model used by all AI features. Local providers get model management around every request;
     * Claude Code has no local model to manage.
     *
     * @param delegate configured OpenAI-compatible inference client
     * @param lifecycleService serializes and manages provider model requests
     * @param provider provider selected at startup
     * @param toolRuns registry of tools available to active Claude Code runs
     * @param environment application environment, supplying the Claude Code executable and the local HTTP port
     * @return the model exposed to all AI features
     */
    @Bean
    @Primary
    public ChatModel lifecycleManagedChatModel(OpenAiChatModel delegate, AiModelLifecycleService lifecycleService,
                                               AiProvider provider, ClaudeCodeToolRuns toolRuns, Environment environment) {
        if (provider == AiProvider.CLAUDE_CODE) {
            // Deliberately not an administrator setting: it names a program that this server starts.
            String executable = environment.getProperty("kassandra.claude-code.path", "claude");
            return new ClaudeCodeChatModel(List.of(executable), serverSettingsService, toolRuns,
                    () -> environment.getProperty("local.server.port", Integer.class,
                            environment.getProperty("server.port", Integer.class, 8080)));
        }
        return new LifecycleManagedChatModel(delegate, lifecycleService);
    }

    private OpenAiChatOptions defaultChatOptions(AiProvider provider) {
        String baseUrlKey = provider == AiProvider.UNSLOTH ? Keys.UNSLOTH_BASE_URL : Keys.LM_STUDIO_API_URL;
        String apiKeyKey = provider == AiProvider.UNSLOTH ? Keys.UNSLOTH_API_KEY : Keys.LM_STUDIO_API_KEY;
        return OpenAiChatOptions.builder()
                .baseUrl(value(baseUrlKey).replaceAll("/+$", "") + "/v1")
                .apiKey(serverSettingsService.secretValue(apiKeyKey))
                .timeout(Duration.ofMinutes(10))
                .model(value(Keys.AI_MCP_MODEL))
                .temperature(Double.parseDouble(value(Keys.AI_TEMPERATURE)))
                .maxTokens(integer(Keys.AI_MAX_TOKENS))
                .seed(integer(Keys.AI_SEED))
                .build();
    }

    private int integer(String key) {
        return Integer.parseInt(value(key));
    }

    private String value(String key) {
        return serverSettingsService.value(key);
    }

    private static final class LifecycleManagedChatModel implements ChatModel {
        private final OpenAiChatModel delegate;
        private final AiModelLifecycleService lifecycleService;

        private LifecycleManagedChatModel(OpenAiChatModel delegate, AiModelLifecycleService lifecycleService) {
            this.delegate = delegate;
            this.lifecycleService = lifecycleService;
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            return lifecycleService.withModel(modelFor(prompt), () -> delegate.call(prompt));
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            String model = modelFor(prompt);
            return lifecycleService.withModelStream(model, () -> delegate.stream(prompt));
        }

        @Override
        public ChatOptions getOptions() {
            return delegate.getOptions();
        }

        private String modelFor(Prompt prompt) {
            ChatOptions promptOptions = prompt.getOptions();
            String model = promptOptions == null ? null : promptOptions.getModel();
            return model == null || model.isBlank() ? delegate.getOptions().getModel() : model;
        }
    }
}
