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
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.AvailabilityCalendarComponent;
import de.bushnaq.abdalla.kassandra.ui.dialog.AvailabilityDialog;
import de.bushnaq.abdalla.kassandra.ui.introduction.util.InstructionVideo;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.AvailabilityListView;
import de.bushnaq.abdalla.kassandra.ui.view.util.*;
import de.bushnaq.abdalla.kassandra.util.RandomCase;
import de.bushnaq.abdalla.kassandra.util.TestInfoUtil;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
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

@Tag("IntroductionVideo")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {
                "server.port=${test.server.port:0}",
                "spring.security.basic.enabled=false"// Disable basic authentication for these tests
        }
)
@AutoConfigureMockMvc
@AutoConfigureTestRestTemplate
public class V07UserAvailabilityIntroductionVideoIT extends AbstractIntroductionVideo {
    public static final NarratorAttribute INTENSE = new NarratorAttribute().withExaggeration(.7f).withCfgWeight(.3f).withTemperature(1f)/*.withVoice("chatterbox")*/;
    public static final NarratorAttribute NORMAL  = new NarratorAttribute().withExaggeration(.5f).withCfgWeight(.5f).withTemperature(1f)/*.withVoice("chatterbox")*/;
    @Autowired
    AboutViewTester aboutViewTester;
    @Autowired
    private AvailabilityListViewTester availabilityListViewTester;
    @Autowired
    private FeatureListViewTester      featureListViewTester;
    private String                     featureName;
    @Autowired
    private LocationListViewTester     locationListViewTester;
    @Autowired
    private OffDayListViewTester       offDayListViewTester;
    @Autowired
    private ProductListViewTester      productListViewTester;
    @Autowired
    private HumanizedSeleniumHandler   seleniumHandler;
    @Autowired
    private SprintListViewTester       sprintListViewTester;
    @Autowired
    private TaskListViewTester         taskListViewTester;
    @Autowired
    private UserListViewTester         userListViewTester;
    @Autowired
    private VersionListViewTester      versionListViewTester;

    @BeforeAll
    static void beforeAll() {
        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
        video.setVersion(2);
        video.setTitle("07 User Availability in Kassandra");
        video.setDescription("Today we're going to learn about User Availability management in Kassandra. User availability defines what percentage of your time you can dedicate to project work. This is essential for accurate sprint planning and capacity calculations.");
    }

    @ParameterizedTest
    @MethodSource("de.bushnaq.abdalla.kassandra.ui.RandomCases#emptyRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void createVideo(RandomCase randomCase, TestInfo testInfo) throws Exception {
        seleniumHandler.setWindowSize(InstructionVideo.VIDEO_WIDTH, InstructionVideo.VIDEO_EXTENDED_HEIGHT);

        TestInfoUtil.setTestMethod(testInfo, testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(this.getClass().getName(), testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
        generateProductsIfNeeded(testInfo, randomCase);
        Narrator paul = createIntroductionNarrator("tts/" + testInfo.getTestClass().get().getSimpleName());
        HumanizedSeleniumHandler.setHumanize(true);
//        seleniumHandler.getAndCheck("http://localhost:" + "8080" + "/ui/" + LoginView.ROUTE);
        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.VIDEO_SUBTITLE);
        startRecording();
        seleniumHandler.wait(3000);
        paul.narrateAsync(NORMAL, "Hi everyone, Christopher Paul here from kassandra.org. Today we're going to learn about User Availability management in Kassandra. User availability defines what percentage of your time you can dedicate to project work. This is essential for accurate sprint planning and capacity calculations.");
        seleniumHandler.hideOverlay();
        aboutViewTester.login("christopher.paul@kassandra.org", "password", "../kassandra.wiki/screenshots/login-view.png", testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));

        //---------------------------------------------------------------------------------------
        // Navigate to Availability Page
        //---------------------------------------------------------------------------------------

        seleniumHandler.setHighlightEnabled(true);//highlight elements starting now
        paul.narrateAsync(NORMAL, "Let's open the user menu and navigate to the User Availability page.");
        seleniumHandler.click(MainLayout.ID_USER_MENU);
        seleniumHandler.click(MainLayout.ID_USER_MENU_AVAILABILITY);

        //---------------------------------------------------------------------------------------
        // Explain Availability Page Purpose
        //---------------------------------------------------------------------------------------

        seleniumHandler.highlight(AvailabilityListView.AVAILABILITY_LIST_PAGE_TITLE);
        paul.narrate(NORMAL, "This page shows your availability history. Each availability record defines what percentage of your working time is dedicated to project tasks during a specific time period.");
        seleniumHandler.highlight(AvailabilityListView.AVAILABILITY_GRID);
        paul.narrate(NORMAL, "For example, one hundred percent means you're fully available, fifty percent means you're working half time, and values over one hundred percent represent overtime work.");

        //---------------------------------------------------------------------------------------
        // Explain Existing Records
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "I have one availability record starting from my first working day, set to fifty percent. This means Kassandra assumes I'm working half time on project work.");
        paul.narrate(NORMAL, "However, my capacity might change over time.");
        //---------------------------------------------------------------------------------------
        // Explain Calendar
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "On the right side, you can see a calendar with every day of the current year.");
        seleniumHandler.highlight(AvailabilityCalendarComponent.LEGEND_ITEM_ID_100_PERCENT, AvailabilityCalendarComponent.LEGEND_ITEM_ID_80_PERCENT, AvailabilityCalendarComponent.LEGEND_ITEM_ID_60_PERCENT, AvailabilityCalendarComponent.LEGEND_ITEM_ID_40_PERCENT, AvailabilityCalendarComponent.LEGEND_ITEM_ID_20_PERCENT, AvailabilityCalendarComponent.LEGEND_ITEM_ID_0_PERCENT);
        paul.narrate(NORMAL, "The legend at the bottom shows the different availability levels and their colors. Each day is filled from the bottom up to represent your availability percentage.");

        //---------------------------------------------------------------------------------------
        // Why Multiple Availability Records
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "Why do we need an availability history? Well, your capacity can change over time.");
        paul.narrate(NORMAL, "You might switch to part-time work, take on management responsibilities that reduce your project time, or work overtime during critical project phases.");
        paul.narrate(NORMAL, "Kassandra uses this information to accurately calculate team capacity, plan realistic sprints, and estimate project release dates.");

        //---------------------------------------------------------------------------------------
        // Create New Availability - Intro
        //---------------------------------------------------------------------------------------

        final String userEmail = "christopher.paul@kassandra.org";
        var originalUser = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new AssertionError("Christopher Paul's user record should exist"));
        assertEquals(1, originalUser.getAvailabilities().size(), "The profile should start with one availability record");
        assertEquals(0.5f, originalUser.getAvailabilities().getFirst().getAvailability(), 0.001f,
                "The initial availability should be fifty percent");
        paul.narrate(NORMAL, "Let me show you how to add a new availability record. I've been working at fifty percent project availability because I was handling third level support tasks.");
        paul.narrate(NORMAL, "Good news - those support responsibilities are being reassigned, so I can increase my availability to eighty percent starting next month.");

        //---------------------------------------------------------------------------------------
        // Create New Availability - Dialog
        //---------------------------------------------------------------------------------------

        paul.narrateAsync(NORMAL, "Click the create button.");
        seleniumHandler.click(AvailabilityListView.CREATE_AVAILABILITY_BUTTON);

        paul.narrate(NORMAL, "First, we select the start date - this is when the new availability becomes effective. Let's set it to June first, twenty twenty-five.");
        final LocalDate newAvailabilityStartDate = LocalDate.of(2025, 6, 1);
        seleniumHandler.setDatePickerValue(AvailabilityDialog.AVAILABILITY_START_DATE_FIELD, newAvailabilityStartDate);
        assertEquals(newAvailabilityStartDate, seleniumHandler.getDatePickerValue(AvailabilityDialog.AVAILABILITY_START_DATE_FIELD));

        paul.narrate(NORMAL, "Next, we enter the availability percentage. I'll enter eighty to represent eighty percent availability.");
        seleniumHandler.setTextField(AvailabilityDialog.AVAILABILITY_PERCENTAGE_FIELD, "80");
        assertEquals("80", seleniumHandler.getTextField(AvailabilityDialog.AVAILABILITY_PERCENTAGE_FIELD));

        paul.narrateAsync(NORMAL, "Now click Save to create the availability record.");
        availabilityListViewTester.closeDialog(AvailabilityDialog.CONFIRM_BUTTON);

        //---------------------------------------------------------------------------------------
        // Verify Creation & Explain Impact
        //---------------------------------------------------------------------------------------

        seleniumHandler.wait(1000);
        var savedUser = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new AssertionError("Christopher Paul's user record should remain persisted"));
        var newAvailability = savedUser.getAvailabilities().stream()
                .filter(availability -> newAvailabilityStartDate.equals(availability.getStart()))
                .toList();
        assertEquals(1, newAvailability.size(), "The new availability record should be persisted once");
        assertAll("Saved availability",
                () -> assertEquals(0.8f, newAvailability.getFirst().getAvailability(), 0.001f),
                () -> assertEquals(newAvailabilityStartDate, newAvailability.getFirst().getStart()));
        seleniumHandler.highlight(AvailabilityListView.AVAILABILITY_GRID_START_DATE_PREFIX + "2025-06-01");
        paul.narrate(NORMAL, "Perfect! The new availability record is now visible in the grid and the calendar view.");
        paul.narrate(NORMAL, "Starting June first, Kassandra will use this new availability to calculate the number of days I need to finish my estimated tasks.");
        paul.narrate(NORMAL, "For example, a task that would take me ten days at one hundred percent availability will now take twelve and a half days.");
        paul.narrate(NORMAL, "My old availability record automatically ends the day before the new one begins, ensuring accurate capacity tracking throughout the year.");

        //---------------------------------------------------------------------------------------
        // Mention Edit/Delete Capabilities
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "With the little notepad and trashcan icons, on the right side, you can edit or delete any existing availability record.");

        //---------------------------------------------------------------------------------------
        // Mention Minimum Availability Requirement
        //---------------------------------------------------------------------------------------

        seleniumHandler.highlight(AvailabilityListView.AVAILABILITY_GRID);
        paul.narrate(NORMAL, "However, you cannot delete your only availability record - Kassandra requires at least one availability record to calculate capacity properly.");

        //---------------------------------------------------------------------------------------
        // Closing
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "That's all there is to managing your availability in Kassandra. Remember, keeping your availability up to date ensures accurate capacity planning and realistic sprint commitments. Thanks for watching!");

        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.COPYLEFT_SUBTITLE);
        seleniumHandler.waitUntilBrowserClosed(5000);
    }

}
