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

package de.bushnaq.abdalla.kassandra.ui.introduction;

import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.ai.tts.narrator.Narrator;
import de.bushnaq.abdalla.kassandra.ai.tts.narrator.NarratorAttribute;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.ui.dialog.UserDialog;
import de.bushnaq.abdalla.kassandra.ui.introduction.util.InstructionVideo;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.UserListView;
import de.bushnaq.abdalla.kassandra.ui.view.util.AboutViewTester;
import de.bushnaq.abdalla.kassandra.ui.view.util.ProductListViewTester;
import de.bushnaq.abdalla.kassandra.ui.view.util.UserListViewTester;
import de.bushnaq.abdalla.kassandra.util.RandomCase;
import de.bushnaq.abdalla.kassandra.util.TestInfoUtil;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.openqa.selenium.By;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("IntroductionVideo")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {
                "server.port=${test.server.port:0}",
                // Disable basic authentication for these tests
                "spring.security.basic.enabled=false"
        }
)
@AutoConfigureMockMvc
@AutoConfigureTestRestTemplate
public class V02ManagingUsersIntroductionVideoIT extends AbstractIntroductionVideo {
    public static final NarratorAttribute INTENSE = new NarratorAttribute().withExaggeration(.7f).withCfgWeight(.3f).withTemperature(1f)/*.withVoice("chatterbox")*/;
    public static final NarratorAttribute NORMAL  = new NarratorAttribute().withExaggeration(.5f).withCfgWeight(.5f).withTemperature(1f)/*.withVoice("chatterbox")*/;
    @Autowired
    AboutViewTester aboutViewTester;
    private final String                   country  = "United States (US)";  // United States
    @Autowired
    private       ProductListViewTester    productListViewTester;
    @Autowired
    private       HumanizedSeleniumHandler seleniumHandler;
    private final String                   state    = "California (ca)";  // California
    @Autowired
    private       UserListViewTester       userListViewTester;
    private final String                   workWeek = DefaultEntitiesInitializer.WORK_WEEK_5X8;

    @BeforeAll
    static void beforeAll() {
        video.setVersion(3);
        video.setTitle("02 Managing Users in Kassandra");
        video.setDescription("Today we're going to learn about User Management in Kassandra. As an administrator, the Users page is where you add team members to the system so they can access Kassandra and be assigned to projects.");
    }

    @ParameterizedTest
    @MethodSource("de.bushnaq.abdalla.kassandra.ui.RandomCases#emptyRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void createVideo(RandomCase randomCase, TestInfo testInfo) throws Exception {
        seleniumHandler.setWindowSize(InstructionVideo.VIDEO_WIDTH, InstructionVideo.VIDEO_HEIGHT);

        TestInfoUtil.setTestMethod(testInfo, testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(this.getClass().getName(), testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
        generateProductsIfNeeded(testInfo, randomCase);
        Narrator paul = createIntroductionNarrator("tts/" + testInfo.getTestClass().get().getSimpleName());
        HumanizedSeleniumHandler.setHumanize(true);
        //seleniumHandler.getAndCheck("http://localhost:" + "8080" + "/ui/" + LoginView.ROUTE);
        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.VIDEO_SUBTITLE);
        startRecording();
        seleniumHandler.wait(3000);
        paul.narrateAsync(NORMAL, "Hi everyone, Christopher Paul here from kassandra.org. Today we're going to learn about User Management in Kassandra. As an administrator, the Users page is where you add team members to the system so they can access Kassandra and be assigned to projects.");
        seleniumHandler.hideOverlay();
        aboutViewTester.login("christopher.paul@kassandra.org", "password", "../kassandra.wiki/screenshots/login-view.png", testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));

        //---------------------------------------------------------------------------------------
        // Navigate to Users Page
        //---------------------------------------------------------------------------------------

        seleniumHandler.setHighlightEnabled(true);//highlight elements starting now
        paul.narrateAsync(NORMAL, "Lets open the user menu and switch to the Users page. This menu item is only visible to administrators.");
        userListViewTester.switchToUserListView(testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo), "christopher.paul@kassandra.org", "password");

        //---------------------------------------------------------------------------------------
        // Explain User List Page Purpose
        //---------------------------------------------------------------------------------------

        seleniumHandler.highlight(UserListView.USER_LIST_PAGE_TITLE);
        paul.narrate(NORMAL, "This is the Users page. Here you can see all team members who have access to Kassandra.");

        //---------------------------------------------------------------------------------------
        // Explain Grid Columns
        //---------------------------------------------------------------------------------------

        seleniumHandler.highlight(UserListView.USER_GRID);
        paul.narrate(NORMAL, "The grid shows use information.");

        //---------------------------------------------------------------------------------------
        // Explain Employment Dates
        //---------------------------------------------------------------------------------------

        //---------------------------------------------------------------------------------------
        // Create New User - Scenario Introduction
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "Let me show you how to add a new team member. We just hired a new developer named Sarah Johnson who needs access to Kassandra.");
        final String userName = "Sarah Johnson";
        final String userEmail = "sarah.johnson@kassandra.org";
        final LocalDate firstWorkingDay = LocalDate.of(2025, 7, 1);
        assertTrue(userRepository.findByEmail(userEmail).isEmpty(), "Sarah should not exist before the test creates her");

        //---------------------------------------------------------------------------------------
        // Open Create User Dialog
        //---------------------------------------------------------------------------------------

        paul.narrateAsync(NORMAL, "Let's click the Create button to open the user dialog.");
        seleniumHandler.click(UserListView.CREATE_USER_BUTTON);

        //---------------------------------------------------------------------------------------
        // Fill User Name
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "First, we enter the user's full name. This is how they'll appear in task assignments and reports throughout Kassandra.");
        seleniumHandler.setTextField(UserDialog.USER_NAME_FIELD, userName);
        assertEquals(userName, seleniumHandler.getTextField(UserDialog.USER_NAME_FIELD), "Name field should contain Sarah's name");

        //---------------------------------------------------------------------------------------
        // Fill User Email
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "Next, their email address. This is the most important field - it's the unique identifier Sarah will use to log into Kassandra. Make sure it matches their authentication email exactly.");
        seleniumHandler.setTextField(UserDialog.USER_EMAIL_FIELD, userEmail);
        assertEquals(userEmail, seleniumHandler.getTextField(UserDialog.USER_EMAIL_FIELD), "Email field should contain Sarah's email");

        //---------------------------------------------------------------------------------------
        // Set First Working Day
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "The First Working Day is the date when Sarah will start working and can be assigned tasks. Let's set it to July first, twenty twenty-five.");
        seleniumHandler.setDatePickerValue(UserDialog.USER_FIRST_WORKING_DAY_PICKER, firstWorkingDay);
        assertEquals(firstWorkingDay, seleniumHandler.getDatePickerValue(UserDialog.USER_FIRST_WORKING_DAY_PICKER),
                "First working day should match the date entered");

        //---------------------------------------------------------------------------------------
        // Explain Last Working Day
        //---------------------------------------------------------------------------------------

        seleniumHandler.highlight(UserDialog.USER_LAST_WORKING_DAY_PICKER);
        paul.narrate(NORMAL, "The Last Working Day is optional and only used when someone leaves the company. We'll leave it empty for Sarah.");
        assertNull(seleniumHandler.getDatePickerValue(UserDialog.USER_LAST_WORKING_DAY_PICKER), "Last working day should remain empty");


        paul.narrate(NORMAL, "We also need to define Sara's location. This includes the country and state. These control the automatically populated vacation days for Sara's calendar.").pause();
        paul.narrate(NORMAL, "Our new colleague Sara's is located in California, USA.");
        seleniumHandler.setComboBoxValue(UserDialog.USER_LOCATION_COUNTRY_COMBO, country);
        assertEquals(country, seleniumHandler.getComboBoxValue(UserDialog.USER_LOCATION_COUNTRY_COMBO), "Country should be set to the United States");
        seleniumHandler.setComboBoxValue(UserDialog.USER_LOCATION_STATE_COMBO, state);
        assertEquals(state, seleniumHandler.getComboBoxValue(UserDialog.USER_LOCATION_STATE_COMBO), "State should be set to California");
        paul.narrate(NORMAL, "We also need to define her worling week. This defines a users expected working hours and weekends.");
        seleniumHandler.setComboBoxValue(UserDialog.USER_WORK_WEEK_COMBO, workWeek);
        assertEquals(workWeek, seleniumHandler.getComboBoxValue(UserDialog.USER_WORK_WEEK_COMBO), "Work week should match the selected schedule");


        //---------------------------------------------------------------------------------------
        // Save User
        //---------------------------------------------------------------------------------------

        paul.narrateAsync(NORMAL, "Now let's save to create Sarah's user account.");
        seleniumHandler.click(UserDialog.CONFIRM_BUTTON);

        //---------------------------------------------------------------------------------------
        // Verify Creation
        //---------------------------------------------------------------------------------------

        seleniumHandler.wait(1000);
        seleniumHandler.ensureIsInList(UserListView.USER_GRID_NAME_PREFIX, userName);
        var savedUser = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new AssertionError("Sarah's user record should be persisted"));
        assertAll("Saved user fields",
                () -> assertEquals(userName, savedUser.getName()),
                () -> assertEquals(userEmail, savedUser.getEmail()),
                () -> assertEquals(firstWorkingDay, savedUser.getFirstWorkingDay()),
                () -> assertNull(savedUser.getLastWorkingDay()));
        assertEquals(1, savedUser.getLocations().size(), "Sarah should have one location assignment");
        var savedLocation = savedUser.getLocations().getFirst();
        assertAll("Saved location",
                () -> assertEquals("US", savedLocation.getCountry()),
                () -> assertEquals("ca", savedLocation.getState()),
                () -> assertEquals(firstWorkingDay, savedLocation.getStart()));
        assertEquals(1, savedUser.getUserWorkWeeks().size(), "Sarah should have one work-week assignment");
        var savedWorkWeek = savedUser.getUserWorkWeeks().getFirst();
        assertAll("Saved work week",
                () -> assertEquals(workWeek, savedWorkWeek.getWorkWeek().getName()),
                () -> assertEquals(firstWorkingDay, savedWorkWeek.getStart()));

        seleniumHandler.highlight(UserListView.USER_GRID_NAME_PREFIX + userName);
        paul.narrate(NORMAL, "Perfect! Sarah Johnson now appears in our user list. She can now log into Kassandra using her email address and be assigned to project tasks.");

        //---------------------------------------------------------------------------------------
        // Explain Edit/Delete Capabilities
        //---------------------------------------------------------------------------------------

        seleniumHandler.highlight(
                UserListView.USER_GRID_EDIT_BUTTON_PREFIX + userName,
                UserListView.USER_GRID_DELETE_BUTTON_PREFIX + userName
        );
        paul.narrate(NORMAL, "You can edit any user's information using the notepad icon on the right, or remove them from the system using the trashcan icon. However, be careful when deleting users who have been assigned tasks, as this may affect your project history and reporting.");

        //---------------------------------------------------------------------------------------
        // Explain Row Counter
        //---------------------------------------------------------------------------------------

        long userCount = userRepository.count();
        assertEquals(String.format("Showing %d of %d rows", userCount, userCount),
                seleniumHandler.findElement(By.id(UserListView.USER_ROW_COUNTER)).getText(),
                "Row counter should show every user currently in the system");
        seleniumHandler.highlight(UserListView.USER_ROW_COUNTER);
        paul.narrate(NORMAL, "The counter at the top shows you how many users currently have access to the system.");

        //---------------------------------------------------------------------------------------
        // Explain Global Filter
        //---------------------------------------------------------------------------------------

        seleniumHandler.highlight(UserListView.USER_GLOBAL_FILTER);
        paul.narrate(NORMAL, "As your team grows, you can use the search filter to quickly find specific users by typing their name or email address.");

        //---------------------------------------------------------------------------------------
        // Closing
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "That's all there is to managing users in Kassandra. Remember, add new team members before they need to log in, and make sure to use their correct authentication email address. Thanks for watching!");

        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.COPYLEFT_SUBTITLE);
        seleniumHandler.waitUntilBrowserClosed(5000);
    }

}
