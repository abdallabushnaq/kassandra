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

package de.bushnaq.abdalla.kassandra.ai;

import de.bushnaq.abdalla.kassandra.ai.OpenAiConfiguration.AiProvider;
import de.bushnaq.abdalla.kassandra.ai.lmstudio.LmStudioService;
import de.bushnaq.abdalla.kassandra.ai.unsloth.UnslothModelService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

/**
 * Loads the selected AI model and keeps it resident for the full request.
 */
@Service
@Slf4j
public class AiModelLifecycleService {
    private final Semaphore              requestLock = new Semaphore(1, true);
    private final AiProvider              aiProvider;
    private final LmStudioService        lmStudioService;
    private final UnslothModelService    unslothModelService;

    /**
     * Creates the provider-neutral AI model manager.
     *
     * @param aiProvider selected provider
     * @param lmStudioService LM Studio native model manager
     * @param unslothModelService Unsloth native model manager
     */
    public AiModelLifecycleService(AiProvider aiProvider, LmStudioService lmStudioService,
                                   UnslothModelService unslothModelService) {
        this.aiProvider = aiProvider;
        this.lmStudioService = lmStudioService;
        this.unslothModelService = unslothModelService;
    }

    /**
     * Runs a synchronous AI request after ensuring its model is loaded.
     *
     * @param modelId configured model identifier
     * @param request AI request
     * @param <T> request result type
     * @return request result
     */
    public <T> T withModel(String modelId, Supplier<T> request) {
        acquireRequestLock();
        try {
            ensureModelLoadedWhileLocked(modelId);
            return request.get();
        } finally {
            requestLock.release();
        }
    }

    /**
     * Runs a streaming AI request while retaining the model lock until completion, error, or cancellation.
     *
     * @param modelId configured model identifier
     * @param request lazy stream factory
     * @param <T> stream element type
     * @return the managed AI response stream
     */
    public <T> Flux<T> withModelStream(String modelId, Supplier<Flux<T>> request) {
        return Flux.using(
                        () -> {
                            acquireRequestLock();
                            try {
                                ensureModelLoadedWhileLocked(modelId);
                                return Boolean.TRUE;
                            } catch (RuntimeException e) {
                                requestLock.release();
                                throw e;
                            }
                        },
                        ignored -> Flux.defer(request),
                        ignored -> requestLock.release())
                .subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * Ensures that a model is loaded without making a generation request.
     *
     * @param modelId configured model identifier
     */
    public void ensureModelLoaded(String modelId) {
        acquireRequestLock();
        try {
            ensureModelLoadedWhileLocked(modelId);
        } finally {
            requestLock.release();
        }
    }

    /**
     * Unloads every model managed by the selected provider.
     */
    public void unloadAllModels() {
        acquireRequestLock();
        try {
            boolean unloaded = switch (aiProvider) {
                case LM_STUDIO -> lmStudioService.unloadAllModels();
                case UNSLOTH -> unslothModelService.unloadAllModels();
                case CLAUDE_CODE -> true; // Runs remotely; there is nothing to unload.
            };
            if (!unloaded) {
                throw new IllegalStateException("Failed to unload all models from " + aiProvider);
            }
        } finally {
            requestLock.release();
        }
    }

    private void ensureModelLoadedWhileLocked(String modelId) {
        if (modelId == null || modelId.isBlank()) {
            throw new IllegalArgumentException("AI model identifier must not be blank");
        }
        boolean loaded = switch (aiProvider) {
            case LM_STUDIO -> lmStudioService.ensureModelLoaded(modelId);
            case UNSLOTH -> unslothModelService.ensureModelLoaded(modelId);
            case CLAUDE_CODE -> true; // Runs remotely; there is nothing to load.
        };
        if (!loaded) {
            throw new IllegalStateException("Failed to load AI model '" + modelId + "' from " + aiProvider);
        }
    }

    private void acquireRequestLock() {
        try {
            requestLock.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for the active AI model request", e);
        }
    }
}
