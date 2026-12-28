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

import de.bushnaq.abdalla.kassandra.dto.AvatarUpdateRequest;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Central service for AI avatar generation.
 */
@Service
@Slf4j
public class AvatarService {

    /**
     * Prompt suffix appended to dark-avatar SD calls.
     */
    public static final String                DARK_PROMPT_SUFFIX       = ", simple dark background";
    /**
     * Prompt suffix appended to light-avatar SD calls.
     */
    public static final String                LIGHT_PROMPT_SUFFIX      = ", simple white background";
    /**
     * -- GETTER --
     * Exposes the Stable Diffusion configuration so non-Spring callers (e.g. UI dialogs)
     * can read values such as the API URL without a direct
     * dependency.
     * <p>
     * Returns the current {@link StableDiffusionConfig} instance.
     */
    @Getter
    @Autowired
    private             StableDiffusionConfig config;

    @Autowired
    private StableDiffusionService stableDiffusionService;

    private GeneratedImageResult fallbackResult(GeneratedImageResult result, String prompt, String negativePrompt) {
        // Retain the requested prompt so saving a placeholder does not discard the user's description.
        result.setPrompt(prompt);
        result.setNegativePrompt(negativePrompt != null && !negativePrompt.isBlank() ? negativePrompt : StableDiffusionService.NEGATIVE_PROMPT);
        return result;
    }

    /**
     * Generates a dark-background AI avatar with a custom negative prompt and optional progress callback.
     *
     * @param basePrompt     Core prompt; the dark-background suffix is appended internally.
     * @param negativePrompt Negative prompt; falls back to {@link StableDiffusionService#NEGATIVE_PROMPT} when null.
     * @param lightResult    Full result from the corresponding {@link #generateLightAvatar} call.
     * @param progress       Optional callback invoked on each SD polling tick; may be {@code null}.
     * @return {@link GeneratedImageResult} containing the original and resized dark images.
     * @throws StableDiffusionException if Stable Diffusion is unavailable or generation fails.
     */
    public GeneratedImageResult generateDarkAvatar(String basePrompt, String negativePrompt, GeneratedImageResult lightResult,
                                                   StableDiffusionService.ProgressCallback progress)
            throws StableDiffusionException {
        return generateDarkAvatar(basePrompt, basePrompt, negativePrompt, lightResult, progress);
    }

    /**
     * Generates a dark-background avatar associated with the named entity.
     *
     * @param avatarName     entity name used to group cached images
     * @param basePrompt     core prompt; the dark-background suffix is appended internally
     * @param negativePrompt negative prompt
     * @param lightResult    matching light-avatar result, including its seed
     * @param progress       optional progress callback
     * @return the generated dark avatar
     * @throws StableDiffusionException if generation is unavailable or fails
     */
    public GeneratedImageResult generateDarkAvatar(String avatarName, String basePrompt, String negativePrompt,
                                                   GeneratedImageResult lightResult,
                                                   StableDiffusionService.ProgressCallback progress)
            throws StableDiffusionException {
        return generateAvatarImage(avatarName, themedPrompt(basePrompt, true), negativePrompt, progress, lightResult.getSeed());
    }

    /**
     * Generates a square avatar image after its theme prompt has been composed.
     *
     * @param prompt composed prompt
     * @param negativePrompt negative prompt
     * @param progress optional progress callback
     * @param seed requested seed
     * @return generated image and metadata
     * @throws StableDiffusionException if generation is unavailable or fails
     */
    protected GeneratedImageResult generateAvatarImage(String avatarName, String prompt, String negativePrompt,
                                                        StableDiffusionService.ProgressCallback progress, long seed)
            throws StableDiffusionException {
        if (!stableDiffusionService.isAvailable()) {
            throw new StableDiffusionException("Stable Diffusion is not available");
        }
        return stableDiffusionService.text2ImgWithOriginal(prompt, negativePrompt,
                config.getAvatarOutputSize(), progress, seed, config.getCfgScale());
    }

    /**
     * Generates a dark-background AI avatar with a custom negative prompt, falling back to a
     * programmatic placeholder if Stable Diffusion is unavailable or generation fails.
     *
     * @param basePrompt       Core prompt passed to {@link #generateDarkAvatar(String, String, GeneratedImageResult, StableDiffusionService.ProgressCallback)}.
     * @param negativePrompt   Negative prompt; falls back to {@link StableDiffusionService#NEGATIVE_PROMPT} when null.
     * @param lightResult      Full result from the matching light-avatar generation.
     * @param fallbackIconName Icon name used to generate default image; may be {@code null}.
     * @param progress         Optional generation progress callback; may be {@code null}.
     * @return {@link GeneratedImageResult} — either AI-generated or the programmatic default.
     */
    public GeneratedImageResult generateDarkAvatarWithFallback(String basePrompt, String negativePrompt,
                                                               GeneratedImageResult lightResult, String fallbackIconName, StableDiffusionService.ProgressCallback progress) {
        return generateDarkAvatarWithFallback(basePrompt, basePrompt, negativePrompt, lightResult, fallbackIconName, progress);
    }

    /**
     * Generates a dark avatar for the named entity, falling back to a programmatic placeholder on generation failure.
     *
     * @param avatarName       entity name used to group cached images
     * @param basePrompt       core prompt
     * @param negativePrompt   negative prompt
     * @param lightResult      matching light-avatar result
     * @param fallbackIconName icon used by the placeholder generator
     * @param progress         optional generation progress callback
     * @return generated or fallback dark avatar
     */
    public GeneratedImageResult generateDarkAvatarWithFallback(String avatarName, String basePrompt, String negativePrompt,
                                                               GeneratedImageResult lightResult, String fallbackIconName,
                                                               StableDiffusionService.ProgressCallback progress) {
        try {
            return generateDarkAvatar(avatarName, basePrompt, negativePrompt, lightResult, progress);
        } catch (StableDiffusionException e) {
            log.warn("Failed to generate dark avatar (icon={}): {}", fallbackIconName, e.getMessage());
            return fallbackResult(stableDiffusionService.generateDefaultDarkAvatar(fallbackIconName, config.getAvatarDarkBackgroundColor()), themedPrompt(basePrompt, true), negativePrompt);
        }
    }

    /**
     * Generates a light-background AI avatar with a custom negative prompt and optional progress callback.
     *
     * @param prompt         Core prompt; the light-background suffix is appended internally.
     * @param negativePrompt Negative prompt; falls back to {@link StableDiffusionService#NEGATIVE_PROMPT} when null.
     * @param progress       Optional callback invoked on each SD polling tick; may be {@code null}.
     * @return {@link GeneratedImageResult} containing the original and resized images, plus the SD seed.
     * @throws StableDiffusionException if Stable Diffusion is unavailable or generation fails.
     */
    public GeneratedImageResult generateLightAvatar(String prompt, String negativePrompt, StableDiffusionService.ProgressCallback progress)
            throws StableDiffusionException {
        return generateLightAvatar(prompt, negativePrompt, progress, null);
    }

    /**
     * Generates a light-background AI avatar with an optional Stable Diffusion seed.
     *
     * @param prompt         Core prompt; the light-background suffix is appended internally.
     * @param negativePrompt Negative prompt; falls back to {@link StableDiffusionService#NEGATIVE_PROMPT} when null.
     * @param progress       Optional callback invoked on each SD polling tick; may be {@code null}.
     * @param seed           Optional Stable Diffusion seed; {@code null} requests a random seed.
     * @return {@link GeneratedImageResult} containing the original and resized images, plus the SD seed.
     * @throws StableDiffusionException if Stable Diffusion is unavailable or generation fails.
     */
    public GeneratedImageResult generateLightAvatar(String prompt, String negativePrompt, StableDiffusionService.ProgressCallback progress, Long seed)
            throws StableDiffusionException {
        return generateLightAvatar(prompt, prompt, negativePrompt, progress, seed);
    }

    /**
     * Generates a light-background avatar for the named entity.
     *
     * @param avatarName     entity name used to group cached images
     * @param prompt         core prompt
     * @param negativePrompt negative prompt
     * @param progress       optional progress callback
     * @param seed           optional Stable Diffusion seed; null requests a random seed
     * @return generated light avatar
     * @throws StableDiffusionException if generation is unavailable or fails
     */
    public GeneratedImageResult generateLightAvatar(String avatarName, String prompt, String negativePrompt,
                                                    StableDiffusionService.ProgressCallback progress, Long seed)
            throws StableDiffusionException {
        return generateAvatarImage(avatarName, themedPrompt(prompt, false), negativePrompt, progress, seed != null ? seed : -1L);
    }

    /**
     * Generates a light-background AI avatar with a custom negative prompt, falling back to a
     * programmatic placeholder if Stable Diffusion is unavailable or generation fails.
     *
     * @param prompt           Core prompt passed to {@link #generateLightAvatar(String, String, StableDiffusionService.ProgressCallback)}.
     * @param negativePrompt   Negative prompt; falls back to {@link StableDiffusionService#NEGATIVE_PROMPT} when null.
     * @param fallbackIconName Icon name used to generate default image; may be {@code null}.
     * @param progress         Optional generation progress callback; may be {@code null}.
     * @return {@link GeneratedImageResult} — either AI-generated or the programmatic default.
     */
    public GeneratedImageResult generateLightAvatarWithFallback(String prompt, String negativePrompt, String fallbackIconName, StableDiffusionService.ProgressCallback progress) {
        return generateLightAvatarWithFallback(prompt, prompt, negativePrompt, fallbackIconName, progress, null);
    }

    /**
     * Generates a light-background AI avatar with an optional seed, falling back to a
     * programmatic placeholder if Stable Diffusion is unavailable or generation fails.
     *
     * @param prompt           Core prompt passed to {@link #generateLightAvatar(String, String, StableDiffusionService.ProgressCallback, Long)}.
     * @param negativePrompt   Negative prompt; falls back to {@link StableDiffusionService#NEGATIVE_PROMPT} when null.
     * @param fallbackIconName Icon name used to generate default image; may be {@code null}.
     * @param progress         Optional generation progress callback; may be {@code null}.
     * @param seed             Optional Stable Diffusion seed; {@code null} requests a random seed.
     * @return {@link GeneratedImageResult} — either AI-generated or the programmatic default.
     */
    public GeneratedImageResult generateLightAvatarWithFallback(String prompt, String negativePrompt, String fallbackIconName,
                                                                  StableDiffusionService.ProgressCallback progress, Long seed) {
        return generateLightAvatarWithFallback(prompt, prompt, negativePrompt, fallbackIconName, progress, seed);
    }

    /**
     * Generates a light avatar for the named entity, falling back to a programmatic placeholder on generation failure.
     *
     * @param avatarName       entity name used to group cached images
     * @param prompt           core prompt
     * @param negativePrompt   negative prompt
     * @param fallbackIconName icon used by the placeholder generator
     * @param progress         optional generation progress callback
     * @param seed             optional Stable Diffusion seed; null requests a random seed
     * @return generated or fallback light avatar
     */
    public GeneratedImageResult generateLightAvatarWithFallback(String avatarName, String prompt, String negativePrompt,
                                                                 String fallbackIconName,
                                                                 StableDiffusionService.ProgressCallback progress, Long seed) {
        try {
            return generateLightAvatar(avatarName, prompt, negativePrompt, progress, seed);
        } catch (StableDiffusionException e) {
            log.warn("Failed to generate light avatar (icon={}): {}", fallbackIconName, e.getMessage());
            return fallbackResult(stableDiffusionService.generateDefaultLightAvatar(fallbackIconName, config.getAvatarLightBackgroundColor()), themedPrompt(prompt, false), negativePrompt);
        }
    }

    private String themedPrompt(String prompt, boolean dark) {
        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException("Image description cannot be null or blank");
        }
        return prompt.trim() + (dark ? DARK_PROMPT_SUFFIX : LIGHT_PROMPT_SUFFIX);
    }

    /**
     * Creates the light and dark default avatar of an entity that has no generated image.
     *
     * @param iconName Vaadin icon to draw
     * @return request that stores both images
     */
    public AvatarUpdateRequest createDefaultAvatar(String iconName) {
        GeneratedImageResult light   = stableDiffusionService.generateDefaultLightAvatar(iconName);
        GeneratedImageResult dark    = stableDiffusionService.generateDefaultDarkAvatar(iconName);
        AvatarUpdateRequest  request = new AvatarUpdateRequest();
        request.setLightAvatarImage(light.getResizedImage());
        request.setLightAvatarImageOriginal(light.getOriginalImage());
        request.setDarkAvatarImage(dark.getResizedImage());
        request.setDarkAvatarImageOriginal(dark.getOriginalImage());
        return request;
    }
}
