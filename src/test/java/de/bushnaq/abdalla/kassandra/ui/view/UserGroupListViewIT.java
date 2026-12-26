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

package de.bushnaq.abdalla.kassandra.ui.view;

import de.bushnaq.abdalla.kassandra.ai.filter.java.JavaAiFilterGenerator;
import de.bushnaq.abdalla.kassandra.ai.filter.js.JavaScriptAiFilterGenerator;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.ui.component.PageFilter;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.util.UserGroupListViewTester;
import de.bushnaq.abdalla.kassandra.util.PersistingEntityGenerator;
import de.bushnaq.abdalla.kassandra.util.RandomCase;
import de.bushnaq.abdalla.kassandra.util.TestInfoUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.Authentication;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Integration test for the UserGroupListView UI component.
 * Tests CRUD (Create, Read, Update, Delete) operations for user groups in the UI.
 * <p>
 * These tests verify that:
 * - User groups can be created with appropriate details
 * - Created user groups appear correctly in the list
 * - User groups can be edited and changes are reflected in the UI
 * - User groups can be deleted from the system
 * - Cancellation of operations works as expected
 * - Members can be added and removed from groups
 * <p>
 * The tests use {@link UserGroupListViewTester} to interact with the UI elements
 * and verify the expected behavior.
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
public class UserGroupListViewIT extends AbstractKeycloakUiTestUtil {
    private       User                     admin1;
    private final String                   description    = "Test group description";
    @MockitoBean
    private       JavaAiFilterGenerator       javaGenerator;
    @MockitoBean
    private       JavaScriptAiFilterGenerator javaScriptGenerator;
    private final String                   name           = "UserGroup-Test";
    private final String                   newDescription = "Updated group description";
    private final String                   newName        = "NewUserGroup-Test";
    @Autowired
    private       HumanizedSeleniumHandler seleniumHandler;
    private       User                     user1;
    private       User                     user2;
    private       User                     user3;
    @Autowired
    private       UserGroupListViewTester  UserGroupListViewTester;

    private void init(RandomCase randomCase, TestInfo testInfo) throws Exception {
        Authentication roleAdmin = PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
        TestInfoUtil.setTestMethod(testInfo, testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(this.getClass().getName(), testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        generateProductsIfNeeded(testInfo, randomCase);
        admin1 = peg.userApi.getByEmail("christopher.paul@kassandra.org").get();
        user1  = peg.userApi.getByEmail("kristen.hubbell@kassandra.org").get();
        user2  = peg.userApi.getByEmail("claudine.fick@kassandra.org").get();
        user3  = peg.userApi.getByEmail("randy.asmus@kassandra.org").get();

        PersistingEntityGenerator.setUser(roleAdmin);
    }

    private static List<RandomCase> listRandomCases() {
        RandomCase[] randomCases = new RandomCase[]{//
                RandomCase.builder()
                        .testCaseIndex(1)
                        .now(OffsetDateTime.parse("2025-08-11T08:00:00+01:00"))
                        .startDate(LocalDate.parse("2025-08-04"))
                        .numberOfProducts(0, 0)
                        .numberOfVersions(0, 0)
                        .numberOfFeatures(0, 0)
                        .numberOfSprints(0, 0)
                        .taskDurationPerDay(0, 0).numberOfStories(0, 0)
                        .numberOfUsers(1, 4).numberOfUsersPerSprint(1, 4)
                        .numberOfTasks(0, 0).seed(13)
                        .build()//
        };
        return Arrays.stream(randomCases).toList();
    }

    @BeforeEach
    public void setupTest(TestInfo testInfo) throws Exception {
        UserGroupListViewTester.switchToUserGroupListView(testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo), "christopher.paul@kassandra.org", "password");
    }

    /**
     * Tests the behavior when creating a user group but canceling the operation.
     * <p>
     * Verifies that when a user clicks the create user group button, enters a name, and then
     * cancels the operation, no user group is created in the list.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testCreateCancel() throws Exception {
        UserGroupListViewTester.createUserGroupCancel(name, description);
        UserGroupListViewTester.verifyFormIsReset();
    }

    /**
     * Tests the behavior when successfully creating a user group.
     * <p>
     * Verifies that when a user clicks the create user group button, enters all user group fields,
     * and confirms the creation, the user group appears in the list.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testCreateConfirm() throws Exception {
        UserGroupListViewTester.createUserGroupConfirm(name, description);
        UserGroupListViewTester.verifyUserGroupDialogFields(name, description);
    }

    /**
     * Tests creating a user group with members.
     * <p>
     * Creates a group and adds members to it during creation.
     * Verifies that the group appears with the correct member count.
     *
     * @throws Exception if any error occurs during the test
     */
    @ParameterizedTest
    @MethodSource("listRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testCreateWithMembers(RandomCase randomCase, TestInfo testInfo) throws Exception {
        init(randomCase, testInfo);
        UserGroupListViewTester.createUserGroupWithMembers(name, description, user1.getName(), user2.getName());
        UserGroupListViewTester.verifyUserGroupHasMembers(name, 3);
    }

    /**
     * Tests the behavior when attempting to delete a user group but canceling the operation.
     * <p>
     * Creates a user group, then attempts to delete it but cancels the confirmation dialog.
     * Verifies that the user group remains in the list.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testDeleteCancel() throws Exception {
        UserGroupListViewTester.createUserGroupConfirm(name, description);
        UserGroupListViewTester.deleteUserGroupCancel(name);
    }

    /**
     * Tests the behavior when successfully deleting a user group.
     * <p>
     * Creates a user group, then deletes it by confirming the deletion in the confirmation dialog.
     * Verifies that the user group is removed from the list.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testDeleteConfirm() throws Exception {
        UserGroupListViewTester.createUserGroupConfirm(name, description);
        UserGroupListViewTester.deleteUserGroupConfirm(name);
    }

    /**
     * Tests validation for duplicate user group names.
     * <p>
     * Creates a user group, then attempts to create another group with the same name.
     * Verifies that an error message is displayed.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testDuplicateNameValidation() throws Exception {
        UserGroupListViewTester.createUserGroupConfirm(name, description);
        UserGroupListViewTester.verifyDuplicateNameError(name);
    }

    /**
     * Tests the behavior when attempting to edit a user group but canceling the operation.
     * <p>
     * Creates a user group, attempts to edit its fields (name and description),
     * but cancels the edit dialog.
     * Verifies that the original user group details remain unchanged and the new values are not applied.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testEditCancel() throws Exception {
        UserGroupListViewTester.createUserGroupConfirm(name, description);
        UserGroupListViewTester.editUserGroupCancel(name, newName, description, newDescription);
        UserGroupListViewTester.verifyUserGroupDialogFields(name, description);
    }

    /**
     * Tests the behavior when successfully editing a user group.
     * <p>
     * Creates a user group, edits all user group fields, and confirms the edit.
     * Verifies that the user group with the new name appears in the list and the old name is removed.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testEditConfirm() throws Exception {
        UserGroupListViewTester.createUserGroupConfirm(name, description);
        UserGroupListViewTester.editUserGroupConfirm(name, newName, newDescription);
        UserGroupListViewTester.verifyUserGroupDialogFields(newName, newDescription);
    }

    /**
     * Tests adding and removing members from a user group.
     * <p>
     * Creates a group with initial members, then edits to add more members,
     * verifies the member count updates correctly.
     *
     * @throws Exception if any error occurs during the test
     */
    @ParameterizedTest
    @MethodSource("listRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testEditMembers(RandomCase randomCase, TestInfo testInfo) throws Exception {
        init(randomCase, testInfo);
        UserGroupListViewTester.createUserGroupWithMembers(name, description, user1.getName());
        UserGroupListViewTester.verifyUserGroupHasMembers(name, 1);

        UserGroupListViewTester.editUserGroupAddMembers(name, user2.getName(), user3.getName());
        UserGroupListViewTester.verifyUserGroupHasMembers(name, 3);
    }

    /**
     * Tests validation for empty user group name.
     * <p>
     * Attempts to create a user group with an empty name.
     * Verifies that validation prevents submission.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testEmptyNameValidation() throws Exception {
        UserGroupListViewTester.verifyEmptyNameValidation();
    }

    /**
     * Tests the global filter functionality.
     * <p>
     * Creates multiple user groups and tests filtering by name.
     * Verifies that only matching groups are displayed, and that the AI is only asked after a click on its button.
     *
     * @throws Exception if any error occurs during the test
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testFilterGroups() throws Exception {
        UserGroupListViewTester.createUserGroupConfirm("Developers", "Development team");
        UserGroupListViewTester.createUserGroupConfirm("Testers", "QA team");
        when(javaScriptGenerator.generateFilter(eq("Dev"), eq("UserGroup"), any(), any()))
                .thenReturn("return entity.getName().includes('Dev');");
        when(javaGenerator.generatePredicate(anyString(), anyString(), any())).thenReturn(group -> true);
        UserGroupListViewTester.filterGroups("Dev");
        UserGroupListViewTester.verifyFilteredResults(PageFilter.TEXT_PARAMETER, "\"Dev\"", "Developers", "Testers");
        verify(javaScriptGenerator, never()).generateFilter(anyString(), anyString(), any(), any());

        UserGroupListViewTester.filterGroupsWithAi();
        UserGroupListViewTester.verifyFilteredResults(PageFilter.AI_PARAMETER, "Dev", "Developers", "Testers");
        verify(javaScriptGenerator, times(1)).generateFilter(anyString(), anyString(), any(), any());
        verify(javaGenerator, never()).generatePredicate(anyString(), anyString(), any());
    }
}
