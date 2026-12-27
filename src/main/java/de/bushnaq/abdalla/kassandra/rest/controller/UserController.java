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

import de.bushnaq.abdalla.kassandra.service.ProductAclService;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dao.UserAvatarDAO;
import de.bushnaq.abdalla.kassandra.dao.UserAvatarGenerationDataDAO;
import de.bushnaq.abdalla.kassandra.dao.UserDAO;
import de.bushnaq.abdalla.kassandra.dto.AvatarUpdateRequest;
import de.bushnaq.abdalla.kassandra.dto.AvatarWrapper;
import de.bushnaq.abdalla.kassandra.dto.util.AvatarUtil;
import de.bushnaq.abdalla.kassandra.report.dao.theme.Theme;
import de.bushnaq.abdalla.kassandra.repository.*;
import de.bushnaq.abdalla.kassandra.rest.debug.DebugUtil;
import de.bushnaq.abdalla.kassandra.rest.exception.UniqueConstraintViolationException;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.service.UserRoleService;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;
import java.util.Optional;

@RestController
@RequestMapping("/api/user")
@Slf4j
public class UserController {

    @Autowired
    DebugUtil debugUtil;

    @Autowired
    EntityManager entityManager;

    @Autowired
    private LocationRepository                 locationRepository;
    @Autowired
    private ProductAclService                  productAclService;
    @Autowired
    private UserAvatarGenerationDataRepository userAvatarGenerationDataRepository;
    @Autowired
    private UserAvatarRepository               userAvatarRepository;
    @Autowired
    private UserGroupRepository                userGroupRepository;
    @Autowired
    private UserRepository                     userRepository;
    @Autowired
    private UserRoleService                    userRoleService;

    /**
     * Check if the current user can modify the target user.
     * Admins can modify any user, regular users can only modify themselves.
     *
     * @param targetUserEmail the email of the user being modified
     * @return true if modification is allowed, false otherwise
     */
    private boolean canUserModifyUser(String targetUserEmail) {
        // Admins can modify any user
        if (SecurityUtils.isAdmin()) {
            return true;
        }

        // Regular users can only modify themselves
        String currentUserEmail = SecurityUtils.getUserEmail();
        return currentUserEmail.equals(targetUserEmail);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void delete(@PathVariable UUID id) {
        // Delete avatars first (cascade delete)
        userAvatarRepository.deleteByUserId(id);
        userAvatarGenerationDataRepository.deleteByUserId(id);
        // Then delete user
        userRepository.deleteById(id);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<UserDAO> get(@PathVariable UUID id) {
        return userRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/sprint/{sprintId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public List<UserDAO> getAll(@PathVariable UUID sprintId) {
        return userRepository.findBySprintId(sprintId);
    }

    /**
     * Lists the people who can work on a product.
     *
     * @param productId the product
     * @return everybody with access, directly or through a group
     */
    @GetMapping("/product/{productId}")
    @PreAuthorize("@aclSecurityService.hasProductAccess(#productId) or hasRole('ADMIN')")
    public List<UserDAO> getAllOfProduct(@PathVariable UUID productId) {
        return userRepository.findAll().stream().filter(user -> productAclService.hasUserAccess(productId, user.getId())).toList();
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public List<UserDAO> getAll() {
        return userRepository.findAll();
    }

    @GetMapping("/{id}/avatar")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<AvatarWrapper> getAvatar(@PathVariable UUID id) {
        return userAvatarRepository.findByUserId(id)
                .map(avatar -> {
                    if (avatar.getLightAvatarImage() == null || avatar.getLightAvatarImage().length == 0) {
                        return ResponseEntity.status(HttpStatus.NOT_FOUND).body((AvatarWrapper) null);
                    }
                    return ResponseEntity.ok(new AvatarWrapper(avatar.getLightAvatarImage()));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(null));
    }

    /**
     * Return the dark-mode avatar for the given user.
     * Falls back to the light avatar when no dark variant has been stored yet.
     *
     * @param id The user ID
     * @return The dark avatar image, or the light avatar as fallback, or 404 if no avatar exists
     */
    @GetMapping("/{id}/dark-avatar")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<AvatarWrapper> getDarkAvatar(@PathVariable UUID id) {
        return userAvatarRepository.findByUserId(id)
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
     * Returns image variants and their theme-independent generation inputs.
     *
     * @param id the user ID
     * @return the stored images and editable metadata
     */
    @GetMapping("/{id}/avatar/full")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<AvatarUpdateRequest> getAvatarFull(@PathVariable UUID id) {
        AvatarUpdateRequest response = new AvatarUpdateRequest();

        // Get avatar images (light + dark)
        userAvatarRepository.findByUserId(id)
                .ifPresent(avatar -> {
                    response.setLightAvatarImage(avatar.getLightAvatarImage());
                    response.setDarkAvatarImage(avatar.getDarkAvatarImage());
                });

        // Get generation data (originals + prompt)
        userAvatarGenerationDataRepository.findByUserId(id)
                .ifPresent(genData -> {
                    response.setLightAvatarImageOriginal(genData.getLightAvatarImageOriginal());
                    response.setDarkAvatarImageOriginal(genData.getDarkAvatarImageOriginal());
                    response.setAvatarPrompt(genData.getAvatarPrompt());
                    response.setNegativePrompt(genData.getNegativePrompt());
                });

        return ResponseEntity.ok(response);
    }

    @GetMapping("/email/{email}")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<UserDAO> getByEmail(@PathVariable String email) {
        return userRepository.findByEmail(email)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/name/{name}")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<UserDAO> getByName(@PathVariable String name) {
        return userRepository.findByName(name)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Get roles for a specific user
     *
     * @param id the user ID
     * @return list of roles
     */
    @GetMapping("/{id}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public List<String> getRoles(@PathVariable UUID id) {
        return userRoleService.getRoles(id);
    }

    @PostMapping(consumes = "application/json", produces = "application/json")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public UserDAO save(@RequestBody UserDAO user) {
        // Check name uniqueness
        if (userRepository.findByName(user.getName()).isPresent()) {
            throw new UniqueConstraintViolationException("User", "name", user.getName());
        }

        // Check email uniqueness
        if (userRepository.findByEmail(user.getEmail()).isPresent()) {
            throw new UniqueConstraintViolationException("User", "email", user.getEmail());
        }

        if (user.getColor() == null) {
            user.setColor(Theme.getPaletteColor((int) userRepository.count()));
        }

        entityManager.persist(user);

        // Automatically add user to "All" group
        userGroupRepository.findByName(DefaultEntitiesInitializer.ALL_USERS_GROUP_NAME)
                .ifPresent(allGroup -> {
                    allGroup.addMember(user.getId());
                    userGroupRepository.save(allGroup);
                    log.info("Added user {} to 'All' group", user.getName());
                });

        return user;
    }

    /**
     * Search for users by partial name, ignoring case sensitivity.
     *
     * @param partialName The partial name to search for
     * @return A list of users whose names contain the specified partial name (case-insensitive)
     */
    @GetMapping("/search/{partialName}")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public List<UserDAO> searchByNameContaining(@PathVariable String partialName) {
        return userRepository.findByNameContainingIgnoreCase(partialName);
    }

    @PutMapping()
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public void update(@RequestBody UserDAO user) {
        // Check authorization: Users can only update their own profile, admins can update any
        if (!canUserModifyUser(user.getEmail())) {
            throw new org.springframework.security.access.AccessDeniedException("You can only modify your own profile");
        }

        // Check name uniqueness (excluding current user)
        if (userRepository.existsByNameAndIdNot(user.getName(), user.getId())) {
            throw new UniqueConstraintViolationException("User", "name", user.getName());
        }

        // Check email uniqueness (excluding current user)
        if (userRepository.existsByEmailAndIdNot(user.getEmail(), user.getId())) {
            throw new UniqueConstraintViolationException("User", "email", user.getEmail());
        }

        userRepository.save(user);
    }

    /**
     * Updates image variants and generation inputs, preserving omitted fields.
     *
     * @param id      the user ID
     * @param request images and metadata to update
     * @return success, or an error if the entity is missing or access is denied
     */
    @PutMapping("/{id}/avatar/full")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @Transactional
    public ResponseEntity<Void> updateAvatarFull(@PathVariable UUID id, @RequestBody AvatarUpdateRequest request) {
        // Verify user exists
        Optional<UserDAO> userOpt = userRepository.findById(id);
        if (userOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        // Check authorization: Users can only update their own avatar, admins can update any
        UserDAO user = userOpt.get();
        if (!canUserModifyUser(user.getEmail())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        // Update or create avatar image (light)
        if (request.getLightAvatarImage() != null && request.getLightAvatarImage().length != 0) {
            UserAvatarDAO avatar = userAvatarRepository.findByUserId(id)
                    .orElse(new UserAvatarDAO());
            avatar.setUserId(id);
            avatar.setLightAvatarImage(request.getLightAvatarImage());
            userAvatarRepository.save(avatar);
        }

        // Update or create dark avatar image; compute and persist darkAvatarHash automatically
        if (request.getDarkAvatarImage() != null && request.getDarkAvatarImage().length != 0) {
            UserAvatarDAO avatar = userAvatarRepository.findByUserId(id)
                    .orElse(new UserAvatarDAO());
            avatar.setUserId(id);
            avatar.setDarkAvatarImage(request.getDarkAvatarImage());
            userAvatarRepository.save(avatar);

            user.setDarkAvatarHash(AvatarUtil.computeHash(request.getDarkAvatarImage()));
            userRepository.save(user);
        }

        // Update or create generation data (light + dark originals + prompts)
        if (request.getLightAvatarImageOriginal() != null || request.getDarkAvatarImageOriginal() != null
                || request.getAvatarPrompt() != null || request.getNegativePrompt() != null) {
            UserAvatarGenerationDataDAO genData = userAvatarGenerationDataRepository.findByUserId(id)
                    .orElse(new UserAvatarGenerationDataDAO());
            genData.setUserId(id);

            if (request.getLightAvatarImageOriginal() != null && request.getLightAvatarImageOriginal().length != 0) {
                genData.setLightAvatarImageOriginal(request.getLightAvatarImageOriginal());
            }

            if (request.getDarkAvatarImageOriginal() != null && request.getDarkAvatarImageOriginal().length != 0) {
                genData.setDarkAvatarImageOriginal(request.getDarkAvatarImageOriginal());
            }

            if (request.getAvatarPrompt() != null) {
                genData.setAvatarPrompt(request.getAvatarPrompt());
            }
            if (request.getNegativePrompt() != null) {
                genData.setNegativePrompt(request.getNegativePrompt());
            }

            userAvatarGenerationDataRepository.save(genData);
        }


        log.info("UserController.updateAvatarFull: Updated avatar for userId {}", id);
        return ResponseEntity.ok().build();
    }

    /**
     * Update roles for a specific user
     *
     * @param id    the user ID
     * @param roles list of roles to assign
     */
    @PutMapping("/{id}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> updateRoles(@PathVariable UUID id, @RequestBody List<String> roles) {
        try {
            userRoleService.assignRoles(id, roles);
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException e) {
            log.error("Invalid role update request: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
        } catch (IllegalStateException e) {
            log.error("Cannot update roles: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
    }
}
