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

import de.bushnaq.abdalla.kassandra.ui.view.PersonalPage;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.ai.tts.narrator.Narrator;
import de.bushnaq.abdalla.kassandra.ai.tts.narrator.NarratorAttribute;
import de.bushnaq.abdalla.kassandra.dto.OffDayType;
import de.bushnaq.abdalla.kassandra.repository.OffDayRepository;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.OffDaysCalendarComponent;
import de.bushnaq.abdalla.kassandra.ui.dialog.OffDayDialog;
import de.bushnaq.abdalla.kassandra.ui.introduction.util.InstructionVideo;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
public class V05UserOffDaysIntroductionVideoIT extends AbstractIntroductionVideo {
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
    private OffDayRepository           offDayRepository;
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
        video.setVersion(3);
        video.setTitle("05 User Off Days in Kassandra");
        video.setDescription("Today I am happy to release our first instruction video for our Kassandra project management server.");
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
        // In this video, Christopher plans the autumn vacation, so there must not be one yet
        offDayRepository.deleteAll(offDayRepository.findOverlappingOffDays(userRepository.findByEmail("christopher.paul@kassandra.org").orElseThrow(),
                LocalDate.of(2025, 9, 1), LocalDate.of(2025, 12, 31), null));
        Narrator paul = createIntroductionNarrator("tts/" + testInfo.getTestClass().get().getSimpleName());
        HumanizedSeleniumHandler.setHumanize(true);
        //seleniumHandler.getAndCheck("http://localhost:" + "8080" + "/ui/" + LoginView.ROUTE);
        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.VIDEO_SUBTITLE);
        startRecording();
        seleniumHandler.wait(3000);
        paul.narrateAsync(NORMAL, "Hi everyone, Christopher Paul here from kassandra.org. Today I am happy to release our first instruction video for our Kassandra project management server.");
        seleniumHandler.hideOverlay();
        aboutViewTester.login("christopher.paul@kassandra.org", "password", "../kassandra.wiki/screenshots/login-view.png", testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));

        //---------------------------------------------------------------------------------------..
        // Products Page
        //---------------------------------------------------------------------------------------..

        seleniumHandler.setHighlightEnabled(true);//highlight elements starting now
        paul.narrate(NORMAL, "We are going to learn about User Off-Days management in Kassandra. By User Off-Days we mean vacations, sick leaves, or business trips. Basically any day where you are not available to work on your project tasks.");
        paul.narrateAsync(NORMAL, "Lets open the user menu and switch to the personal page.");
        seleniumHandler.click(MainLayout.ID_USER_MENU);
        seleniumHandler.click(MainLayout.ID_USER_MENU_VIEW_PROFILE);


        seleniumHandler.highlight(PersonalPage.PAGE_TITLE_ID);
        paul.narrate(NORMAL, "The personal page shows a calendar with every day of the current year.");
        seleniumHandler.highlight(OffDaysCalendarComponent.LEGEND_ITEM_ID_PREFIX_BUSINESS_TRIP, OffDaysCalendarComponent.LEGEND_ITEM_ID_PREFIX_SICK_LEAVE, OffDaysCalendarComponent.LEGEND_ITEM_ID_PREFIX_VACATION, OffDaysCalendarComponent.LEGEND_ITEM_ID_PREFIX_HOLIDAY);
        paul.narrate(NORMAL, "The legend on the bottom explains the different types of User Off-Days and their colors.");
        paul.narrateAsync(NORMAL, "Lets take a look at previous year. There is a lot more going on");
        seleniumHandler.click(OffDaysCalendarComponent.CALENDAR_PREV_YEAR_BTN);
        paul.narrate(NORMAL, "You can see that there are holidays marked in the calendar. These are public holidays that Kassandra automatically populated based on the logged in user location.");
        paul.narrate(NORMAL, "The vacation, business trip and sick leave days are all created by me.");
        seleniumHandler.click(OffDaysCalendarComponent.CALENDAR_NEXT_YEAR_BTN);
        paul.narrate(NORMAL, "I am located in Germany North Rhine Westphalia and so you can see the holidays of that region in Germany.");
        paul.narrate(NORMAL, "Ok, i just noticed, that I have not taken any vacation days this year. So let me plan my autumn vacation.");
        paul.narrateAsync(NORMAL, "Select I am away.");
        seleniumHandler.click(PersonalPage.CREATE_OFFDAY_BUTTON);

        paul.narrateAsync(NORMAL, "Choose vacation.");
        seleniumHandler.setComboBoxValue(OffDayDialog.OFFDAY_TYPE_FIELD, PersonalPage.describeType(OffDayType.VACATION));
        assertEquals(PersonalPage.describeType(OffDayType.VACATION), seleniumHandler.getComboBoxValue(OffDayDialog.OFFDAY_TYPE_FIELD),
                "The off-day type should be set to vacation");

        paul.narrateAsync(NORMAL, "Select the start date.");
        final LocalDate firstDay = LocalDate.of(2025, 10, 6);
        seleniumHandler.setDatePickerValue(OffDayDialog.OFFDAY_START_DATE_FIELD, firstDay);
        assertEquals(firstDay, seleniumHandler.getDatePickerValue(OffDayDialog.OFFDAY_START_DATE_FIELD));

        paul.narrate(NORMAL, "and select the end date.");
        paul.narrateAsync(NORMAL, "I am really looking forward to a long autumn vacation with my family.");
        final LocalDate lastDay = LocalDate.of(2025, 10, 24);
        seleniumHandler.setDatePickerValue(OffDayDialog.OFFDAY_END_DATE_FIELD, lastDay);
        assertEquals(lastDay, seleniumHandler.getDatePickerValue(OffDayDialog.OFFDAY_END_DATE_FIELD));
        paul.narrateAsync(NORMAL, "Select Save to close the dialog and persist our vacation.").pause();
        offDayListViewTester.closeDialog(OffDayDialog.CONFIRM_BUTTON);

        var user = userRepository.findByEmail("christopher.paul@kassandra.org")
                .orElseThrow(() -> new AssertionError("Christopher Paul's user record should exist"));
        var savedOffDays = offDayRepository.findOverlappingOffDays(user, firstDay, lastDay, null);
        assertFalse(savedOffDays.isEmpty(), "The vacation should be persisted");
        assertTrue(savedOffDays.stream().allMatch(offDay ->
                        offDay.getType() == OffDayType.VACATION
                                && !offDay.getFirstDay().isBefore(firstDay)
                                && !offDay.getLastDay().isAfter(lastDay)),
                "Persisted vacation ranges should stay within the selected dates");
        assertEquals(firstDay, savedOffDays.stream().map(offDay -> offDay.getFirstDay()).min(LocalDate::compareTo).orElseThrow(),
                "The vacation should include the selected start date");
        assertEquals(lastDay, savedOffDays.stream().map(offDay -> offDay.getLastDay()).max(LocalDate::compareTo).orElseThrow(),
                "The vacation should include the selected end date");

        paul.narrate(NORMAL, "the vacation immediately becomes visible in the calendar. Kassandra skips any weekend day or holiday that falls in your vacation.").pause();

        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.COPYLEFT_SUBTITLE);
        seleniumHandler.waitUntilBrowserClosed(5000);
    }

}
