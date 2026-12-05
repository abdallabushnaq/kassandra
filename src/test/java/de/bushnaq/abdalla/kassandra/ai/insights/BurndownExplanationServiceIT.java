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

package de.bushnaq.abdalla.kassandra.ai.insights;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Version;
import de.bushnaq.abdalla.kassandra.rest.api.FeatureApi;
import de.bushnaq.abdalla.kassandra.rest.api.VersionApi;
import de.bushnaq.abdalla.kassandra.service.GanttBurndownChartService;
import de.bushnaq.abdalla.kassandra.service.insights.BurndownExplanationService;
import de.bushnaq.abdalla.kassandra.service.insights.SprintSimulationBrief;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.util.H2DatabaseStateManager;
import de.bushnaq.abdalla.kassandra.util.RandomCase;
import de.bushnaq.abdalla.kassandra.util.SimulatorUtil;
import de.bushnaq.abdalla.kassandra.util.TestInfoUtil;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static de.bushnaq.abdalla.kassandra.util.SimulatorUtil.safeFileName;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Generates explanations for each sprint in a seeded simulation with a 50% sick-sprint probability.
 */
@Tag("AiUnitTest")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {
                "server.port=${test.server.port:0}",
                "spring.profiles.active=test",
                "spring.security.basic.enabled=false"
        }
)
@AutoConfigureMockMvc
@AutoConfigureTestRestTemplate
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
public class BurndownExplanationServiceIT extends AbstractKeycloakUiTestUtil {
    private static final double                     CHART_VISUAL_SCALE = 2.0;
    private static final ObjectMapper               JSON_MAPPER        = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(SerializationFeature.WRITE_DURATIONS_AS_TIMESTAMPS);
    @Autowired
    private              BurndownExplanationService burndownExplanationService;
    @Autowired
    private              BurndownNarrativeGenerator burndownNarrativeGenerator;
    @Autowired
    private              H2DatabaseStateManager     databaseStateManager;
    @Autowired
    private              FeatureApi                 featureApi;
    @Autowired
    private              GanttBurndownChartService  ganttBurndownChartService;
    @TempDir
    private              Path                       temporaryDirectory;
    @Autowired
    private              VersionApi                 versionApi;

    /**
     * Generates and stores a narrative and its structured evidence for every simulated sprint.
     *
     * @param randomCase seeded simulation configuration supplied by the shared random-case provider
     * @param testInfo   current test metadata used by the fixture generator
     * @throws Exception if simulation setup, chart generation, model generation, or artifact writing fails
     */
    @ParameterizedTest
    @MethodSource("de.bushnaq.abdalla.kassandra.ui.RandomCases#listRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testGenerateBurndownExplanations(RandomCase randomCase, TestInfo testInfo) throws Exception {
        String testMethodName = testInfo.getTestMethod().orElseThrow().getName() + "-burndown-explanation-"
                + randomCase.getTestCaseIndex();
        TestInfoUtil.setTestMethod(testInfo, testMethodName);
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(getClass().getName(), testMethodName);

        Path outputDirectory = Path.of("test-results", getClass().getSimpleName(), safeFileName(testMethodName));
        Files.createDirectories(outputDirectory);
        Path initialDatabaseSnapshot = SimulatorUtil.createInitialDatabaseSnapshot(databaseStateManager, temporaryDirectory, "burndown-explanation-baseline-");
        SimulatorUtil.restoreInitialDatabaseSnapshot(databaseStateManager, entityManager, initialDatabaseSnapshot);

        RandomCase simulationCase = randomCase.withProbabilities(builder -> builder
                .sickSprintProbability(0.5f)
                .overrunProbability(0.5f)
                .resourceBottlenecks(true)
        );
        generateProductsIfNeeded(testInfo, simulationCase, true);

        List<Sprint> sprints = SimulatorUtil.loadSprints(SecurityContextHolder.getContext().getAuthentication(), peg.sprintApi, peg.userApi, peg.taskApi, peg.worklogApi);
        Map<UUID, Feature> featuresById = featureApi.getAll().stream()
                .collect(Collectors.toMap(Feature::getId, Function.identity()));
        Map<UUID, Version> versionsById = versionApi.getAll().stream()
                .collect(Collectors.toMap(Version::getId, Function.identity()));
        assertFalse(sprints.isEmpty(), "The simulation should generate at least one sprint");
        for (Sprint sprint : sprints.stream().sorted(Comparator.comparing(Sprint::getName)).toList()) {
            Feature feature = featuresById.get(sprint.getFeatureId());
            assertNotNull(feature, "Each generated sprint should reference an existing feature");
            Version version = versionsById.get(feature.getVersionId());
            assertNotNull(version, "Each generated feature should reference an existing version");
            feature.setVersion(version);
            sprint.setFeature(feature);
            // Future sprints have not started by the comparison cutoff and therefore have no observed work to evaluate.
            if (sprint.getStart() == null || sprint.getStart().isAfter(simulationCase.getNow().toLocalDateTime()))
                continue;
            Path sprintOutputDirectory = outputDirectory.resolve(safeFileName(sprint.getName()));
            Files.createDirectories(sprintOutputDirectory);
            SimulatorUtil.generateScenarioCharts("50-percent-sick-leave", List.of(sprint), ganttBurndownChartService, sprintOutputDirectory, CHART_VISUAL_SCALE);
            SprintSimulationBrief simulationBrief = burndownExplanationService.explainWithSimulation(sprint, simulationCase.getNow().toLocalDateTime());
            String                narrative       = burndownNarrativeGenerator.generateWithSimulation(simulationBrief);
            Files.writeString(sprintOutputDirectory.resolve("simulation-brief.json"), JSON_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(simulationBrief), StandardCharsets.UTF_8);
            Files.writeString(sprintOutputDirectory.resolve("explanation.md"), narrative, StandardCharsets.UTF_8);
        }
    }
}
