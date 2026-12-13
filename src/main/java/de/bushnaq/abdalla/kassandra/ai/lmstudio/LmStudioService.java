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

package de.bushnaq.abdalla.kassandra.ai.lmstudio;

import de.bushnaq.abdalla.kassandra.service.ServerSettingsService;
import de.bushnaq.abdalla.kassandra.ai.OpenAiConfiguration.AiProvider;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Service for managing LM Studio model lifecycle via the LM Studio native REST API
 * ({@code /api/v1/models}, {@code /api/v1/models/load}, {@code /api/v1/models/unload}).
 *
 * <p>The primary entry-point for tests is {@link #ensureModelLoaded(String)}, which:
 * <ol>
 *   <li>Lists all models known to LM Studio.</li>
 *   <li>Unloads every currently-loaded model that is <em>not</em> the required one
 *       (freeing GPU/VRAM before the target model is loaded).</li>
 *   <li>Loads the required model with the configured context length if necessary.</li>
 * </ol>
 *
 * <p>If LM Studio is not reachable the method logs a warning and returns {@code false}
 * so that callers can decide how to proceed (skip the test, throw, etc.).
 */
@Service
@Slf4j
public class LmStudioService {

    private static final String API_BASE = "/api/v1";
    private static final String LOAD     = API_BASE + "/models/load";
    private static final String MODELS   = API_BASE + "/models";
    private static final String UNLOAD   = API_BASE + "/models/unload";

    private final ServerSettingsService serverSettingsService;
    private final AiProvider aiProvider;

    /**
     * Creates the model manager for the active chat provider.
     *
     * @param serverSettingsService administrator-managed settings
     * @param aiProvider provider selected at startup
     */
    public LmStudioService(ServerSettingsService serverSettingsService, AiProvider aiProvider) {
        this.serverSettingsService = serverSettingsService;
        this.aiProvider = aiProvider;
    }

    /**
     * Indicates whether LM Studio model management applies to the active chat client.
     *
     * @return whether the existing provider and LM Studio integration are active
     */
    public boolean isEnabledForChat() {
        return aiProvider == AiProvider.LM_STUDIO && serverSettingsService.isCategoryEnabled(ServerSettingsCatalogue.LM_STUDIO.key());
    }

    private WebClient webClient() {
        WebClient.Builder builder = WebClient.builder()
                .baseUrl(value(Keys.LM_STUDIO_API_URL))
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);

        String apiKey = serverSettingsService.secretValue(Keys.LM_STUDIO_API_KEY);
        if (!apiKey.isBlank()) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey);
        }
        return builder.build();
    }

    // -----------------------------------------------------------------------
    // Public API
    // -----------------------------------------------------------------------

    /**
     * Ensures that {@code requiredModelId} is the <em>only</em> loaded LLM model in LM Studio.
     *
     * <ol>
     *   <li>Fetches the current model list from LM Studio.</li>
     *   <li>Unloads other LLM instances and target instances with a different context length.</li>
     *   <li>Loads {@code requiredModelId} with the configured context length if necessary.</li>
     * </ol>
     *
     * @param requiredModelId the model key exactly as it appears in LM Studio
     *                        (e.g. {@code "mistralai/ministral-3-3b"})
     * @return {@code true} if the model is loaded and ready, {@code false} if model
     * management fails
     */
    public boolean ensureModelLoaded(String requiredModelId) {
        log.info("Ensuring LM Studio has model '{}' loaded (and only that model)", requiredModelId);

        List<LmStudioModel> models = listModels();
        if (models == null) {
            log.warn("LM Studio is not reachable at {} – skipping model management",
                    value(Keys.LM_STUDIO_API_URL));
            return false;
        }

        // Verify the requested model exists in the catalogue
        Optional<LmStudioModel> target = models.stream()
                .filter(m -> requiredModelId.equals(m.key()))
                .findFirst();

        if (target.isEmpty()) {
            log.error("Model '{}' is not available in LM Studio (not downloaded). Available models: {}",
                    requiredModelId, models.stream().map(LmStudioModel::key).toList());
            return false;
        }

        int contextLength = integer(Keys.LM_STUDIO_CONTEXT_LENGTH);
        boolean targetReady = false;
        // Unload other models and target instances with an incompatible context length.
        for (LmStudioModel model : models) {
            if (!model.isLoaded()) {
                continue;
            }
            for (LmStudioLoadedInstance instance : model.loadedInstances()) {
                boolean matchingContext = contextLength <= 0 || (instance.config() != null
                        && instance.config().contextLength() != null
                        && instance.config().contextLength() == contextLength);
                if (requiredModelId.equals(model.key()) && matchingContext) {
                    targetReady = true;
                } else if (!unloadModel(instance.id())) {
                    return false;
                }
            }
        }

        if (!targetReady) {
            return loadModel(requiredModelId);
        }

        log.info("Model '{}' is ready", requiredModelId);
        return true;
    }

    /**
     * Unloads every loaded model instance known to LM Studio.
     *
     * @return whether all model instances were unloaded successfully
     */
    public boolean unloadAllModels() {
        List<LmStudioModel> models = listModels();
        if (models == null) {
            return false;
        }
        for (LmStudioModel model : models) {
            if (!model.isLoaded()) {
                continue;
            }
            for (LmStudioLoadedInstance instance : model.loadedInstances()) {
                if (!unloadModel(instance.id())) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Returns {@code true} if the given model is currently loaded in LM Studio.
     * Returns {@code false} if LM Studio is not reachable.
     *
     * @param modelId the model key to check
     */
    public boolean isModelLoaded(String modelId) {
        List<LmStudioModel> models = listModels();
        if (models == null) {
            return false;
        }
        return models.stream()
                .filter(m -> modelId.equals(m.key()))
                .anyMatch(LmStudioModel::isLoaded);
    }

    /**
     * Returns the list of all models known to LM Studio, or {@code null} if the
     * server is not reachable.
     */
    public List<LmStudioModel> listModels() {
        try {
            LmStudioModelsResponse response = webClient().get()
                    .uri(MODELS)
                    .retrieve()
                    .bodyToMono(LmStudioModelsResponse.class)
                    .block(Duration.ofSeconds(integer(Keys.LM_STUDIO_TIMEOUT_SECONDS)));

            if (response == null || response.models() == null) {
                log.warn("LM Studio returned an empty model list");
                return List.of();
            }

            log.debug("LM Studio model catalogue ({} model(s)):", response.models().size());
            for (LmStudioModel m : response.models()) {
                log.debug("  {} [{}] loaded={}", m.key(), m.type(), m.isLoaded());
            }
            return response.models();

        } catch (WebClientResponseException e) {
            log.error("LM Studio returned HTTP {} when listing models: {}", e.getStatusCode(), e.getMessage());
            return null;
        } catch (Exception e) {
            log.warn("Could not reach LM Studio at {}: {}",
                    value(Keys.LM_STUDIO_API_URL), e.getMessage());
            return null;
        }
    }

    /**
     * Loads a model by its key. Returns {@code true} on success.
     *
     * @param modelId the model key (e.g. {@code "mistralai/ministral-3-3b"})
     */
    public boolean loadModel(String modelId) {
        log.info("Loading model '{}' in LM Studio…", modelId);

        Map<String, Object> body = new HashMap<>();
        body.put("model", modelId);
        int contextLength = integer(Keys.LM_STUDIO_CONTEXT_LENGTH);
        if (contextLength > 0) {
            body.put("context_length", contextLength);
        }
        body.put("echo_load_config", true);
        body.put("flash_attention", bool(Keys.LM_STUDIO_FLASH_ATTENTION));
        body.put("offload_kv_cache_to_gpu", bool(Keys.LM_STUDIO_OFFLOAD_KV_CACHE_TO_GPU));

        try {
            LmStudioLoadResponse response = webClient().post()
                    .uri(LOAD)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(LmStudioLoadResponse.class)
                    .block(Duration.ofSeconds(integer(Keys.LM_STUDIO_TIMEOUT_SECONDS)));

            if (response != null && "loaded".equals(response.status())) {
                log.info("Model '{}' loaded successfully in {}s {}", modelId, response.loadTimeSeconds(), response);
                return true;
            }

            log.error("Unexpected load response for '{}': {}", modelId, response);
            return false;

        } catch (WebClientResponseException e) {
            log.error("LM Studio returned HTTP {} when loading '{}': {}", e.getStatusCode(), modelId, e.getResponseBodyAsString());
            return false;
        } catch (Exception e) {
            log.error("Failed to load model '{}': {}", modelId, e.getMessage(), e);
            return false;
        }
    }

    /**
     * Unloads a model instance by its instance ID. Returns {@code true} on success.
     *
     * @param instanceId the instance ID returned by LM Studio (usually equal to the model key)
     */
    public boolean unloadModel(String instanceId) {
        log.info("Unloading model instance '{}' from LM Studio…", instanceId);

        Map<String, Object> body = new HashMap<>();
        body.put("instance_id", instanceId);

        try {
            LmStudioUnloadResponse response = webClient().post()
                    .uri(UNLOAD)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(LmStudioUnloadResponse.class)
                    .block(Duration.ofSeconds(integer(Keys.LM_STUDIO_TIMEOUT_SECONDS)));

            if (response != null && response.instanceId() != null) {
                log.info("Model instance '{}' unloaded successfully: {}", instanceId, response);
                return true;
            }

            log.error("Unexpected unload response for instance '{}': {}", instanceId, response);
            return false;

        } catch (WebClientResponseException e) {
            log.error("LM Studio returned HTTP {} when unloading '{}': {}", e.getStatusCode(), instanceId, e.getResponseBodyAsString());
            return false;
        } catch (Exception e) {
            log.error("Failed to unload model instance '{}': {}", instanceId, e.getMessage(), e);
            return false;
        }
    }

    private boolean bool(String key) {
        return Boolean.parseBoolean(value(key));
    }

    private int integer(String key) {
        return Integer.parseInt(value(key));
    }

    private String value(String key) {
        return serverSettingsService.value(key);
    }
}
