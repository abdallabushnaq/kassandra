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

package de.bushnaq.abdalla.kassandra.ui.view;

import org.openqa.selenium.By;
import org.openqa.selenium.support.ui.ExpectedConditions;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.ai.filter.dto.sprint.SprintFilterDto;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.PageFilter;
import de.bushnaq.abdalla.kassandra.ui.component.SearchDialog;
import de.bushnaq.abdalla.kassandra.ui.component.FilterBar;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.ui.util.ChartIds;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Integration test for the SprintListView UI component.
 * Tests create, edit, and delete operations for sprints in the UI.
 * <p>
 * These tests use {@link SprintListViewTester} to interact with the UI elements
 * and verify the expected behavior. Each test requires a product, version, and project
 * to be created first, as sprints exist within the context of a project.
 */
@Tag("IntegrationUiTest")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {
                "server.port=${test.server.port:0}",
                "spring.security.basic.enabled=false"// Disable basic authentication for these tests
        }
)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
public class SprintListViewIT extends AbstractKeycloakUiTestUtil {
    @Autowired
    AboutViewTester aboutViewTester;
    @MockitoBean
    private       AiFilterService          aiFilterService;
    @Autowired
    private       FeatureListViewTester    featureListViewTester;
    private final String                   newSprintName = "NewSprint-3";
    @Autowired
    private       ProductListViewTester    productListViewTester;
    private final String                   productName   = "Feature-3";
    private final String                   projectName   = "Feature-3";
    @Autowired
    private       HumanizedSeleniumHandler seleniumHandler;
    @Autowired
    private       SprintListViewTester     SprintListViewTester;
    private final String                   sprintName    = "Sprint-3";
    @Autowired
    private       VersionListViewTester    versionListViewTester;
    private final String                   versionName   = "Version-3";

    /**
     * Setup method that runs before each test.
     * <p>
     * Creates a product, selects it, then creates a version, selects it, and finally
     * creates a project and selects it. This establishes the required hierarchy for testing
     * sprint operations, as sprints exist within projects, which exist within versions,
     * which exist within products.
     *
     * @throws Exception if any error occurs during setup
     */
    @BeforeEach
    public void createPrerequisites(TestInfo testInfo) throws Exception {
        // Navigate to the product list and create a product
        aboutViewTester.login(
                "christopher.paul@kassandra.org",
                "password",
                null,
                testInfo.getTestClass().get().getSimpleName(),
                generateTestCaseName(testInfo)
        );
//        seleniumHandler.startRecording(testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));
        productListViewTester.switchToProductListView();
        productListViewTester.createProductConfirm(productName);
        productListViewTester.selectProduct(productName);

        // Create a version
        versionListViewTester.createVersionConfirm(versionName);
        versionListViewTester.selectVersion(versionName);

        // Create a project
        featureListViewTester.createFeatureConfirm(projectName);
        featureListViewTester.selectFeature(projectName);
        seleniumHandler.waitForChartRendered(ChartIds.SPRINTS_OVERVIEW_CHART);
    }

    /**
     * Tests the behavior when creating a sprint but canceling the operation.
     * <p>
     * Verifies that when a user clicks the create sprint button, enters a name, and then
     * cancels the operation, no sprint is created in the list.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testCreateCancel() throws Exception {
        SprintListViewTester.createSprintCancel(sprintName);
    }

    /**
     * Tests the behavior when successfully creating a sprint.
     * <p>
     * Verifies that when a user clicks the create sprint button, enters a name, and confirms
     * the creation, the sprint appears in the list.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testCreateConfirm() throws Exception {
        SprintListViewTester.createSprintConfirm(sprintName);
    }

    /**
     * Tests the behavior when attempting to create a sprint with a name that already exists.
     * <p>
     * Creates a sprint, then tries to create another sprint with the same name.
     * Verifies that the system displays an error and prevents the creation of the duplicate sprint.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testCreateDuplicateNameFails() throws Exception {
        // First, create a sprint
        SprintListViewTester.createSprintConfirm(sprintName);
        // Then try to create another sprint with the same name
        SprintListViewTester.createSprintWithDuplicateName(sprintName);
    }

    /**
     * Tests the behavior when attempting to delete a sprint but canceling the operation.
     * <p>
     * Creates a sprint, then attempts to delete it but cancels the confirmation dialog.
     * Verifies that the sprint remains in the list.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testDeleteCancel() throws Exception {
        SprintListViewTester.createSprintConfirm(sprintName);
        SprintListViewTester.deleteSprintCancel(sprintName);
    }

    /**
     * Tests the behavior when successfully deleting a sprint.
     * <p>
     * Creates a sprint, then deletes it by confirming the deletion in the confirmation dialog.
     * Verifies that the sprint is removed from the list.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testDeleteConfirm() throws Exception {
        SprintListViewTester.createSprintConfirm(sprintName);
        SprintListViewTester.deleteSprintConfirm(sprintName);
    }

    /**
     * Tests the behavior when attempting to edit a sprint but canceling the operation.
     * <p>
     * Creates a sprint, attempts to edit its name, but cancels the edit dialog.
     * Verifies that the original name remains unchanged and the new name is not present.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testEditCancel() throws Exception {
        SprintListViewTester.createSprintConfirm(sprintName);
        SprintListViewTester.editSprintCancel(sprintName, newSprintName);
    }

    /**
     * Tests the behavior when successfully editing a sprint.
     * <p>
     * Creates a sprint, edits its name, and confirms the edit.
     * Verifies that the sprint with the new name appears in the list and the old name is removed.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testEditConfirm() throws Exception {
        SprintListViewTester.createSprintConfirm(sprintName);
        SprintListViewTester.editSprintConfirm(sprintName, newSprintName);
    }

    /**
     * Tests the behavior when attempting to edit a sprint to have a name that already exists.
     * <p>
     * Creates two sprints, then tries to update the second sprint to have the same name as the first.
     * Verifies that the system displays an error and prevents the update.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testEditDuplicateNameFails() throws Exception {
        // First, create two sprints with different names
        SprintListViewTester.createSprintConfirm(sprintName);
        SprintListViewTester.createSprintConfirm(newSprintName);

        // Then try to edit the second sprint to have the same name as the first
        SprintListViewTester.editSprintWithDuplicateName(newSprintName, sprintName);
    }

    /**
     * Tests the filter of the AI, from a link and from the search window. The AI itself is replaced by a fixed answer.
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testAiFilter() throws Exception {
        when(aiFilterService.parseQuery(anyString(), eq("Sprint"), any(), any(), any())).thenReturn("answer");
        when(aiFilterService.applyJavaScriptSearchQuery(eq("answer"), any(Object.class), any()))
                .thenAnswer(call -> ((SprintFilterDto) call.getArgument(1)).getName().equals(newSprintName));
        SprintListViewTester.createSprintConfirm(sprintName);
        SprintListViewTester.createSprintConfirm(newSprintName);
        String address = seleniumHandler.getCurrentUrl().replaceAll("\\?.*", "");
        By     label   = By.id(FilterBar.ID_LABEL_PREFIX + PageFilter.AI_PARAMETER + "-0");

        seleniumHandler.getAndCheck(address + "?ai=the+new+one");
        seleniumHandler.waitUntil(ExpectedConditions.textToBe(label, "the new one"));
        seleniumHandler.waitUntil(ExpectedConditions.textToBe(By.id(FilterBar.ID_COUNT), "1 of 3 sprints"));
        seleniumHandler.click(FilterBar.ID_CLEAR_BUTTON);
        seleniumHandler.waitUntil(ExpectedConditions.textToBe(By.id(FilterBar.ID_COUNT), "3 sprints"));

        seleniumHandler.click(MainLayout.ID_SEARCH_BUTTON);
        seleniumHandler.setTextField(SearchDialog.ID_FIELD, "sprints that are new");
        // The rows are made again shortly after the last letter. A click before that would hit a row that goes away
        seleniumHandler.waitUntil(ExpectedConditions.textToBePresentInElementLocated(By.id(SearchDialog.ID_ROW_AI), "sprints that are new"));
        seleniumHandler.click(SearchDialog.ID_ROW_AI);
        seleniumHandler.waitUntil(ExpectedConditions.textToBe(label, "sprints that are new"));
        seleniumHandler.waitUntil(ExpectedConditions.textToBe(By.id(FilterBar.ID_COUNT), "1 of 3 sprints"));
        seleniumHandler.waitUntil(ExpectedConditions.urlContains("ai=sprints"));
    }

    /**
     * Tests the filters of the list: the feature from the address, a text without AI, and a link with both.
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testFilter() throws Exception {
        SprintListViewTester.createSprintConfirm(sprintName);
        SprintListViewTester.createSprintConfirm(newSprintName);
        By first  = By.id(SprintListView.SPRINT_GRID_NAME_PREFIX + sprintName);
        By second = By.id(SprintListView.SPRINT_GRID_NAME_PREFIX + newSprintName);
        // The backlog belongs to another feature
        seleniumHandler.waitUntil(ExpectedConditions.textToBe(By.id(FilterBar.ID_COUNT), "2 of 3 sprints"));

        seleniumHandler.click(FilterBar.ID_ADD_BUTTON);
        seleniumHandler.setTextField(FilterBar.ID_TEXT, "newsprint");
        seleniumHandler.waitUntil(ExpectedConditions.textToBe(By.id(FilterBar.ID_COUNT), "1 of 3 sprints"));
        seleniumHandler.waitUntil(ExpectedConditions.invisibilityOfElementLocated(first));
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(second));

        seleniumHandler.getAndCheck(seleniumHandler.getCurrentUrl());
        seleniumHandler.waitUntil(ExpectedConditions.textToBe(By.id(FilterBar.ID_COUNT), "1 of 3 sprints"));
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(second));
        seleniumHandler.click(FilterBar.ID_CLEAR_BUTTON);
        seleniumHandler.waitUntil(ExpectedConditions.textToBe(By.id(FilterBar.ID_COUNT), "3 sprints"));
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(first));
    }
}
