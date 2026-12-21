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

package de.bushnaq.abdalla.kassandra.ai.unsloth;

import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue.Keys;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages chat-model residency through Unsloth Desktop's native inference API.
 */
@Service
@Slf4j
public class UnslothModelService {
    private static final Duration              LOAD_TIMEOUT    = Duration.ofMinutes(10);
    private static final long                  POLL_INTERVAL   = 1000;
    private static final Duration              REQUEST_TIMEOUT = Duration.ofMinutes(10);
    private final        ServerSettingsService serverSettingsService;

    /**
     * Creates the Unsloth model manager.
     *
     * @param serverSettingsService administrator-managed connection settings
     */
    public UnslothModelService(ServerSettingsService serverSettingsService) {
        this.serverSettingsService = serverSettingsService;
    }

    /**
     * Ensures the requested model is the only loaded Unsloth chat model.
     *
     * @param modelReference model path, optionally followed by a GGUF variant after a colon
     * @return whether the requested model is ready
     */
    public boolean ensureModelLoaded(String modelReference) {
        ModelReference required = ModelReference.parse(modelReference);
        log.info("Ensuring Unsloth has model '{}' loaded", modelReference);

        List<JsonNode> loadedModels = listLoadedModels();
        boolean        targetLoaded = false;
        for (JsonNode model : loadedModels) {
            String modelId = model.path("id").asText("");
            if (modelId.isBlank()) {
                throw new IllegalStateException("Unsloth returned a loaded model without an id");
            }
            if (required.matches(model)) {
                targetLoaded = true;
            } else if (!unloadModel(modelId)) {
                return false;
            }
        }

        if (targetLoaded) {
            return true;
        }

        loadModel(required);
        long deadline = System.nanoTime() + LOAD_TIMEOUT.toNanos();
        do {
            if (listLoadedModels().stream().anyMatch(required::matches)) {
                log.info("Unsloth model '{}' is ready", modelReference);
                return true;
            }
            sleepBeforePoll();
        } while (System.nanoTime() < deadline);

        log.error("Unsloth did not report model '{}' as loaded within {}", modelReference, LOAD_TIMEOUT);
        return false;
    }

    private List<JsonNode> listLoadedModels() {
        JsonNode response = webClient().get()
                .uri("/api/inference/loaded-models")
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block(REQUEST_TIMEOUT);
        JsonNode data = response == null ? null : response.get("data");
        if (data == null || !data.isArray()) {
            throw new IllegalStateException("Unsloth returned an invalid loaded-models response");
        }
        List<JsonNode> models = new ArrayList<>();
        data.forEach(models::add);
        return models;
    }

    private void loadModel(ModelReference model) {
        Map<String, Object> request = new HashMap<>();
        request.put("model_path", model.path());
        if (!model.variant().isBlank()) {
            request.put("gguf_variant", model.variant());
        }
        webClient().post()
                .uri("/api/inference/load")
                .bodyValue(request)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block(REQUEST_TIMEOUT);
    }

    private void sleepBeforePoll() {
        try {
            Thread.sleep(POLL_INTERVAL);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for Unsloth to load a model", e);
        }
    }

    /**
     * Unloads every model reported by Unsloth's loaded-models endpoint.
     *
     * @return whether all loaded models were unloaded successfully
     */
    public boolean unloadAllModels() {
        boolean successful = true;
        for (JsonNode model : listLoadedModels()) {
            String modelId = model.path("id").asText("");
            if (modelId.isBlank()) {
                throw new IllegalStateException("Unsloth returned a loaded model without an id");
            }
            successful &= unloadModel(modelId);
        }
        return successful;
    }

    private boolean unloadModel(String modelId) {
        try {
            webClient().post()
                    .uri("/api/inference/unload")
                    .bodyValue(Map.of("model_path", modelId))
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block(REQUEST_TIMEOUT);
            return true;
        } catch (Exception e) {
            log.error("Failed to unload Unsloth model '{}': {}", modelId, e.getMessage(), e);
            return false;
        }
    }

    private WebClient webClient() {
        WebClient.Builder builder = WebClient.builder()
                .baseUrl(serverSettingsService.value(Keys.UNSLOTH_BASE_URL))
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
        String apiKey = serverSettingsService.secretValue(Keys.UNSLOTH_API_KEY);
        if (!apiKey.isBlank()) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey);
        }
        return builder.build();
    }

    private record ModelReference(String path, String variant) {
        private boolean matches(JsonNode model) {
            String modelId       = model.path("id").asText("");
            String modelPath     = model.path("model_path").asText(modelId);
            String loadedVariant = model.path("gguf_variant").asText("");
            if (loadedVariant.isBlank()) {
                loadedVariant = model.path("quant").stringValueOpt().orElse("");
            }
            int idVariantSeparator = modelId.lastIndexOf(':');
            if (idVariantSeparator >= 0) {
                loadedVariant = modelId.substring(idVariantSeparator + 1);
                modelPath     = modelId.substring(0, idVariantSeparator);
            }
            return path.equals(modelPath)
                    && (variant.isBlank() ? loadedVariant.isBlank() : variant.equals(loadedVariant));
        }

        private static ModelReference parse(String modelReference) {
            if (modelReference == null || modelReference.isBlank()) {
                throw new IllegalArgumentException("Unsloth model reference must not be blank");
            }
            int variantSeparator = modelReference.lastIndexOf(':');
            if (variantSeparator < 0) {
                return new ModelReference(modelReference, "");
            }
            return new ModelReference(modelReference.substring(0, variantSeparator),
                    modelReference.substring(variantSeparator + 1));
        }
    }
}
