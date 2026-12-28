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

package de.bushnaq.abdalla.kassandra.ai.stablediffusion;

import de.bushnaq.abdalla.kassandra.ai.stablediffusion.sdxl.prompt.CozyStylePrompt;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Persists successful avatar and header generations for reuse by tests.
 */
@Component
@Primary
@Slf4j
public class CacheAwareAvatarService extends AvatarService {
    private static final Object[]   LOCKS  = new Object[64];
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private final Path cacheDirectory;

    static {
        for (int i = 0; i < LOCKS.length; i++) {
            LOCKS[i] = new Object();
        }
    }

    /**
     * Creates a cache that persists across test runs.
     */
    public CacheAwareAvatarService() {
        this(Path.of("cache", "stable-diffusion"));
    }

    /**
     * Creates a cache using a specified directory.
     *
     * @param cacheDirectory directory for cached results
     */
    public CacheAwareAvatarService(Path cacheDirectory) {
        this.cacheDirectory = cacheDirectory;
    }

    private String avatarTheme(String prompt) {
        if (prompt.endsWith(LIGHT_PROMPT_SUFFIX)) {
            return "light";
        }
        if (prompt.endsWith(DARK_PROMPT_SUFFIX)) {
            return "dark";
        }
        throw new IllegalArgumentException("Avatar prompt is missing its light or dark theme suffix");
    }

    private String baseAvatarPrompt(String prompt) {
        if (prompt.endsWith(LIGHT_PROMPT_SUFFIX)) {
            return prompt.substring(0, prompt.length() - LIGHT_PROMPT_SUFFIX.length());
        }
        if (prompt.endsWith(DARK_PROMPT_SUFFIX)) {
            return prompt.substring(0, prompt.length() - DARK_PROMPT_SUFFIX.length());
        }
        throw new IllegalArgumentException("Avatar prompt is missing its light or dark theme suffix");
    }

    private String baseHeaderPrompt(String prompt, String theme) {
        String suffix      = "light".equals(theme) ? LIGHT_PROMPT_SUFFIX : DARK_PROMPT_SUFFIX;
        int    suffixStart = prompt.lastIndexOf(suffix);
        if (suffixStart < 0) {
            throw new IllegalArgumentException("Header prompt is missing its light or dark theme suffix");
        }
        return prompt.substring(0, suffixStart) + prompt.substring(suffixStart + suffix.length());
    }

    private String cacheFolderName(String avatarName) {
        if (avatarName == null || avatarName.isBlank()) {
            throw new IllegalArgumentException("Avatar name cannot be null or blank");
        }
        String safeName = avatarName.trim().replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]", "_").replaceAll("[ .]+$", "");
        if (safeName.isBlank() || safeName.equals(".") || safeName.equals("..")) {
            safeName = "unnamed";
        }
        if (safeName.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(?:\\..*)?")) {
            safeName = "_" + safeName;
        }
        if (safeName.length() > 80) {
            safeName = safeName.substring(0, 64) + "-" + HexFormat.of().formatHex(sha256(avatarName)).substring(0, 12);
        }
        return safeName;
    }

    private GeneratedImageResult cached(String avatarName, Map<String, Object> parameters, Generation generation)
            throws StableDiffusionException {
        // Extract the requested variant so pair-level identity can ignore theme and seed differences.
        String hash;
        String kind          = (String) parameters.get("imageType");
        String theme         = (String) parameters.get("theme");
        long   requestedSeed = (long) parameters.get("seed");

        // Normalize the prompt and remove theme/seed so light and dark variants share one pair hash.
        Map<String, Object> pairParameters = new LinkedHashMap<>(parameters);
        try {
            if ("avatar".equals(kind)) {
                pairParameters.put("prompt", baseAvatarPrompt((String) parameters.get("prompt")));
            } else {
                pairParameters.put("prompt", baseHeaderPrompt((String) parameters.get("prompt"), theme));
            }
            pairParameters.remove("theme");
            pairParameters.remove("seed");
            hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(MAPPER.writeValueAsBytes(new ArrayList<>(pairParameters.values()))));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }

        // Build entity-scoped paths; avatars have two sizes, while headers use one image per theme.
        Path    entryDirectory   = cacheDirectory.resolve(cacheFolderName(avatarName));
        String  filePrefix       = kind + "-" + hash + "-" + theme;
        Path    manifest         = entryDirectory.resolve(kind + "-manifest.json");
        Path    entry            = entryDirectory.resolve(filePrefix + ".json");
        boolean hasSeparateSizes = "avatar".equals(kind);
        Path    originalImage    = entryDirectory.resolve(filePrefix + (hasSeparateSizes ? "-full.png" : "-image.png"));
        Path    resizedImage     = hasSeparateSizes ? entryDirectory.resolve(filePrefix + "-small.png") : originalImage;
        String  lockKey          = entryDirectory + "-" + kind;

        // Keep updates for this entity/type atomic with respect to other threads using this service.
        synchronized (LOCKS[(lockKey.hashCode() & Integer.MAX_VALUE) % LOCKS.length]) {
            try {
                Files.createDirectories(cacheDirectory);
                JsonNode manifestNode = null;
                boolean  matchingPair = false;

                // Validate the pair manifest and ignore the cached images if shared parameters or seed no longer match.
                if (Files.exists(manifest)) {
                    manifestNode = MAPPER.readTree(Files.readAllBytes(manifest));
                    if (manifestNode == null || !manifestNode.path("generationParameters").isObject()
                            || !manifestNode.path("seed").isNumber() || !manifestNode.path("requestedSeed").isNumber()) {
                        throw new IllegalStateException("Invalid Stable Diffusion cache manifest: " + manifest);
                    }
                    JsonNode requestedPairParameters = MAPPER.readTree(MAPPER.writeValueAsBytes(pairParameters));
                    long     cachedSeed              = manifestNode.path("seed").asLong();
                    long     cachedRequestedSeed     = manifestNode.path("requestedSeed").asLong();
                    boolean seedMatches = "dark".equals(theme)
                            ? requestedSeed == cachedSeed
                            : requestedSeed == cachedRequestedSeed && (requestedSeed < 0 || requestedSeed == cachedSeed);
                    matchingPair = manifestNode.path("generationParameters").equals(requestedPairParameters) && seedMatches;
                    if (!matchingPair) {
                        manifestNode = null;
                    }
                }

                // Reuse a variant only when both the pair manifest and its complete per-theme metadata match.
                if (Files.exists(entry)) {
                    JsonNode cached = MAPPER.readTree(Files.readAllBytes(entry));
                    if (cached == null) {
                        throw new IllegalStateException("Invalid Stable Diffusion cache entry: " + entry);
                    }
                    JsonNode generationParameters = cached.path("generationParameters");
                    JsonNode resultMetadata       = cached.path("result");
                    if (!generationParameters.isObject() || !resultMetadata.isObject()) {
                        throw new IllegalStateException("Invalid Stable Diffusion cache entry: " + entry);
                    }
                    JsonNode requestedParameters = MAPPER.readTree(MAPPER.writeValueAsBytes(parameters));
                    if (matchingPair && generationParameters.equals(requestedParameters)) {
                        if (!Files.isRegularFile(originalImage) || !Files.isRegularFile(resizedImage)) {
                            throw new IllegalStateException("Invalid Stable Diffusion cache entry: " + entry);
                        }
                        byte[] originalBytes = Files.readAllBytes(originalImage);
                        byte[] resizedBytes  = hasSeparateSizes ? Files.readAllBytes(resizedImage) : originalBytes;
                        if (originalBytes.length == 0 || resizedBytes.length == 0) {
                            throw new IllegalStateException("Invalid Stable Diffusion cache entry: " + entry);
                        }
                        GeneratedImageResult result = new GeneratedImageResult(originalBytes,
                                resultMetadata.path("prompt").asString(), resizedBytes,
                                resultMetadata.path("seed").asLong(-1L));
                        result.setNegativePrompt(resultMetadata.path("negativePrompt").asString());
                        JsonNode style = resultMetadata.get("style");
                        if (style != null && style.isString()) {
                            result.setStyle(MAPPER.treeToValue(style, CozyStylePrompt.class));
                        }
                        log.debug("Using Stable Diffusion test cache entry {}", entry);
                        return result;
                    }
                }

                // Generate on a cache miss, and reject incomplete results before writing anything to disk.
                GeneratedImageResult result = generation.generate();
                if (result == null || result.getOriginalImage() == null || result.getOriginalImage().length == 0
                        || result.getResizedImage() == null || result.getResizedImage().length == 0) {
                    throw new IllegalStateException("Stable Diffusion returned an incomplete result for cache entry: " + entry);
                }

                // The old images stay until there is a new one, for example while Stable Diffusion is not running.
                Files.createDirectories(entryDirectory);
                if (!matchingPair) {
                    deleteCachedType(entryDirectory, kind);
                }

                // Record the generation inputs and result metadata alongside the cached image file names.
                ObjectNode metadata = MAPPER.createObjectNode();
                metadata.set("generationParameters", MAPPER.valueToTree(parameters));
                if (hasSeparateSizes) {
                    metadata.put("originalImageFile", originalImage.getFileName().toString());
                    metadata.put("resizedImageFile", resizedImage.getFileName().toString());
                } else {
                    metadata.put("imageFile", originalImage.getFileName().toString());
                }
                ObjectNode resultMetadata = metadata.putObject("result");
                resultMetadata.put("prompt", result.getPrompt());
                resultMetadata.put("negativePrompt", result.getNegativePrompt());
                resultMetadata.put("seed", result.getSeed());
                if (result.getStyle() != null) {
                    resultMetadata.put("style", result.getStyle().name());
                }

                // Write image and variant metadata first; publish the pair manifest last to mark the cache as complete.
                if (hasSeparateSizes) {
                    writeAtomically(originalImage, result.getOriginalImage());
                    writeAtomically(resizedImage, result.getResizedImage());
                } else {
                    writeAtomically(originalImage, result.getResizedImage());
                }
                writeAtomically(entry, MAPPER.writerWithDefaultPrettyPrinter().writeValueAsBytes(metadata));
                ObjectNode pairMetadata = MAPPER.createObjectNode();
                pairMetadata.set("generationParameters", MAPPER.valueToTree(pairParameters));
                pairMetadata.put("requestedSeed", manifestNode == null ? requestedSeed : manifestNode.path("requestedSeed").asLong());
                pairMetadata.put("seed", result.getSeed());
                writeAtomically(manifest, MAPPER.writerWithDefaultPrettyPrinter().writeValueAsBytes(pairMetadata));
                return result;
            } catch (IOException e) {
                // Surface persistence failures instead of treating a broken cache as a successful hit.
                throw new IllegalStateException("Failed to access Stable Diffusion test cache entry: " + entry, e);
            } catch (tools.jackson.core.JacksonException e) {
                throw new IllegalStateException("Invalid Stable Diffusion test cache entry: " + entry, e);
            }
        }
    }

    private Map<String, Object> commonParameters(String kind, String prompt, String negativePrompt, long seed, String theme) {
        StableDiffusionConfig config = getConfig();
        String resolvedNegative = negativePrompt != null && !negativePrompt.isBlank()
                ? negativePrompt : StableDiffusionService.NEGATIVE_PROMPT;
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("cacheVersion", "header".equals(kind)
                ? "stable-diffusion-test-header-cache-v5" : "stable-diffusion-test-cache-v4");
        parameters.put("imageType", kind);
        parameters.put("prompt", prompt);
        parameters.put("negativePrompt", resolvedNegative);
        parameters.put("theme", theme);
        parameters.put("apiUrl", config.getApiUrl());
        parameters.put("modelName", config.getModelName());
        parameters.put("steps", config.getDefaultSteps());
        parameters.put("sampler", config.getDefaultSampler());
        parameters.put("cfgScale", config.getCfgScale());
        parameters.put("seed", seed);
        return parameters;
    }

    private void deleteCachedType(Path entryDirectory, String kind) throws IOException {
        try (var files = Files.newDirectoryStream(entryDirectory, kind + "-*")) {
            for (Path file : files) {
                Files.deleteIfExists(file);
            }
        }
    }

    @Override
    protected GeneratedImageResult generateAvatarImage(String avatarName, String prompt, String negativePrompt,
                                                       StableDiffusionService.ProgressCallback progress, long seed)
            throws StableDiffusionException {
        StableDiffusionConfig config         = getConfig();
        int                   outputSize     = config.getAvatarOutputSize();
        int                   generationSize = Math.max(config.getGenerationSize(), outputSize);
        String                theme          = avatarTheme(prompt);
        Map<String, Object>   parameters     = commonParameters("avatar", prompt, negativePrompt, seed, theme);
        parameters.put("generationWidth", generationSize);
        parameters.put("generationHeight", generationSize);
        parameters.put("outputWidth", outputSize);
        parameters.put("outputHeight", outputSize);
        return cached(avatarName, parameters, () -> super.generateAvatarImage(avatarName, prompt, negativePrompt, progress, seed));
    }

    @Override
    protected GeneratedImageResult generateHeaderImage(String avatarName, String prompt, String negativePrompt,
                                                       StableDiffusionService.ProgressCallback progress, long seed,
                                                       TiledDiffusionOptions options, boolean dark) throws StableDiffusionException {
        String              theme      = dark ? "dark" : "light";
        Map<String, Object> parameters = commonParameters("header", prompt, negativePrompt, seed, theme);
        parameters.put("generationWidth", 1024);
        parameters.put("generationHeight", HEADER_GENERATION_HEIGHT);
        boolean tiled = options != null && options.isEnabled();
        parameters.put("tiledDiffusionEnabled", tiled);
        if (tiled) {
            parameters.put("overwriteImageSize", options.isOverwriteImageSize());
            parameters.put("imageWidth", options.getImageWidth());
            parameters.put("imageHeight", options.getImageHeight());
            parameters.put("latentTileWidth", options.getLatentTileWidth());
            parameters.put("latentTileHeight", options.getLatentTileHeight());
            parameters.put("latentTileOverlap", options.getLatentTileOverlap());
            parameters.put("latentTileBatchSize", options.getLatentTileBatchSize());
        }
        return cached(avatarName, parameters,
                () -> super.generateHeaderImage(avatarName, prompt, negativePrompt, progress, seed, options, dark));
    }

    private byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    private void writeAtomically(Path target, byte[] contents) throws IOException {
        Path temporary = Files.createTempFile(target.getParent(), target.getFileName().toString(), ".tmp");
        try {
            Files.write(temporary, contents);
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    @FunctionalInterface
    private interface Generation {
        GeneratedImageResult generate() throws StableDiffusionException;
    }
}
