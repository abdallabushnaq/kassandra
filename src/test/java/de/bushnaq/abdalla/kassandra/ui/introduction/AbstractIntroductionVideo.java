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

package de.bushnaq.abdalla.kassandra.ui.introduction;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.ai.tts.narrator.Narrator;
import de.bushnaq.abdalla.kassandra.ui.component.ChatAgentPanel;
import de.bushnaq.abdalla.kassandra.ui.dialog.ImagePromptDialog;
import de.bushnaq.abdalla.kassandra.ui.introduction.util.InstructionVideo;
import de.bushnaq.abdalla.kassandra.ui.introduction.util.IntroductionVideoNarration;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.BrowserWindow;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Abstract base class for introduction video tests that interact with the Kassandra AI chat panel.
 * <p>
 * Provides helpers to:
 * <ul>
 *   <li>Wait for the AI to finish responding ({@link #waitForAi()})</li>
 *   <li>Wait and return the AI's reply text ({@link #submitQueryAndWaitForAiAndGetResponse()})</li>
 *   <li>Read the text of the last AI response bubble ({@link #getLastAiResponse()})</li>
 *   <li>Detect whether the agent is asking for explicit confirmation ({@link #isAgentAskingForConfirmation()})</li>
 * </ul>
 */
@Slf4j
public abstract class AbstractIntroductionVideo extends AbstractKeycloakUiTestUtil {

    /**
     * Phrases that indicate the AI is asking the user to confirm a destructive or significant action.
     * Deliberately narrow to avoid false positives from "Can I help you with anything else?"-style
     * tail questions that agents commonly append after completing a task.
     */
    private static final String[]                 CONFIRMATION_PHRASES = {
            "are you sure",
            "please confirm",
            "do you want me to",
            "shall i",
            "would you like me to",
            "do you confirm",
            "can you confirm",
            "confirm"
    };
    /**
     * Start of the message that the chat panel shows when the AI request failed.
     */
    private static final String                   AI_ERROR_PREFIX      = "Error: ";
    @Autowired
    protected            HumanizedSeleniumHandler seleniumHandler;
    protected static     InstructionVideo         video                = new InstructionVideo();

    /**
     * Creates a narrator using the shared introduction-video narration policy.
     *
     * @param relativeFolder output directory for chronological WAV files
     * @return the narrator configured for this introduction-video run
     * @throws Exception if narrator initialization fails
     */
    protected Narrator createIntroductionNarrator(String relativeFolder) throws Exception {
        return IntroductionVideoNarration.create(relativeFolder);
    }

    /**
     * Creates a narrator with the requested voice using the shared introduction-video narration policy.
     *
     * @param relativeFolder output directory for chronological WAV files
     * @param voiceReference voice reference used for synthesis
     * @return the narrator configured for this introduction-video run
     * @throws Exception if narrator initialization fails
     */
    protected Narrator createIntroductionNarrator(String relativeFolder, String voiceReference) throws Exception {
        return IntroductionVideoNarration.create(relativeFolder, voiceReference);
    }

    protected void approveAiPlan() {
        if (isAgentAskingForConfirmation()) {
            seleniumHandler.setTextArea(ChatAgentPanel.AI_QUERY_INPUT, "yes");
            seleniumHandler.click(ChatAgentPanel.AI_SUBMIT_BUTTON);
            waitForAi();
        }
    }

    private void createSideCar() {
        String videoName   = prepareVideoName(video.getTitle() + " " + InstructionVideo.VIDEO_SUBTITLE + "-" + video.getVersion());
        Path   sideCarPath = Paths.get("test-recordings", InstructionVideo.TARGET_FOLDER, videoName + ".json");
        try {
            Files.createDirectories(sideCarPath.getParent());
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("title", video.getTitle());
            metadata.put("description", video.getDescription());
            metadata.put("tags", video.getTags());
            metadata.put("categoryId", video.getCategoryId());
            metadata.put("privacyStatus", video.getPrivacyStatus());
            metadata.put("playlistId", video.getPlaylistId());
            new ObjectMapper()
                    .enable(SerializationFeature.INDENT_OUTPUT)
                    .writeValue(sideCarPath.toFile(), metadata);
            log.debug("Created sidecar file: {}", sideCarPath.toAbsolutePath());
        } catch (IOException e) {
            log.warn("Failed to create sidecar file: {}", sideCarPath.toAbsolutePath(), e);
        }
    }

    /**
     * Returns the text content of the last AI response bubble currently visible in the chat panel.
     * Reads the element with id {@link Kassandra#AI_LAST_RESPONSE} directly from the DOM.
     * <p>
     * Safe to call immediately after {@link #waitForAi()} because the submit button is re-enabled
     * only after the AI message has already been appended to the conversation history.
     *
     * @return the AI response text, or an empty string if the element is not found
     */
    protected String getLastAiResponse() {
        Object result = seleniumHandler.executeJavaScript(
                "var els = document.querySelectorAll('#" + ChatAgentPanel.AI_LAST_RESPONSE + "');" +
                        "var el = els.length > 0 ? els[els.length - 1] : null;" +
                        "return el ? el.innerText : '';");
        return result != null ? result.toString() : "";
    }

    /**
     * Returns {@code true} if the last agent response contains a phrase that indicates the agent
     * is asking the user to explicitly confirm a pending action (e.g. a deletion).
     * <p>
     * The check is intentionally narrow: it only matches well-known confirmation-request patterns
     * and does NOT trigger on generic tail questions like "Is there anything else I can help you with?".
     * Logs the detected phrase at WARN level to aid debugging of false positives.
     *
     * @return {@code true} if a confirmation phrase is detected in the last agent response
     */
    protected boolean isAgentAskingForConfirmation() {
        String response = getLastAiResponse();
        if (response == null || response.isBlank()) {
            return false;
        }
        String lower = response.toLowerCase(Locale.ROOT);
        for (String phrase : CONFIRMATION_PHRASES) {
            if (lower.contains(phrase)) {
                log.warn("Agent is asking for confirmation — detected phrase '{}' in response: {}", phrase, response);
                return true;
            }
        }
        return false;
    }


    private String prepareVideoName(String videoName) {
        return videoName.toLowerCase().replaceAll("[\\\\/:*?\"<>|_,. ]", "-");
    }

    protected void processQuery(String query) {
        seleniumHandler.setTextArea(ChatAgentPanel.AI_QUERY_INPUT, query);
        submitQuery();
    }

    protected String processQueryAndWaitForAnswer(String query) {
        seleniumHandler.setTextArea(ChatAgentPanel.AI_QUERY_INPUT, query);
        return submitQueryAndWaitForAiAndGetResponse();
    }

    /**
     * Registers the properties of {@code .demo-local.properties}, if the file exists.
     */
    protected static void registerLocalProperties(DynamicPropertyRegistry registry) {
        Path propertiesFile = Path.of(".demo-local.properties");
        if (!Files.exists(propertiesFile)) {
            return;
        }

        Properties properties = new Properties();
        try (var reader = Files.newBufferedReader(propertiesFile)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load .demo-local.properties", e);
        }
        properties.forEach((key, value) -> registry.add(key.toString(), value::toString));
    }

    protected void startRecording() {
        if (HumanizedSeleniumHandler.isSeleniumHeadless()) {
            log.info("Running in headless mode; skipping introduction video recording.");
            return;
        }
        try {
            BrowserWindow.bringToFront(seleniumHandler.getDriver());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        seleniumHandler.startRecording(InstructionVideo.TARGET_FOLDER, prepareVideoName(video.getTitle() + " " + InstructionVideo.VIDEO_SUBTITLE + "-" + video.getVersion()));
        createSideCar();
    }

    protected void configureStableDiffusionForIntroduction() {
        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
    }

    protected void submitQuery() {
        seleniumHandler.click(ChatAgentPanel.AI_SUBMIT_BUTTON);
        seleniumHandler.waitForElementToBeDisabled(ChatAgentPanel.AI_SUBMIT_BUTTON);
    }

    /**
     * Waits for the AI to finish responding and returns the reply text.
     * Equivalent to calling {@link #waitForAi()} followed by {@link #getLastAiResponse()}.
     * Fails if the chat panel shows an error, because the error would be visible in the video.
     *
     * @return the AI response text, or an empty string if the element is not found
     */
    protected String submitQueryAndWaitForAiAndGetResponse() {
        submitQuery();
        return waitForAiAndGetResponse();
    }

    /**
     * Waits for the AI to answer a query that has already been submitted and returns the reply text.
     * Fails if the chat panel shows an error, because the error would be visible in the video.
     *
     * @return the AI response text, or an empty string if the element is not found
     */
    protected String waitForAiAndGetResponse() {
        waitForAi();
        String response = getLastAiResponse();
        if (response.contains(AI_ERROR_PREFIX)) {
            throw new IllegalStateException("The Kassandra Agent answered with an error: " + response);
        }
        scrollToLastAiResponse();
        return response;
    }

    /**
     * Scrolls the chat so that the last answer is visible from its beginning, together with the question above it.
     * The chat panel scrolls before the answer has its final height, which can leave the answer below the visible area.
     */
    private void scrollToLastAiResponse() {
        seleniumHandler.wait(500);// the answer is rendered in the browser after the submit button is enabled
        seleniumHandler.executeJavaScript(
                "var els = document.querySelectorAll('#" + ChatAgentPanel.AI_LAST_RESPONSE + "');" +
                        "var el = els.length > 0 ? els[els.length - 1] : null;" +
                        "if (el) { el.style.scrollMarginTop = '80px'; el.scrollIntoView({behavior: 'smooth', block: 'start'}); }");
        seleniumHandler.wait(1000);
    }

    /**
     * Waits up to 480 seconds for the AI submit button to become enabled again,
     * indicating that the AI has finished processing and its reply has been rendered.
     */
    protected void waitForAi() {
        seleniumHandler.pushWaitDuration(Duration.ofSeconds(480));
        seleniumHandler.waitForElementToBeEnabled(ChatAgentPanel.AI_SUBMIT_BUTTON);
        seleniumHandler.popWaitDuration();
    }

    /**
     * Waits up to 120 seconds for the dark-avatar generation to finish, indicated by the dark
     * update button ({@link ImagePromptDialog#ID_DARK_UPDATE_BUTTON}) becoming interactable again.
     */
    protected void waitForDarkStableDiffusion() {
        seleniumHandler.pushWaitDuration(Duration.ofSeconds(120));
        seleniumHandler.waitForElementToBeInteractable(ImagePromptDialog.ID_DARK_UPDATE_BUTTON);
        seleniumHandler.popWaitDuration();
    }

    protected void waitForStableDiffusion() {
        seleniumHandler.pushWaitDuration(Duration.ofSeconds(120));
        seleniumHandler.waitForElementToBeInteractable(ImagePromptDialog.ID_GENERATE_BUTTON);
        seleniumHandler.popWaitDuration();
    }
}
