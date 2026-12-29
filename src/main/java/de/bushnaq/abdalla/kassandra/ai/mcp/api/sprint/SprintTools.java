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

package de.bushnaq.abdalla.kassandra.ai.mcp.api.sprint;

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.ai.insights.BurndownNarrativeGenerator;
import de.bushnaq.abdalla.kassandra.ai.mcp.KassandraToolCallResultConverter;
import de.bushnaq.abdalla.kassandra.ai.mcp.ToolActivityContextHolder;
import de.bushnaq.abdalla.kassandra.ai.mcp.ToolEffect;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.AvatarService;
import de.bushnaq.abdalla.kassandra.dto.AvatarUpdateRequest;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Version;
import de.bushnaq.abdalla.kassandra.dto.util.AvatarUtil;
import de.bushnaq.abdalla.kassandra.dto.util.IconPrompt;
import de.bushnaq.abdalla.kassandra.rest.api.FeatureApi;
import de.bushnaq.abdalla.kassandra.rest.api.SprintApi;
import de.bushnaq.abdalla.kassandra.rest.api.VersionApi;
import de.bushnaq.abdalla.kassandra.service.SprintTimeService;
import de.bushnaq.abdalla.kassandra.service.insights.SprintDataLoader;
import de.bushnaq.abdalla.kassandra.service.insights.SprintExplanationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Spring AI native tool implementations for Sprint operations.
 * Uses @Tool annotation for automatic tool registration with ChatClient.
 */
@Component
@Slf4j
public class SprintTools {

    @Autowired
    @Qualifier("aiSprintApi")
    private SprintApi sprintApi;
    @Autowired
    @Qualifier("aiFeatureApi")
    private FeatureApi featureApi;
    @Autowired
    @Qualifier("aiVersionApi")
    private VersionApi versionApi;
    @Autowired
    private AvatarService avatarService;
    @Autowired
    private SprintDataLoader sprintDataLoader;
    @Autowired
    private SprintExplanationService sprintExplanationService;
    @Autowired
    private SprintTimeService sprintTimeService;

    @ToolEffect(ToolEffect.Type.WRITE)
    @Tool(description = "Create a new sprint for a feature.", resultConverter = KassandraToolCallResultConverter.class)
    public SprintDto createSprint(
            @ToolParam(description = "Unique sprint name") String name,
            @ToolParam(description = "The featureId this sprint belongs to") UUID featureId) {
        Sprint sprint = new Sprint();
        sprint.setName(name);
        sprint.setFeatureId(featureId);
        AvatarUpdateRequest avatar = avatarService.createDefaultAvatar("exit");
        avatar.setAvatarPrompt(IconPrompt.getDefaultAvatarPrompt(name));
        avatar.setNegativePrompt(IconPrompt.getDefaultAvatarNegativePrompt());
        sprint.setLightAvatarHash(AvatarUtil.computeHash(avatar.getLightAvatarImage()));
        sprint.setDarkAvatarHash(AvatarUtil.computeHash(avatar.getDarkAvatarImage()));
        Sprint savedSprint = sprintApi.persist(sprint);
        sprintApi.updateAvatarFull(savedSprint.getId(), avatar);
        ToolActivityContextHolder.reportActivity("created sprint '" + savedSprint.getName() + "' with ID: " + savedSprint.getId());
        return SprintDto.from(savedSprint);
    }

    @ToolEffect(ToolEffect.Type.WRITE)
    @Tool(description = "Delete a sprint by its sprintId.", resultConverter = KassandraToolCallResultConverter.class)
    public void deleteSprint(
            @ToolParam(description = "The sprintId") UUID sprintId) {
        Sprint sprint = sprintApi.getById(sprintId);
        if (sprint == null) {
            throw new IllegalArgumentException("Sprint not found with ID: " + sprintId);
        }
        ToolActivityContextHolder.reportActivity("Deleting sprint '" + sprint.getName() + "' (ID: " + sprintId + ")");
        sprintApi.deleteById(sprintId);
        ToolActivityContextHolder.reportActivity("Deleted sprint '" + sprint.getName() + "' (ID: " + sprintId + ")");
    }

    /**
     * Computes sprint simulation evidence for the assistant to explain.
     *
     * @param sprintId identifier of the authorized sprint
     * @return simulation evidence with interpretation guidance
     * @throws IllegalArgumentException if the sprint does not exist
     * @throws IllegalStateException if its feature or version is missing
     */
    @ToolEffect(ToolEffect.Type.READ)
    @Tool(description = "Explain a sprint's delays using sick-leave, estimate-overrun and Cascading Delays simulations. Use a known sprintId and summarize the returned evidence.", resultConverter = KassandraToolCallResultConverter.class)
    public String explainSprintSimulation(@ToolParam(description = "The sprintId") UUID sprintId) {
        var now = ParameterOptions.getLocalNow();
        ToolActivityContextHolder.reportActivity("Simulating sprint " + sprintId);
        Sprint sprint = sprintDataLoader.load(sprintId, now);
        Feature feature = featureApi.getById(sprint.getFeatureId());
        if (feature == null) {
            throw new IllegalStateException("Feature not found for sprint " + sprintId);
        }
        Version version = versionApi.getById(feature.getVersionId());
        if (version == null) {
            throw new IllegalStateException("Version not found for sprint " + sprintId);
        }
        feature.setVersion(version);
        sprint.setFeature(feature);
        String evidence = BurndownNarrativeGenerator.describeSimulation(sprintExplanationService.explainWithSimulation(sprint, now));
        ToolActivityContextHolder.reportActivity("Completed sprint simulation for '" + sprint.getName() + "'");
        return evidence;
    }

    @ToolEffect(ToolEffect.Type.READ)
    @Tool(description = "Get all sprints accessible to the current user.", resultConverter = KassandraToolCallResultConverter.class)
    public List<SprintDto> getAllSprints() {
        List<Sprint> sprints = sprintApi.getAll();
        sprintTimeService.refreshTimes(sprints);
        ToolActivityContextHolder.reportActivity("read " + sprints.size() + " sprints.");
        return sprints.stream().map(SprintDto::from).collect(Collectors.toList());
    }

    @ToolEffect(ToolEffect.Type.READ)
    @Tool(description = "Get all sprints for a feature.", resultConverter = KassandraToolCallResultConverter.class)
    public List<SprintDto> getAllSprintsByFeatureId(
            @ToolParam(description = "The featureId") UUID featureId) {
        List<Sprint> sprints = sprintApi.getAll(featureId);
        sprintTimeService.refreshTimes(sprints);
        ToolActivityContextHolder.reportActivity("Found " + sprints.size() + " sprints for feature " + featureId + ".");
        return sprints.stream().map(SprintDto::from).collect(Collectors.toList());
    }

    @ToolEffect(ToolEffect.Type.READ)
    @Tool(description = "Get a sprint by its sprintId.", resultConverter = KassandraToolCallResultConverter.class)
    public SprintDto getSprintById(
            @ToolParam(description = "The sprintId") UUID sprintId) {
        return load(sprintId);
    }

    @ToolEffect(ToolEffect.Type.READ)
    @Tool(description = "Get a sprint by name within a feature.", resultConverter = KassandraToolCallResultConverter.class)
    public SprintDto getSprintByName(
            @ToolParam(description = "The featureId the sprint belongs to") UUID featureId,
            @ToolParam(description = "The sprint name") String name) {
        return sprintApi.getByName(featureId, name)
                .map(sprint -> load(sprint.getId()))
                .orElseThrow(() -> new IllegalArgumentException("Sprint '" + name + "' not found in feature " + featureId));
    }

    @ToolEffect(ToolEffect.Type.WRITE)
    @Tool(description = "Update a sprint name by its sprintId.", resultConverter = KassandraToolCallResultConverter.class)
    public SprintDto updateSprint(
            @ToolParam(description = "The sprintId") UUID sprintId,
            @ToolParam(description = "The new sprint name") String name) {
        Sprint sprint = sprintApi.getById(sprintId);
        if (sprint == null) {
            throw new IllegalArgumentException("Sprint not found with ID: " + sprintId);
        }
        ToolActivityContextHolder.reportActivity("Updating sprint " + sprintId + " with name: " + name);
        sprint.setName(name);
        sprintApi.update(sprint);
        return load(sprintId);
    }

    /** Loads a sprint with the same forecast and times that its page shows. The saved ones can be old. */
    private SprintDto load(UUID sprintId) {
        return SprintDto.from(sprintDataLoader.load(sprintId, ParameterOptions.getLocalNow()));
    }
}
