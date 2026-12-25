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

package de.bushnaq.abdalla.kassandra.rest.api;

import de.bushnaq.abdalla.kassandra.ai.mcp.api.product.ProductTools;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.sprint.SprintTools;
import de.bushnaq.abdalla.kassandra.ai.mcp.api.user.UserTools;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.util.AbstractTestUtil;
import de.bushnaq.abdalla.kassandra.util.PersistingEntityGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.web.server.ServerErrorException;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.fail;
import static org.junit.jupiter.api.Assertions.*;

@Tag("UnitTest")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
public class SprintApiTest extends AbstractTestUtil {
    private static final UUID                      FAKE_ID     = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String                    SECOND_NAME = "SECOND_NAME";
    @Autowired
    protected            PersistingEntityGenerator peg;
    @Autowired
    private ProductTools productTools;
    @Autowired
    private SprintTools sprintTools;
    @Autowired
    private UserTools   userTools;

    @Test
    public void anonymousSecurity() {
        {
            PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
            peg.addRandomProducts(1);
            SecurityContextHolder.clearContext();
        }

        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> {
            List<Sprint> allSprints = peg.sprintApi.getAll();
        });

        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> {
            Sprint sprint = peg.sprintApi.getById(peg.getSprints().getFirst().getId());
        });

        {
            Sprint sprint = peg.getSprints().getFirst();
            String name   = sprint.getName();
            try {
                sprint.setName(SECOND_NAME);
                peg.updateSprint(sprint);
                fail("should not be able to update");
            } catch (AuthenticationCredentialsNotFoundException e) {
                //restore fields to match db for later tests in @AfterEach
                sprint.setName(name);
            }
        }

        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> {
            peg.removeSprint(peg.getSprints().getFirst().getId());
        });
    }

    @BeforeEach
    protected void beforeEach(TestInfo testInfo) {
        super.beforeEach(testInfo);
        peg.init();
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void create() throws Exception {
        peg.addRandomProducts(1);
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void simulationToolLoadsAndExplainsAnAuthorizedSprint() {
        peg.addRandomProducts(1);
        Sprint sprint = peg.getSprints().getFirst();
        String evidence = sprintTools.explainSprintSimulation(sprint.getId());
        assertTrue(evidence.contains(sprint.getName()));
        assertTrue(evidence.contains("Sick-leave simulation:"));
        assertTrue(evidence.contains("Cascading Delays: isolated-sprint simulation"));

        PersistingEntityGenerator.setUser("user", "ROLE_USER");
        assertThrows(AccessDeniedException.class, () -> sprintTools.explainSprintSimulation(sprint.getId()));
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void agentToolsStoreDefaultAvatars() {
        peg.addRandomProducts(1);

        UUID productId = productTools.createProduct("Agent Product", null).getProductId();
        assertNotNull(peg.productApi.getAvatarImage(productId).getAvatar());
        UUID sprintId = sprintTools.createSprint("Agent Sprint", peg.getFeatures().getFirst().getId()).getSprintId();
        assertNotNull(peg.sprintApi.getAvatarImage(sprintId).getAvatar());
        assertNotNull(peg.sprintApi.getDarkAvatarImage(sprintId).getAvatar());
        UUID userId = userTools.createUser("Agent User", "agent.user@kassandra.org", null, null, null, null).getUserId();
        assertNotNull(peg.userApi.getAvatarImage(userId).getAvatar());
        assertNotNull(peg.userApi.getDarkAvatarImage(userId).getAvatar());
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void createDuplicateNameFails() throws Exception {
        // Create product, version, and feature first
        peg.addRandomProducts(1);

        // Create first sprint
        Sprint sprint1 = peg.addSprint(peg.getFeatures().get(0), "Sprint1");

        try {
            // Try to create a second sprint with the same name
            Sprint sprint2 = peg.addSprint(peg.getFeatures().get(0), "Sprint1");
            fail("Should not be able to create a sprint with duplicate name");
        } catch (Exception e) {
            // Expected exception for duplicate name
            assertTrue(e.getMessage().contains("CONFLICT") || e.getMessage().contains("already exists"));
        }
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void delete() throws Exception {
        // Create products with sprints
        peg.addRandomProducts(2);
        // Delete the first sprint
        peg.removeSprint(peg.getSprints().get(1).getId());
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void deleteUsingFakeId() throws Exception {
        peg.addRandomProducts(2);
        try {
            peg.removeSprint(FAKE_ID);
        } catch (ServerErrorException e) {
            // Expected exception
        }
    }

    @Test
    public void getAll() throws Exception {
        {
            PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
            peg.addRandomProducts(3);
            List<Sprint> allSprints = peg.sprintApi.getAll();
            assertEquals(1 + 3, allSprints.size());// including the "Default" Sprint
        }
        {
            PersistingEntityGenerator.setUser("user", "ROLE_USER");
            List<Sprint> allSprints = peg.sprintApi.getAll();
            assertEquals(0, allSprints.size());
        }
    }

    @Test
    @WithMockUser(roles = "USER")
    public void getAllEmpty() throws Exception {
        List<Sprint> allSprints = peg.sprintApi.getAll();
        assertEquals(0, allSprints.size());
    }

    @Test
    public void getByFakeId() throws Exception {
        PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
        peg.addRandomProducts(1);
        try {
            peg.sprintApi.getById(FAKE_ID);
            fail("Sprint should not exist");
        } catch (ServerErrorException e) {
            // Expected exception
        }
    }

    @Test
    public void getById() throws Exception {
        PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
        peg.addRandomProducts(1);
        Sprint sprint = peg.sprintApi.getById(peg.getSprints().stream().sorted(Comparator.comparing(Sprint::getName)).toList().getFirst().getId());
        assertSprintEquals(peg.getSprints().getFirst(), sprint, true);
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void update() throws Exception {
        peg.addRandomProducts(2);
        Sprint sprint = peg.getSprints().get(1);
        sprint.setName(SECOND_NAME);
        peg.updateSprint(sprint);
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void updateToDuplicateNameFails() throws Exception {
        // Create product, version, and feature first
        peg.addRandomProducts(1);

        // Create two sprints
        Sprint sprint1 = peg.addSprint(peg.getFeatures().stream().sorted(Comparator.comparing(Feature::getName)).toList().get(0), "Sprint1");
        Sprint sprint2 = peg.addSprint(peg.getFeatures().stream().sorted(Comparator.comparing(Feature::getName)).toList().get(0), "Sprint2");

        // Try to update sprint2 to have the same name as sprint1
        String originalName = sprint2.getName();
        sprint2.setName(sprint1.getName());

        try {
            peg.updateSprint(sprint2);
            fail("Should not be able to update a sprint to have a duplicate name");
        } catch (Exception e) {
            // Expected exception for duplicate name
            assertTrue(e.getMessage().contains("CONFLICT") || e.getMessage().contains("already exists"));
        }

        // Restore original name for cleanup
        sprint2.setName(originalName);
    }

    @Test
    public void userSecurity() {
        {
            PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
            peg.addRandomProducts(1);
            PersistingEntityGenerator.setUser("user", "ROLE_USER");
        }

        // User without ACL cannot access products
        assertThrows(AccessDeniedException.class, () -> {
            // Regular users should be able to view sprints
            List<Sprint> allSprints = peg.sprintApi.getAll();
            Sprint       sprint     = peg.sprintApi.getById(peg.getSprints().getFirst().getId());
        });

        // But not modify them
        {
            Sprint sprintToModify = peg.getSprints().getFirst();
            String originalName   = sprintToModify.getName();
            try {
                sprintToModify.setName(SECOND_NAME);
                peg.updateSprint(sprintToModify);
                fail("Should not be able to update sprint");
            } catch (AccessDeniedException e) {
                // Expected exception
                // Restore original name to prevent test failures
                sprintToModify.setName(originalName);
            }
        }

        assertThrows(AccessDeniedException.class, () -> {
            peg.removeSprint(peg.getSprints().getFirst().getId());
        });
    }
}
