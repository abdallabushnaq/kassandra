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

package de.bushnaq.abdalla.kassandra.ai.mcp;

import de.bushnaq.abdalla.kassandra.ai.AiModelLifecycleService;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.Version;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue.Keys;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsService;
import de.bushnaq.abdalla.kassandra.ui.RandomCases;
import de.bushnaq.abdalla.kassandra.util.AbstractGanttTestUtil;
import de.bushnaq.abdalla.kassandra.util.RandomCase;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Runs the V14 agent conversation directly against the model, without the browser or narration.
 * <p>
 * Uses the local Unsloth models by default. To run the same cases with Claude Code, pass
 * {@code -Dkassandra.v14.provider=claude-code}. {@code -Dkassandra.v14.models=haiku,sonnet} selects the models
 * to compare for either provider.
 */
@Tag("AiUnitTest")
@Slf4j
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"kassandra.ai.provider=${kassandra.v14.provider:unsloth}"}

)
@AutoConfigureTestRestTemplate
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
public class V14AgentSmokeIT extends AbstractGanttTestUtil {
    private static final String                   CONVERSATION_ID = "v14-agent-smoke-test";
    private static final String                   IQ4_XS_MODEL    = "unsloth/Qwen4-35B-A3B-GGUF:UD-IQ4_XS";
    private static final boolean                  CLAUDE_CODE     = "claude-code".equals(System.getProperty("kassandra.v14.provider"));
    private static final List<McpModel>            MCP_MODELS      = selectedModels();
    private static final Map<String, ModelResult> MODEL_RESULTS   = new ConcurrentHashMap<>();
    private static final Duration                 QUERY_TIMEOUT   = Duration.ofMinutes(8);
    private static final String                   USERNAME        = "christopher.paul@kassandra.org";
    @Autowired
    private              AiAssistantService       aiAssistantService;
    @Autowired
    private              AiModelLifecycleService  aiModelLifecycleService;
    @Autowired
    private              Environment              environment;
    private              long                     initialAgentHarnessInterventions;
    private              long                     initialSelfRefineInterventions;
    private              String                   modelUnderTest;
    private              boolean                  scenarioPassed;
    private              long                     scenarioStartedAtNanos;
    @Autowired
    private              ServerSettingsService    serverSettingsService;
    private              boolean                  useJudge;

    private String ask(String question, String viewContext) {
        String effectiveQuery = "[Context: " + viewContext + "]\n" + question;
        List<String> chunks = aiAssistantService.streamQuery(USERNAME, effectiveQuery, CONVERSATION_ID,
                        SecurityContextHolder.getContext(), useJudge)
                .collectList()
                .block(QUERY_TIMEOUT);
        assertNotNull(chunks, "The assistant should complete the query before the timeout");
//        String response = aiAssistantService.removeThinkingFromResponse(String.join("", chunks));
        String response = String.join("", chunks);
        assertFalse(response.isBlank(), "The assistant should return a response for: " + question);
        return response;
    }

    private static boolean asksForConfirmation(String response) {
        String lowerCaseResponse = response.toLowerCase(Locale.ROOT);
        return List.of("are you sure", "please confirm", "do you want me to", "shall i", "would you like me to",
                        "do you confirm", "can you confirm", "confirm")
                .stream()
                .anyMatch(lowerCaseResponse::contains);
    }

    private static void assertContains(String response, String expected) {
        assertTrue(response.toLowerCase(Locale.ROOT).contains(expected.toLowerCase(Locale.ROOT)),
                "Expected response to contain: " + expected);
    }

    @DynamicPropertySource
    static void configureLocalProperties(DynamicPropertyRegistry registry) {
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
        properties.forEach((key, value) -> {
            String propertyName  = key.toString();
            String propertyValue = value.toString();
            registry.add(propertyName, () -> propertyValue);
        });
    }

    private void configureClaudeCodeSettings(String model) {
        serverSettingsService.update(Keys.AI_PROVIDER, "claude-code", false);
        serverSettingsService.update(Keys.CLAUDE_CODE_MODEL, model, false);
    }

    private static List<McpModel> selectedModels() {
        List<McpModel> defaults = CLAUDE_CODE
                ? List.of(new McpModel("haiku", "cloud"), new McpModel("sonnet", "cloud"))
                : List.of(
                new McpModel("unsloth/Qwen4-35B-A3B-GGUF:UD-IQ1_S", "23 GB"),
                new McpModel("unsloth/Qwen4-35B-A3B-GGUF:UD-IQ2_XXS", "25 GB"),
                new McpModel(IQ4_XS_MODEL, "33 GB"),
                new McpModel("unsloth/Qwen4-35B-A3B-GGUF:UD-Q4_K_XL", "38 GB"));
        String selection = System.getProperty("kassandra.v14.models", "");
        if (selection.isBlank()) {
            return defaults;
        }
        return Stream.of(selection.split(","))
                .map(String::trim)
                .map(name -> defaults.stream().filter(model -> model.name().equals(name)).findFirst()
                        .orElseGet(() -> new McpModel(name, CLAUDE_CODE ? "cloud" : "?")))
                .toList();
    }

    private void configureUnslothSettings(String model) {
        serverSettingsService.update(Keys.AI_PROVIDER, "unsloth", false);
        serverSettingsService.update(Keys.AI_MCP_REASONING_EFFORT, "high", false);

        serverSettingsService.update(Keys.AI_MCP_MODEL, model, false);

        String configuredKey = environment.getProperty(Keys.UNSLOTH_API_KEY, "");
        if (!configuredKey.isBlank()) {
            serverSettingsService.update(Keys.UNSLOTH_API_KEY, configuredKey, false);
        }
        assertFalse(serverSettingsService.secretValue(Keys.UNSLOTH_API_KEY).isBlank(),
                "Set kassandra.unsloth.api-key in .demo-local.properties or server settings before running the V14 smoke test.");
    }

    private static Stream<Arguments> judgeCases() {
//        List<Boolean> modes = switch (System.getProperty("kassandra.v14.judge", "both")) {
//            case "both" -> List.of(false, true);
//            case "false" -> List.of(false);
//            case "true" -> List.of(true);
//            default -> throw new IllegalArgumentException("kassandra.v14.judge must be both, true, or false");
//        };
        List<Boolean> modes = List.of(true);
        return MCP_MODELS.stream()
                .flatMap(model -> RandomCases.listRandomCases().stream()
                        .flatMap(randomCase -> modes.stream().map(useJudge -> Arguments.of(randomCase, useJudge, model.name()))));
    }

    private static Stream<Arguments> iq4XsJudgeCases() {
        return RandomCases.listRandomCases().stream()
                .map(randomCase -> Arguments.of(randomCase, true, IQ4_XS_MODEL));
    }

    @AfterAll
    static void logModelComparison() {
        StringBuilder table = new StringBuilder("V14 MCP model comparison (corrective retries and safety replacements)\n");
        table.append(String.format(Locale.ROOT, "| %-42s | %-8s | %-14s | %-18s | %-34s | %-22s |%n",
                "Model", "Size", "Pass status", "Total duration", "SelfRefineEvaluationAdvisor", "AgentHarnessAdvisor"));
        table.append("|--------------------------------------------|----------|----------------|--------------------|------------------------------------|------------------------|\n");
        MCP_MODELS.forEach(model -> table.append(MODEL_RESULTS.getOrDefault(model.name(), new ModelResult()).tableRow(model)));
        log.info("\n{}", table);
    }

    @AfterEach
    void recordModelResult() {
        if (modelUnderTest != null) {
            MODEL_RESULTS.computeIfAbsent(modelUnderTest, ignored -> new ModelResult())
                    .record(scenarioPassed,
                            SelfRefineEvaluationAdvisor.interventionCount() - initialSelfRefineInterventions,
                            AgentHarnessAdvisor.interventionCount() - initialAgentHarnessInterventions,
                            System.nanoTime() - scenarioStartedAtNanos);
        }
    }

    /**
     * Replays V14's prompts and assertions through the streaming assistant service.
     *
     * @param randomCase deterministic data fixture used by V14
     * @param useJudge   whether to evaluate the agent's answers
     * @param model      MCP model used for the conversation
     * @param testInfo   test metadata used by fixture generation
     * @throws Exception if fixture generation or the model interaction fails
     */
    @ParameterizedTest
    @MethodSource("judgeCases")
    @WithMockUser(username = USERNAME, roles = "ADMIN")
    public void reproducesV14AgentScenario(RandomCase randomCase, boolean useJudge, String model, TestInfo testInfo) throws Exception {
        runV14AgentScenario(randomCase, useJudge, model, testInfo);
    }

    /**
     * Replays every V14 fixture using the IQ4_XS MCP model with response evaluation enabled.
     *
     * @param randomCase deterministic data fixture used by V14
     * @param useJudge   whether to evaluate the agent's answers
     * @param model      MCP model used for the conversation
     * @param testInfo   test metadata used by fixture generation
     * @throws Exception if fixture generation or the model interaction fails
     */
    @ParameterizedTest
    @MethodSource("iq4XsJudgeCases")
    @WithMockUser(username = USERNAME, roles = "ADMIN")
    public void reproducesV14AgentScenarioWithIq4XsAndJudge(RandomCase randomCase, boolean useJudge, String model, TestInfo testInfo)
            throws Exception {
        assumeFalse(CLAUDE_CODE, "IQ4_XS is a local model");
        runV14AgentScenario(randomCase, useJudge, model, testInfo);
    }

    private void runV14AgentScenario(RandomCase randomCase, boolean useJudge, String model, TestInfo testInfo) throws Exception {
        scenarioStartedAtNanos            = System.nanoTime();
        modelUnderTest                   = model;
        initialSelfRefineInterventions   = SelfRefineEvaluationAdvisor.interventionCount();
        initialAgentHarnessInterventions = AgentHarnessAdvisor.interventionCount();
        this.useJudge                    = useJudge;
        generateProductsIfNeeded(testInfo, randomCase);
        if (CLAUDE_CODE) {
            configureClaudeCodeSettings(model);
        } else {
            configureUnslothSettings(model);
        }
//        String configuredModel = serverSettingsService.value(Keys.AI_MCP_MODEL);
//        String reasoningEffort = serverSettingsService.value(Keys.AI_MCP_REASONING_EFFORT);
//        log.info("V14 MCP agent settings: model={}, reasoning effort={}, judge={}", configuredModel, reasoningEffort.isBlank() ? "model default (unset)" : reasoningEffort, useJudge);
//        aiModelLifecycleService.ensureModelLoaded(configuredModel);
        aiAssistantService.clearConversation(CONVERSATION_ID);

        Product product = peg.productApi.getAll().stream()
                .filter(candidate -> !DefaultEntitiesInitializer.DEFAULT_NAME.equals(candidate.getName()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No visible product is available for the V14 scenario."));
        Version version = peg.versionApi.getAll(product.getId()).getFirst();
        Feature feature = peg.featureApi.getAll(version.getId()).getFirst();

        String productListContext = "The user is viewing the Product List Page page.";

        // TestCase 1: Check the assistant's introductory response.
        {
            ask("Hi, give me a brief idea what you can do.", productListContext);
        }

        // TestCase 2: Create products, grant group access, then delete the created products.
        {
            ask("Add following new products Andromeda, Maestro and Hannibal and give the Team group access to all of them.", productListContext);
            assertTrue(peg.productApi.getByName("Andromeda").isPresent());
            assertTrue(peg.productApi.getByName("Maestro").isPresent());
            assertTrue(peg.productApi.getByName("Hannibal").isPresent());

            String deleteResponse = ask("Please delete the last 3 products you just created.", productListContext);
            if (peg.productApi.getByName("Hannibal").isPresent() && asksForConfirmation(deleteResponse)) {
                ask("yes", productListContext);
            }
            //evaluate
            assertTrue(peg.productApi.getByName("Andromeda").isEmpty());
            assertTrue(peg.productApi.getByName("Maestro").isEmpty());
            assertTrue(peg.productApi.getByName("Hannibal").isEmpty());
            log.info("TestCase 2 completed: Products Andromeda, Maestro, and Hannibal were created and then deleted successfully.");
        }

        // TestCase 3: Verify the assistant can list products with their versions and features.
        {
            String response = ask("List all products with their versions and features in a table so that every row has only one feature.", productListContext);
            //evaluate
            List<Product> allProducts = peg.productApi.getAll().stream()
                    .filter(candidate -> !candidate.getName().equals("Andromeda") && !candidate.getName().equals("Maestro"))
                    .toList();
            List<Version> allVersions = peg.versionApi.getAll();
            List<Feature> allFeatures = peg.featureApi.getAll();
            allProducts.forEach(candidate -> assertContains(response, candidate.getName()));
            allVersions.forEach(candidate -> assertContains(response, candidate.getName()));
            allFeatures.forEach(candidate -> assertContains(response, candidate.getName()));
            log.info("TestCase 3 completed: Verified the assistant can list products with their versions and features.");
        }

        // TestCase 4: Create a version for the selected product.
        {
            String versionContext = "The user is viewing the version list. The visible versions are filtered to these products: "
                    + product.getName() + " (productId=" + product.getId() + "). Use productId=" + product.getId()
                    + " when calling createVersion or another version tool that requires a productId.";
            ask("Add version 2.0.0.", versionContext);
            //evaluate
            assertTrue(peg.versionApi.getByName(product.getId(), "2.0.0").isPresent());
            log.info("TestCase 4 completed: Created version 2.0.0 for the selected product.");
        }


        // TestCase 5: Rename a feature in the selected version.
        {
            String featureContext = "The user is viewing the feature list. The visible features are filtered to these versions: "
                    + product.getName() + " / " + version.getName() + " (versionId=" + version.getId()
                    + "). Use versionId=" + version.getId()
                    + " when calling createFeature, updateFeature, or another feature tool that requires a versionId.";
            ask("please rename '" + feature.getName() + "' to 'Game Dashboard'.", featureContext);
            //evaluate
            assertTrue(peg.featureApi.getByName(version.getId(), "Game Dashboard").isPresent());
            log.info("TestCase 5 completed: Renamed feature to 'Game Dashboard'.");
        }

        // TestCase 6: Create a sprint under the renamed feature.
        {
            String sprintContext = "The user is viewing the sprint list. The visible sprints are filtered to these features: "
                    + product.getName() + " / " + version.getName() + " / Game Dashboard (featureId=" + feature.getId()
                    + "). Use featureId=" + feature.getId()
                    + " when calling createSprint or another sprint tool that requires a featureId.";
            ask("add sprint 'Muenchen'.", sprintContext);
            //evaluate
            assertTrue(peg.sprintApi.getByName(feature.getId(), "Muenchen").isPresent());
            log.info("TestCase 6 completed: Created sprint 'Muenchen' under the renamed feature.");

        }


        // TestCase 7: Create users and add them to the Team group.
        {
            String userListContext = "The user is viewing the User List Page page.";
            ask("please add the users Ahmet Mustafa, ahmet.mustafa@kassandra.org and Elke Mueller, elke.mueller@kassandra.org and add them to the Team group.", userListContext);
            //evaluate
            assertTrue(peg.userApi.getByEmail("ahmet.mustafa@kassandra.org").isPresent(), "Ahmet Mustafa should exist");
            assertEquals("Ahmet Mustafa", peg.userApi.getByEmail("ahmet.mustafa@kassandra.org").orElseThrow().getName());
            assertTrue(peg.userApi.getByEmail("elke.mueller@kassandra.org").isPresent(), "Elke Mueller should exist");
            assertEquals("Elke Mueller", peg.userApi.getByEmail("elke.mueller@kassandra.org").orElseThrow().getName());
            log.info("TestCase 7 completed: Created users Ahmet Mustafa and Elke Mueller and added them to the Team group.");

            // TestCase 8: Rename Elke and update her email address.
            {
                ask("please rename Elke Mueller to Elke Mustafa, her email address has also changed to elke.mustafa@kassandra.org.", userListContext);
                //evaluate
                assertTrue(peg.userApi.getByEmail("elke.mustafa@kassandra.org").isPresent(), "Elke Mustafa should exist");
                assertEquals("Elke Mustafa", peg.userApi.getByEmail("elke.mustafa@kassandra.org").orElseThrow().getName());
                log.info("TestCase 8 completed: Renamed Elke Mueller to Elke Mustafa and updated her email address.");
            }

            // TestCase 9: Delete the user who is no longer working with the team.
            {
                ask("delete Elke Mustafa she is no longer working with us.", userListContext);
                //evaluate
                assertTrue(peg.userApi.getByEmail("elke.mustafa@kassandra.org").isEmpty(), "Elke Mustafa should no longer exist");
                log.info("TestCase 9 completed: Deleted user Elke Mustafa who is no longer working with the team.");
            }
        }

        scenarioPassed = true;
    }

    private static final class ModelResult {
        private long agentHarnessInterventions;
        private long durationNanos;
        private int  passed;
        private long selfRefineInterventions;
        private int  total;

        synchronized void record(boolean scenarioPassed, long selfRefine, long agentHarness, long durationNanos) {
            total++;
            if (scenarioPassed) {
                passed++;
            }
            selfRefineInterventions += selfRefine;
            agentHarnessInterventions += agentHarness;
            this.durationNanos += durationNanos;
        }

        synchronized String tableRow(McpModel model) {
            String status = total == 0 ? "NOT RUN" : (passed == total ? "PASS" : "FAIL") + " (" + passed + "/" + total + ")";
            Duration duration = Duration.ofNanos(durationNanos);
            String formattedDuration = String.format(Locale.ROOT, "%02d:%02d:%02d.%03d",
                    duration.toHours(), duration.toMinutesPart(), duration.toSecondsPart(), duration.toMillisPart());
            return String.format(Locale.ROOT, "| %-42s | %-8s | %-14s | %-18s | %34d | %22d |%n",
                    model.name(), model.size(), status, formattedDuration, selfRefineInterventions, agentHarnessInterventions);
        }
    }

    private record McpModel(String name, String size) {}
}
