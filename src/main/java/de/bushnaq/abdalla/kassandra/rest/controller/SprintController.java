/*
 *
 * Copyright (C) 2025-2025 Abdalla Bushnaq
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

package de.bushnaq.abdalla.kassandra.rest.controller;

import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dao.SprintAvatarDAO;
import de.bushnaq.abdalla.kassandra.dao.SprintAvatarGenerationDataDAO;
import de.bushnaq.abdalla.kassandra.dao.SprintDAO;
import de.bushnaq.abdalla.kassandra.dto.AvatarUpdateRequest;
import de.bushnaq.abdalla.kassandra.dto.CloseSprintRequest;
import de.bushnaq.abdalla.kassandra.dto.AvatarWrapper;
import de.bushnaq.abdalla.kassandra.dto.util.AvatarUtil;
import de.bushnaq.abdalla.kassandra.repository.*;
import de.bushnaq.abdalla.kassandra.rest.exception.UniqueConstraintViolationException;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.service.ProductAclService;
import de.bushnaq.abdalla.kassandra.service.PlanningChangeService;
import de.bushnaq.abdalla.kassandra.service.SprintCloseService;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/sprint")
@Slf4j
public class SprintController {

    /**
     * Sorts sprints by start date ascending (nulls last), then by id for a stable secondary order.
     */
    private static final Comparator<SprintDAO> BY_START_THEN_ID =
            Comparator.comparing(SprintDAO::getStart, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(SprintDAO::getId);

    @Autowired
    EntityManager entityManager;
    @Autowired
    private FeatureRepository                    featureRepository;
    @Autowired
    private ProductAclService                    productAclService;
    @Autowired
    private PlanningChangeService                planningChangeService;
    @Autowired
    private SprintAvatarGenerationDataRepository sprintAvatarGenerationDataRepository;
    @Autowired
    private SprintAvatarRepository               sprintAvatarRepository;
    @Autowired
    private SprintCloseService                   sprintCloseService;
    @Autowired
    private SprintRepository                     sprintRepository;
    @Autowired
    private VersionRepository                    versionRepository;

    @DeleteMapping("/{id}")
    @PreAuthorize("@aclSecurityService.hasSprintAccess(#id) or hasRole('ADMIN')")
    @Transactional
    public void delete(@PathVariable UUID id) {
        // Prevent deletion of the Backlog sprint
        SprintDAO sprint = sprintRepository.findById(id).orElseThrow();
        if (DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME.equals(sprint.getName())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot delete the Backlog sprint");
        }

        // Delete avatars first (cascade delete)
        sprintAvatarRepository.deleteBySprintId(id);
        sprintAvatarGenerationDataRepository.deleteBySprintId(id);
        // Then delete sprint
        planningChangeService.deleteTree(SprintDAO.class, id, "Deleted sprint hierarchy");
    }

    @GetMapping("/{id}")
    @PreAuthorize("@aclSecurityService.hasSprintAccess(#id) or hasRole('ADMIN')")
    public SprintDAO get(@PathVariable UUID id) {
        SprintDAO sprintEntity = sprintRepository.findById(id).orElseThrow();
        return sprintEntity;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public List<SprintDAO> getAll() {
        // Admin can see all sprints
        if (SecurityUtils.isAdmin()) {
            return sprintRepository.findAll().stream()
                    .sorted(BY_START_THEN_ID)
                    .collect(Collectors.toList());
        }

        // Regular users only see sprints of products they have access to
        return sprintRepository.findAll().stream()
                .filter(sprint -> {
                    UUID productId = featureRepository.findById(sprint.getFeatureId())
                            .flatMap(feature -> versionRepository.findById(feature.getVersionId()))
                            .map(version -> version.getProductId())
                            .orElse(null);
                    return productId != null && productAclService.hasAccess(productId, SecurityUtils.getUserEmail());
                })
                .sorted(BY_START_THEN_ID)
                .collect(Collectors.toList());
    }

    @GetMapping("/feature/{featureId}")
    @PreAuthorize("@aclSecurityService.hasFeatureAccess(#featureId) or hasRole('ADMIN')")
    public List<SprintDAO> getAll(@PathVariable UUID featureId) {
        return sprintRepository.findByFeatureId(featureId).stream()
                .sorted(BY_START_THEN_ID)
                .collect(Collectors.toList());
    }

    @GetMapping("/{id}/avatar")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<AvatarWrapper> getAvatar(@PathVariable UUID id) {
        return sprintAvatarRepository.findBySprintId(id)
                .map(avatar -> {
                    if (avatar.getLightAvatarImage() == null || avatar.getLightAvatarImage().length == 0) {
                        return ResponseEntity.status(HttpStatus.NOT_FOUND).body((AvatarWrapper) null);
                    }
                    return ResponseEntity.ok(new AvatarWrapper(avatar.getLightAvatarImage()));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(null));
    }

    /**
     * Returns image variants and their theme-independent generation inputs.
     *
     * @param id the sprint ID
     * @return the stored images and editable metadata
     */
    @GetMapping("/{id}/avatar/full")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<AvatarUpdateRequest> getAvatarFull(@PathVariable UUID id) {
        AvatarUpdateRequest response = new AvatarUpdateRequest();

        // Get avatar images (light + dark)
        sprintAvatarRepository.findBySprintId(id)
                .ifPresent(avatar -> {
                    response.setLightAvatarImage(avatar.getLightAvatarImage());
                    response.setDarkAvatarImage(avatar.getDarkAvatarImage());
                    response.setLightHeaderImage(avatar.getLightHeaderImage());
                    response.setDarkHeaderImage(avatar.getDarkHeaderImage());
                });

        // Get generation data (originals + prompt)
        sprintAvatarGenerationDataRepository.findBySprintId(id)
                .ifPresent(genData -> {
                    response.setLightAvatarImageOriginal(genData.getLightAvatarImageOriginal());
                    response.setDarkAvatarImageOriginal(genData.getDarkAvatarImageOriginal());
                    response.setAvatarPrompt(genData.getAvatarPrompt());
                    response.setHeaderPrompt(genData.getHeaderPrompt());
                    response.setNegativePrompt(genData.getNegativePrompt());
                    response.setStyle(genData.getStyle());
                });

        return ResponseEntity.ok(response);
    }

    @GetMapping("/backlog")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public SprintDAO getBacklogSprint() {
        SprintDAO backlog = sprintRepository.findByName(DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME);
        if (backlog == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Backlog sprint not found");
        }
        return backlog;
    }

    @GetMapping("/feature/{featureId}/by-name/{name}")
    @PreAuthorize("@aclSecurityService.hasFeatureAccess(#featureId) or hasRole('ADMIN')")
    public ResponseEntity<SprintDAO> getByName(@PathVariable UUID featureId, @PathVariable String name) {
        SprintDAO sprint = sprintRepository.findByNameAndFeatureId(name, featureId);
        if (sprint == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(sprint);
    }

    /**
     * Return the dark-mode avatar for the given sprint.
     * Falls back to the light avatar when no dark variant has been stored yet.
     *
     * @param id The sprint ID
     * @return The dark avatar image, or the light avatar as fallback, or 404 if no avatar exists
     */
    @GetMapping("/{id}/dark-avatar")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<AvatarWrapper> getDarkAvatar(@PathVariable UUID id) {
        return sprintAvatarRepository.findBySprintId(id)
                .map(avatar -> {
                    byte[] imageBytes = avatar.getDarkAvatarImage();
                    if (imageBytes == null || imageBytes.length == 0) {
                        // Fall back to light image when dark variant not yet generated
                        imageBytes = avatar.getLightAvatarImage();
                    }
                    if (imageBytes == null || imageBytes.length == 0) {
                        return ResponseEntity.status(HttpStatus.NOT_FOUND).body((AvatarWrapper) null);
                    }
                    return ResponseEntity.ok(new AvatarWrapper(imageBytes));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(null));
    }

    /**
     * Return the light-mode header image for the given sprint.
     *
     * @param id The sprint ID
     * @return The header image, or 404 if no header exists
     */
    @GetMapping("/{id}/header")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<AvatarWrapper> getHeader(@PathVariable UUID id) {
        return sprintAvatarRepository.findBySprintId(id)
                .map(avatar -> {
                    if (avatar.getLightHeaderImage() == null || avatar.getLightHeaderImage().length == 0) {
                        return ResponseEntity.status(HttpStatus.NOT_FOUND).body((AvatarWrapper) null);
                    }
                    return ResponseEntity.ok(new AvatarWrapper(avatar.getLightHeaderImage()));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(null));
    }

    /**
     * Return the dark-mode header image for the given sprint.
     * Falls back to the light header when no dark variant has been stored yet.
     *
     * @param id The sprint ID
     * @return The dark header image, its light fallback, or 404 if no header exists
     */
    @GetMapping("/{id}/dark-header")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<AvatarWrapper> getDarkHeader(@PathVariable UUID id) {
        return sprintAvatarRepository.findBySprintId(id)
                .map(avatar -> {
                    byte[] imageBytes = avatar.getDarkHeaderImage();
                    if (imageBytes == null || imageBytes.length == 0) {
                        imageBytes = avatar.getLightHeaderImage();
                    }
                    if (imageBytes == null || imageBytes.length == 0) {
                        return ResponseEntity.status(HttpStatus.NOT_FOUND).body((AvatarWrapper) null);
                    }
                    return ResponseEntity.ok(new AvatarWrapper(imageBytes));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(null));
    }

    @PostMapping()
    @PreAuthorize("@aclSecurityService.hasFeatureAccess(#sprintDAO.featureId) or hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<SprintDAO> save(@RequestBody SprintDAO sprintDAO) {
        // Prevent creating another Backlog sprint (globally unique name)
        if (DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME.equals(sprintDAO.getName())) {
            SprintDAO existingBacklog = sprintRepository.findByName(DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME);
            if (existingBacklog != null) {
                throw new UniqueConstraintViolationException("Sprint", "name", sprintDAO.getName());
            }
        }

        // Check if a sprint with the same name already exists for this feature
        if (sprintRepository.existsByNameAndFeatureId(sprintDAO.getName(), sprintDAO.getFeatureId())) {
            throw new UniqueConstraintViolationException("Sprint", "name", sprintDAO.getName());
        }
        planningChangeService.persist(sprintDAO, "Created sprint");
        return ResponseEntity.ok(sprintDAO);
    }

    /**
     * Closes a running sprint. Its open tasks go to another sprint of the same product or to the backlog.
     *
     * @param id      the sprint ID
     * @param request where the open tasks go, and the result
     * @return the closed sprint
     */
    @PutMapping("/{id}/close")
    @PreAuthorize("@aclSecurityService.hasSprintAccess(#id) or hasRole('ADMIN')")
    public SprintDAO close(@PathVariable UUID id, @RequestBody CloseSprintRequest request) {
        return sprintCloseService.close(id, request);
    }

    /**
     * Opens a closed sprint again. The tasks that were moved stay where they are.
     *
     * @param id the sprint ID
     * @return the running sprint
     */
    @PutMapping("/{id}/reopen")
    @PreAuthorize("@aclSecurityService.hasSprintAccess(#id) or hasRole('ADMIN')")
    public SprintDAO reopen(@PathVariable UUID id) {
        return sprintCloseService.reopen(id);
    }

    @PutMapping()
    @PreAuthorize("@aclSecurityService.hasSprintAccess(#sprintEntity.id) or hasRole('ADMIN')")
    @Transactional
    public SprintDAO update(@RequestBody SprintDAO sprintEntity) {
        // Check if another sprint with the same name exists in the same feature (excluding the current sprint)
        if (sprintRepository.existsByNameAndFeatureIdAndIdNot(sprintEntity.getName(), sprintEntity.getFeatureId(), sprintEntity.getId())) {
            throw new UniqueConstraintViolationException("Sprint", "name", sprintEntity.getName());
        }
        return planningChangeService.update(sprintEntity, "Updated sprint");
    }

    /**
     * Updates image variants and generation inputs, preserving omitted fields.
     *
     * @param id      the sprint ID
     * @param request images and metadata to update
     * @return success, or an error if the entity is missing or access is denied
     */
    @PutMapping("/{id}/avatar/full")
    @PreAuthorize("@aclSecurityService.hasSprintAccess(#id) or hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<Void> updateAvatarFull(@PathVariable UUID id, @RequestBody AvatarUpdateRequest request) {
        // Verify sprint exists
        Optional<SprintDAO> sprintOpt = sprintRepository.findById(id);
        if (sprintOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        SprintDAO sprint = sprintOpt.get();

        // Update or create avatar image (light)
        if (request.getLightAvatarImage() != null && request.getLightAvatarImage().length != 0) {
            SprintAvatarDAO avatar = sprintAvatarRepository.findBySprintId(id)
                    .orElse(new SprintAvatarDAO());
            avatar.setSprintId(id);
            avatar.setLightAvatarImage(request.getLightAvatarImage());
            sprintAvatarRepository.save(avatar);
        }

        // Update or create dark avatar image; compute and persist darkAvatarHash automatically
        if (request.getDarkAvatarImage() != null && request.getDarkAvatarImage().length != 0) {
            SprintAvatarDAO avatar = sprintAvatarRepository.findBySprintId(id)
                    .orElse(new SprintAvatarDAO());
            avatar.setSprintId(id);
            avatar.setDarkAvatarImage(request.getDarkAvatarImage());
            sprintAvatarRepository.save(avatar);

            sprint.setDarkAvatarHash(AvatarUtil.computeHash(request.getDarkAvatarImage()));
            sprintRepository.save(sprint);
        }

        if (request.getLightHeaderImage() != null && request.getLightHeaderImage().length != 0) {
            SprintAvatarDAO avatar = sprintAvatarRepository.findBySprintId(id)
                    .orElse(new SprintAvatarDAO());
            avatar.setSprintId(id);
            avatar.setLightHeaderImage(request.getLightHeaderImage());
            sprintAvatarRepository.save(avatar);

            sprint.setLightHeaderHash(AvatarUtil.computeHash(request.getLightHeaderImage()));
            sprintRepository.save(sprint);
        }

        if (request.getDarkHeaderImage() != null && request.getDarkHeaderImage().length != 0) {
            SprintAvatarDAO avatar = sprintAvatarRepository.findBySprintId(id)
                    .orElse(new SprintAvatarDAO());
            avatar.setSprintId(id);
            avatar.setDarkHeaderImage(request.getDarkHeaderImage());
            sprintAvatarRepository.save(avatar);

            sprint.setDarkHeaderHash(AvatarUtil.computeHash(request.getDarkHeaderImage()));
            sprintRepository.save(sprint);
        }

        // Update or create generation data (light + dark originals + prompts)
        if (request.getLightAvatarImageOriginal() != null || request.getDarkAvatarImageOriginal() != null
                || request.getAvatarPrompt() != null || request.getHeaderPrompt() != null
                || request.getNegativePrompt() != null || request.getStyle() != null) {
            SprintAvatarGenerationDataDAO genData = sprintAvatarGenerationDataRepository.findBySprintId(id)
                    .orElse(new SprintAvatarGenerationDataDAO());
            genData.setSprintId(id);

            if (request.getLightAvatarImageOriginal() != null && request.getLightAvatarImageOriginal().length != 0) {
                genData.setLightAvatarImageOriginal(request.getLightAvatarImageOriginal());
            }

            if (request.getDarkAvatarImageOriginal() != null && request.getDarkAvatarImageOriginal().length != 0) {
                genData.setDarkAvatarImageOriginal(request.getDarkAvatarImageOriginal());
            }

            if (request.getAvatarPrompt() != null) {
                genData.setAvatarPrompt(request.getAvatarPrompt());
            }
            if (request.getHeaderPrompt() != null) {
                genData.setHeaderPrompt(request.getHeaderPrompt());
            }
            if (request.getNegativePrompt() != null) {
                genData.setNegativePrompt(request.getNegativePrompt());
            }
            if (request.getStyle() != null) {
                genData.setStyle(request.getStyle());
            }

            sprintAvatarGenerationDataRepository.save(genData);
        }

        log.info("SprintController.updateAvatarFull: Updated avatar for sprintId {}", id);
        return ResponseEntity.ok().build();
    }
}