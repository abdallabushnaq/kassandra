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
import de.bushnaq.abdalla.kassandra.ui.component.FilterBar;
import de.bushnaq.abdalla.kassandra.ui.dialog.UserDialog;
import de.bushnaq.abdalla.kassandra.ui.component.SideMenu;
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
        video.setVersion(4);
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
        paul.narrateAsync(NORMAL, "Hi everyone, Christopher Paul here from kassandra.org. In this video, we add a new colleague to Kassandra, so that they can sign in and work on tasks.");
        seleniumHandler.hideOverlay();
        aboutViewTester.login("christopher.paul@kassandra.org", "password", "../kassandra.wiki/screenshots/login-view.png", testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));

        //---------------------------------------------------------------------------------------
        // Navigate to Users Page
        //---------------------------------------------------------------------------------------

        seleniumHandler.setHighlightEnabled(true);//highlight elements starting now
        paul.narrateAsync(NORMAL, "I open People in the menu on the left. Only administrators can add and change people here.");
        seleniumHandler.click(SideMenu.ID_SECTION_PREFIX + "people");
        seleniumHandler.waitForElementToBeClickable(UserListView.USER_LIST_PAGE_TITLE);

        //---------------------------------------------------------------------------------------
        // Explain User List Page Purpose
        //---------------------------------------------------------------------------------------

        seleniumHandler.highlight(UserListView.USER_LIST_PAGE_TITLE);
        paul.narrate(NORMAL, "This list shows everybody who can use Kassandra.");

        //---------------------------------------------------------------------------------------
        // Explain Grid Columns
        //---------------------------------------------------------------------------------------

        seleniumHandler.highlight(UserListView.USER_GRID);
        paul.narrate(NORMAL, "For each person, you see the email address, the location and the work week.");

        //---------------------------------------------------------------------------------------
        // Explain Employment Dates
        //---------------------------------------------------------------------------------------

        //---------------------------------------------------------------------------------------
        // Create New User - Scenario Introduction
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "We have a new developer, Sarah Johnson. Let us add her.");
        final String userName = "Sarah Johnson";
        final String userEmail = "sarah.johnson@kassandra.org";
        final LocalDate firstWorkingDay = LocalDate.of(2025, 7, 1);
        assertTrue(userRepository.findByEmail(userEmail).isEmpty(), "Sarah should not exist before the test creates her");

        //---------------------------------------------------------------------------------------
        // Open Create User Dialog
        //---------------------------------------------------------------------------------------

        paul.narrateAsync(NORMAL, "I select Create.");
        seleniumHandler.click(UserListView.CREATE_USER_BUTTON);

        //---------------------------------------------------------------------------------------
        // Fill User Name
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "First, her full name.");
        seleniumHandler.setTextField(UserDialog.USER_NAME_FIELD, userName);
        assertEquals(userName, seleniumHandler.getTextField(UserDialog.USER_NAME_FIELD), "Name field should contain Sarah's name");

        //---------------------------------------------------------------------------------------
        // Fill User Email
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "Next, her email address. It is the most important field, because Sarah signs in with it. It must be the same address as in the account of your organization.");
        seleniumHandler.setTextField(UserDialog.USER_EMAIL_FIELD, userEmail);
        assertEquals(userEmail, seleniumHandler.getTextField(UserDialog.USER_EMAIL_FIELD), "Email field should contain Sarah's email");

        //---------------------------------------------------------------------------------------
        // Set First Working Day
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "From the first working day, Kassandra can plan tasks for her. Sarah starts on July first, twenty twenty-five.");
        seleniumHandler.setDatePickerValue(UserDialog.USER_FIRST_WORKING_DAY_PICKER, firstWorkingDay);
        assertEquals(firstWorkingDay, seleniumHandler.getDatePickerValue(UserDialog.USER_FIRST_WORKING_DAY_PICKER),
                "First working day should match the date entered");

        //---------------------------------------------------------------------------------------
        // Explain Last Working Day
        //---------------------------------------------------------------------------------------

        seleniumHandler.highlight(UserDialog.USER_LAST_WORKING_DAY_PICKER);
        paul.narrate(NORMAL, "The last working day stays empty until somebody leaves the company.");
        assertNull(seleniumHandler.getDatePickerValue(UserDialog.USER_LAST_WORKING_DAY_PICKER), "Last working day should remain empty");


        paul.narrate(NORMAL, "Then we choose where she works. The location decides which holidays Sarah has.").pause();
        paul.narrate(NORMAL, "Sarah works in California, in the United States.");
        seleniumHandler.setComboBoxValue(UserDialog.USER_LOCATION_COUNTRY_COMBO, country);
        assertEquals(country, seleniumHandler.getComboBoxValue(UserDialog.USER_LOCATION_COUNTRY_COMBO), "Country should be set to the United States");
        seleniumHandler.setComboBoxValue(UserDialog.USER_LOCATION_STATE_COMBO, state);
        assertEquals(state, seleniumHandler.getComboBoxValue(UserDialog.USER_LOCATION_STATE_COMBO), "State should be set to California");
        paul.narrate(NORMAL, "The work week says on which days she works, and how many hours.");
        seleniumHandler.setComboBoxValue(UserDialog.USER_WORK_WEEK_COMBO, workWeek);
        assertEquals(workWeek, seleniumHandler.getComboBoxValue(UserDialog.USER_WORK_WEEK_COMBO), "Work week should match the selected schedule");


        //---------------------------------------------------------------------------------------
        // Save User
        //---------------------------------------------------------------------------------------

        paul.narrateAsync(NORMAL, "Now I save.");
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
        paul.narrate(NORMAL, "And there is Sarah. She can sign in now, and we can give her tasks.");

        //---------------------------------------------------------------------------------------
        // Explain Edit/Delete Capabilities
        //---------------------------------------------------------------------------------------

        seleniumHandler.highlight(UserListView.USER_GRID_MENU_BUTTON_PREFIX + userName);
        paul.narrate(NORMAL, "The menu at the end of the row changes or deletes a person. Be careful with deleting, if the person already worked on tasks.");

        //---------------------------------------------------------------------------------------
        // Explain Row Counter
        //---------------------------------------------------------------------------------------

        long userCount = userRepository.count();
        assertEquals(userCount + " people",
                seleniumHandler.findElement(By.id(FilterBar.ID_COUNT)).getText(),
                "Row counter should show every user currently in the system");
        seleniumHandler.highlight(FilterBar.ID_COUNT);
        paul.narrate(NORMAL, "At the top, you see how many people there are.");

        //---------------------------------------------------------------------------------------
        // Explain Global Filter
        //---------------------------------------------------------------------------------------

        seleniumHandler.highlight(FilterBar.ID_ADD_BUTTON);
        paul.narrate(NORMAL, "With many people, the filter helps you to find somebody, for example by name, country or work week.");

        //---------------------------------------------------------------------------------------
        // Closing
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "That is all. Add new colleagues before their first day, and check the email address twice. Thanks for watching!");

        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.COPYLEFT_SUBTITLE);
        seleniumHandler.waitUntilBrowserClosed(5000);
    }

}
