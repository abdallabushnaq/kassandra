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

package de.bushnaq.abdalla.kassandra.ui.introduction.util;

import de.bushnaq.abdalla.kassandra.ai.tts.narrator.Narrator;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;

/**
 * Creates introduction-video narrators with a shared narration policy.
 */
public final class IntroductionVideoNarration {
    private static final String ENABLED_PROPERTY = "kassandra.introduction-video.narration.enabled";

    private IntroductionVideoNarration() {
    }

    /**
     * Creates a narrator using the default Christopher voice.
     *
     * @param relativeFolder output directory for chronological WAV files
     * @return the narrator configured for this introduction-video run
     * @throws Exception if narrator initialization fails
     */
    public static Narrator create(String relativeFolder) throws Exception {
        return create(relativeFolder, "christopher");
    }

    /**
     * Creates a narrator using the requested voice and shared narration policy.
     * Headless runs always disable narration, regardless of the system property. Set
     * {@code -Dkassandra.introduction-video.narration.enabled=false} to disable it in headed runs.
     *
     * @param relativeFolder output directory for chronological WAV files
     * @param voiceReference voice reference used for synthesis
     * @return the narrator configured for this introduction-video run
     * @throws Exception if narrator initialization fails
     */
    public static Narrator create(String relativeFolder, String voiceReference) throws Exception {
        boolean enabled = Boolean.parseBoolean(System.getProperty(ENABLED_PROPERTY, "true"))
                && !HumanizedSeleniumHandler.isSeleniumHeadless();
        return Narrator.withChatterboxTTS(relativeFolder, voiceReference, enabled);
    }
}
