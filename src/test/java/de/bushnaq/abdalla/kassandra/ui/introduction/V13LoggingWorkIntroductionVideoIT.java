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
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.ui.component.FilterBar;
import de.bushnaq.abdalla.kassandra.ui.component.TaskCard;
import de.bushnaq.abdalla.kassandra.ui.dialog.TaskDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.WorklogDialog;
import de.bushnaq.abdalla.kassandra.ui.introduction.util.InstructionVideo;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.ActiveSprints;
import de.bushnaq.abdalla.kassandra.ui.view.util.AboutViewTester;
import de.bushnaq.abdalla.kassandra.ui.view.util.ActiveSprintsTester;
import de.bushnaq.abdalla.kassandra.ui.view.util.ProductListViewTester;
import de.bushnaq.abdalla.kassandra.util.RandomCase;
import de.bushnaq.abdalla.kassandra.util.TestInfoUtil;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.openqa.selenium.By;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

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
public class V13LoggingWorkIntroductionVideoIT extends AbstractIntroductionVideo {
    public static final NarratorAttribute EXCITED = new NarratorAttribute().withExaggeration(.7f).withCfgWeight(.3f).withTemperature(1f);
    public static final NarratorAttribute NORMAL  = new NarratorAttribute().withExaggeration(.6f).withCfgWeight(.2f).withTemperature(1f);
    @Autowired
    AboutViewTester aboutViewTester;
    @Autowired
    private ActiveSprintsTester      activeSprintsTester;
    private String                   featureName;
    @Autowired
    private ProductListViewTester    productListViewTester;
    private String                   productName;
    @Autowired
    private HumanizedSeleniumHandler seleniumHandler;
    private String                   sprintName;
    private Task                     story1;
    private Task                     story2;
    private Task                     story3;
    private Task                     task11;
    private Task                     task12;
    private Task                     task13;
    private Task                     task21;
    private Task                     task22;
    private Task                     task23;
    private Task                     task31;
    private Task                     task32;
    private Task                     task33;
    private String                   versionName;

    @BeforeAll
    static void beforeAll() {
        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
        video.setVersion(4);
        video.setTitle("13 Logging Work in Kassandra");
        video.setDescription("Today I'm going to show you how to log work on your tasks using the Active Sprints view and the Worklog dialog. This is essential for tracking your progress and keeping the team informed about task status.");
    }

    @ParameterizedTest
    @MethodSource("de.bushnaq.abdalla.kassandra.ui.RandomCases#emptyRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void createVideo(RandomCase randomCase, TestInfo testInfo) throws Exception {
        //generate the users
        seleniumHandler.setWindowSize(InstructionVideo.VIDEO_WIDTH, InstructionVideo.VIDEO_HEIGHT);
        TestInfoUtil.setTestMethod(testInfo, testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(this.getClass().getName(), testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
        generateProductsIfNeeded(testInfo, randomCase);

        Sprint sprint = generateData();

        Narrator grace = createIntroductionNarrator("tts/" + testInfo.getTestClass().get().getSimpleName(), "grace");

        // Login as Grace Martin
//        seleniumHandler.getAndCheck("http://localhost:" + "8080" + "/ui/" + LoginView.ROUTE);
        aboutViewTester.login("grace.martin@kassandra.org", "password", null, null, null);

        // Navigate directly to Active Sprints view
        seleniumHandler.getAndCheck("http://localhost:" + productListViewTester.getPort() + "/ui/" + ActiveSprints.ROUTE);
        seleniumHandler.waitForElementToBeClickable(ActiveSprints.ID_GROUPING_MODE_SELECTOR);

        HumanizedSeleniumHandler.setHumanize(true);
        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.VIDEO_SUBTITLE);
        startRecording();
        grace.pause(3000);
        grace.narrateAsync(NORMAL, "Hi everyone, Grace Martin here from kassandra.org. Today, I show you how I log my work. This is how the team sees what is done, and what is left.");
        seleniumHandler.hideOverlay();


        //---------------------------------------------------------------------------------------
        // Explain and Demonstrate Filter Controls
        //---------------------------------------------------------------------------------------

        grace.narrate(NORMAL, "This is the board. At the top are filters, so that I only see what I need.");
        grace.pause(2000);

        // Demonstrate Search Field
        grace.narrate(NORMAL, "The Filter button shows all filters. I can search for a part of a name, for example controller.");
        grace.pause(2000);

        seleniumHandler.click(FilterBar.ID_ADD_BUTTON);
        seleniumHandler.setTextField(FilterBar.ID_TEXT, "controller");
        grace.pauseIfDisabled(1000);
        grace.pause(2000);

        grace.narrate(NORMAL, "Now the board only shows tasks with controller in their name. I clear the search again.");
        grace.pause(2000);

        seleniumHandler.clickClearButton(FilterBar.ID_TEXT);
        grace.pauseIfDisabled(1000);
        grace.pause(1500);

        // Demonstrate User Filter
        grace.narrate(NORMAL, "I can also choose people. I only want to see my own tasks.");
        grace.pause(2500);

        seleniumHandler.setMultiSelectComboBoxValue(FilterBar.ID_CHOICE_PREFIX + ActiveSprints.USERS_PARAMETER, new String[]{"Grace Martin"});
        seleniumHandler.closePopover(FilterBar.ID_TEXT);
        grace.pauseIfDisabled(1000);
        grace.pause(2000);

        grace.narrate(NORMAL, "These are my tasks. Every filter is a small label at the top, and I can remove it there.");
        grace.pause(2000);

        // Explain Sprint Filter
        grace.narrate(NORMAL, "The sprint is a filter too, so I can look at another sprint that is running.");
        grace.pause(3000);

        // Demonstrate Grouping Mode Selector
        grace.narrate(NORMAL, "With Group by, I decide how the board is divided. Now it shows the features. Let me change it to stories.");
        grace.pause(2500);

        seleniumHandler.setComboBoxValue(ActiveSprints.ID_GROUPING_MODE_SELECTOR, "Stories");
        grace.pauseIfDisabled(1000);
        grace.pause(2500);

        grace.narrate(NORMAL, "Now every story has its own row. I change it back to features.");
        grace.pause(2500);

        seleniumHandler.setComboBoxValue(ActiveSprints.ID_GROUPING_MODE_SELECTOR, "Features");
        grace.pauseIfDisabled(1000);
        grace.pause(2000);

        // Demonstrate Clear Filter Button
        grace.narrate(NORMAL, "And Clear all removes all filters at once.");
        grace.pause(2500);

        seleniumHandler.highlight(FilterBar.ID_CLEAR_BUTTON);
        seleniumHandler.click(FilterBar.ID_CLEAR_BUTTON);
        grace.pauseIfDisabled(1000);
        grace.pause(1500);

        grace.narrate(NORMAL, "Now to my work. These are my tasks in the story Config API implementation.");
        grace.pause(2000);

        //---------------------------------------------------------------------------------------
        // Introduction to Active Sprints View
        //---------------------------------------------------------------------------------------

        String inProgressLaneId = VaadinUtil.generateFeatureLaneId(story1.getSprint().getFeature(), TaskStatus.IN_PROGRESS);

        //---------------------------------------------------------------------------------------
        // Moving Task 11 (create controller) to IN PROGRESS
        //---------------------------------------------------------------------------------------
        {
            grace.narrate(NORMAL, "When I start with a task, I drag it to In progress. I start with create controller.");

            // Use real drag and drop - drag task card to IN_PROGRESS lane
            // ActiveSprints defaults to Feature grouping mode, so use feature-based lane ID
            String taskCardId = "task-card-" + task11.getId();

            grace.pause(500);
            seleniumHandler.dragAndDrop(taskCardId, inProgressLaneId);
            grace.pauseIfDisabled(1000);
            grace.pause(1500);

            grace.narrate(NORMAL, "Now everybody can see that I am working on it.").pause();

            //---------------------------------------------------------------------------------------
            // Opening Worklog Dialog
            //---------------------------------------------------------------------------------------

            grace.narrate(NORMAL, "To log my work, I click the task.");

            seleniumHandler.click(taskCardId);
            grace.pauseIfDisabled(500);

            // Wait for worklog dialog to appear
            seleniumHandler.waitForElementToBeClickable(WorklogDialog.TITLE_ID);

            grace.pause(2000);

            grace.narrate(NORMAL, "In this window, I enter how long I worked, and how much is left.").pause();

            //---------------------------------------------------------------------------------------
            // Filling Worklog Fields
            //---------------------------------------------------------------------------------------

            grace.narrate(NORMAL, "I worked for one hour. Look at the field below, while I enter it.");

            seleniumHandler.setTextField(WorklogDialog.TIME_SPENT_FIELD, "1h");
            grace.pauseIfDisabled(1000);
            grace.narrate(NORMAL, "The task had four hours left, and now it has three. Kassandra calculates this for me.").pause();

            grace.narrate(NORMAL, "In the comment, I write what I did.");

            seleniumHandler.setTextArea(WorklogDialog.COMMENT_FIELD, "Implemented basic controller structure and routing");
            grace.pause(2000);

            //---------------------------------------------------------------------------------------
            // Saving Worklog
            //---------------------------------------------------------------------------------------

            grace.narrate(NORMAL, "And I save.");

            activeSprintsTester.closeDialog(WorklogDialog.SAVE_BUTTON);
            grace.pauseIfDisabled(500);

            // Wait for dialog to close
//            seleniumHandler.waitForElementInvisibility(WorklogDialog.WORKLOG_DIALOG);
//            grace.pause(1500);

            grace.narrate(NORMAL, "That was all. It only takes a few seconds.").pause();

            //---------------------------------------------------------------------------------------
            // Show Results
            //---------------------------------------------------------------------------------------

            grace.narrate(NORMAL, "The card now shows that three hours are left.").pause();

            grace.narrate(NORMAL, "The burndown chart of the sprint uses this too. So the team sees early if we will be late.").pause();
        }

        //---------------------------------------------------------------------------------------
        // Logging More Work on Another Task (api documentation)
        //---------------------------------------------------------------------------------------
        {

            grace.narrate(NORMAL, "But not every task goes as planned. Here is another example.");

            // Use real drag and drop for second task
            String task12CardId = "task-card-" + task12.getId();
            seleniumHandler.dragAndDrop(task12CardId, inProgressLaneId);
            grace.pauseIfDisabled(1000);

            grace.narrate(NORMAL, "I start with the API documentation, and I click it.");
            seleniumHandler.click(task12CardId);
            grace.pauseIfDisabled(500);
            seleniumHandler.waitForElementToBeClickable(WorklogDialog.TITLE_ID);
            grace.pause(1500);

            grace.narrate(NORMAL, "I worked on it for one hour.");
            seleniumHandler.setTextField(WorklogDialog.TIME_SPENT_FIELD, "1h");
            grace.pauseIfDisabled(1000);

            grace.narrate(NORMAL, "Kassandra thinks that one hour less is left. But this time, that is not true.").pause();

            grace.narrate(NORMAL, "The task is more work than I expected. There are still two hours left, so I change the number.").pause();

            seleniumHandler.setTextField(WorklogDialog.TIME_REMAINING_FIELD, "2h");
            grace.pauseIfDisabled(1000);

            grace.narrate(NORMAL, "This is the most useful thing I can tell my team. A number that is too good helps nobody.").pause();

            grace.narrate(NORMAL, "In the comment, I explain why.");
            seleniumHandler.setTextArea(WorklogDialog.COMMENT_FIELD, "Researched documentation approach - task more complex than expected");
            grace.pauseIfDisabled(1000);

            grace.narrate(NORMAL, "And I save.");
            activeSprintsTester.closeDialog(WorklogDialog.SAVE_BUTTON);
//            seleniumHandler.click(WorklogDialog.SAVE_BUTTON);
//            grace.pauseIfSilent(500);
//            seleniumHandler.waitForElementInvisibility(WorklogDialog.WORKLOG_DIALOG);
//            grace.pause(1500);

            grace.narrate(NORMAL, "The card shows two hours, and that is the truth.").pause();
        }

        //---------------------------------------------------------------------------------------
        // Complete a Task (api error handling) and Move to DONE
        //---------------------------------------------------------------------------------------
        {
            grace.narrate(NORMAL, "Now I finish a task, the one for error handling.").pause();

            // Drag the third task to IN_PROGRESS
            String task13CardId = "task-card-" + task13.getId();
            seleniumHandler.dragAndDrop(task13CardId, inProgressLaneId);
            grace.pauseIfDisabled(1000);

            grace.narrate(NORMAL, "Look at the story: it is now in progress too, because no task of it is waiting any more.").pause();

            grace.narrate(NORMAL, "I never have to move a story. Its status comes from its tasks.").pause();

            grace.narrate(NORMAL, "I log my work for this task.");

            // Open worklog dialog
            seleniumHandler.click(task13CardId);
            grace.pauseIfDisabled(500);
            seleniumHandler.waitForElementToBeClickable(WorklogDialog.TITLE_ID);

            grace.narrate(NORMAL, "Five hours were left, and I worked for five hours.").pause();
            grace.pause(2000);

            seleniumHandler.setTextField(WorklogDialog.TIME_SPENT_FIELD, "5h");
            grace.pauseIfDisabled(1000);

            grace.narrate(NORMAL, "So nothing is left.").pause();

            seleniumHandler.setTextArea(WorklogDialog.COMMENT_FIELD, "Completed error handling implementation and testing");
            grace.pauseIfDisabled(1000);

            activeSprintsTester.closeDialog(WorklogDialog.SAVE_BUTTON);

            grace.narrate(NORMAL, "The task is finished, so I drag it to Done.");

            // Drag task to DONE lane
            String doneLaneId = VaadinUtil.generateFeatureLaneId(story1.getSprint().getFeature(), TaskStatus.DONE);
            seleniumHandler.dragAndDrop(task13CardId, doneLaneId);
            grace.pauseIfDisabled(1000);
            grace.pause(2000);

            grace.narrate(NORMAL, "The task is done. The story stays in progress, because its other tasks are not finished yet.").pause();
        }

        //---------------------------------------------------------------------------------------
        // Task Dialog: Viewing and Editing Worklogs
        //---------------------------------------------------------------------------------------
        {
            grace.narrate(NORMAL, "And what if I made a mistake?").pause();
            grace.narrate(NORMAL, "Then I open the task, with a click on its name.").pause();
            grace.narrate(NORMAL, "I take the API documentation.").pause();
            String task12TitleId = TaskCard.TASK_CARD_TITLE_ID_PREFIX + task12.getKey();
            seleniumHandler.highlight(task12TitleId);
            seleniumHandler.click(task12TitleId);
            grace.pauseIfDisabled(500);
            new WebDriverWait(seleniumHandler.getDriver(), Duration.ofSeconds(30))
                    .until(ExpectedConditions.presenceOfElementLocated(By.id(TaskDialog.CANCEL_BUTTON)));
            seleniumHandler.executeJavaScript("document.getElementById(arguments[0]).scrollIntoView({block: 'center'});", TaskDialog.CANCEL_BUTTON);
            seleniumHandler.waitForElementToBeClickable(TaskDialog.CANCEL_BUTTON);
            grace.narrate(NORMAL, "This window shows everything about one task.").pause();
            grace.narrate(NORMAL, "On the right are the values that Kassandra calculates: how much is done, how much is left, and when the task is planned.").pause();
            grace.narrate(NORMAL, "On the left is everything I can change: the name, the person, the two estimates and the notes.").pause();
            grace.narrate(NORMAL, "Here is also the work I logged, with the day and my comment.").pause();
            grace.narrate(NORMAL, "The menu at the end of an entry changes or deletes it. Only I and administrators can do this.").pause();
            grace.narrate(NORMAL, "I can also log new work here.").pause();
            grace.narrate(NORMAL, "I close the window again.");
            activeSprintsTester.closeDialog(TaskDialog.CANCEL_BUTTON);
            grace.pauseIfDisabled(500);
        }

        List<Task> savedTasks = peg.taskApi.getAll(sprint.getId());
        Task savedTask11 = persistedTask(savedTasks, task11);
        Task savedTask12 = persistedTask(savedTasks, task12);
        Task savedTask13 = persistedTask(savedTasks, task13);
        List<Worklog> savedWorklogs = peg.worklogApi.getAll(sprint.getId());

        assertEquals(3, savedWorklogs.size());
        assertEquals(TaskStatus.IN_PROGRESS, savedTask11.getTaskStatus());
        assertEquals(Duration.ofHours(1), savedTask11.getTimeSpent());
        assertEquals(Duration.ofHours(3), savedTask11.getRemainingEstimate());
        assertEquals(TaskStatus.IN_PROGRESS, savedTask12.getTaskStatus());
        assertEquals(Duration.ofHours(1), savedTask12.getTimeSpent());
        assertEquals(Duration.ofHours(2), savedTask12.getRemainingEstimate());
        assertEquals(TaskStatus.DONE, savedTask13.getTaskStatus());
        assertEquals(Duration.ofHours(5), savedTask13.getTimeSpent());
        assertEquals(Duration.ZERO, savedTask13.getRemainingEstimate());

        assertWorklog(savedWorklogs, task11, "Implemented basic controller structure and routing", Duration.ofHours(1), Duration.ofHours(3));
        assertWorklog(savedWorklogs, task12, "Researched documentation approach - task more complex than expected", Duration.ofHours(1), Duration.ofHours(2));
        assertWorklog(savedWorklogs, task13, "Completed error handling implementation and testing", Duration.ofHours(5), Duration.ZERO);

        //---------------------------------------------------------------------------------------
        // Closing
        //---------------------------------------------------------------------------------------

        grace.narrate(NORMAL, "By the way: you do not need the board for this. You can also log your work on the page My work, right next to your next task.");
        grace.pause(2500);

        grace.narrate(NORMAL, "Log your work every day, then your plan stays true. Thanks for watching!");
        grace.pause(1000);

        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.COPYLEFT_SUBTITLE);
        seleniumHandler.waitUntilBrowserClosed(5000);
    }

    private void assertWorklog(List<Worklog> worklogs, Task task, String comment, Duration timeSpent, Duration timeRemaining) {
        Worklog worklog = worklogs.stream()
                .filter(candidate -> task.getId().equals(candidate.getTaskId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Worklog was not persisted for task " + task.getName()));

        assertEquals(comment, worklog.getComment());
        assertEquals(timeSpent, worklog.getTimeSpent());
        assertEquals(timeRemaining, worklog.getTimeRemainingEstimate());
    }

    private Task persistedTask(List<Task> tasks, Task expected) {
        return tasks.stream()
                .filter(task -> expected.getId().equals(task.getId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Task was not persisted: " + expected.getName()));
    }

    private Sprint generateData() {
        UserGroup group = peg.userGroupApi.getAll().getFirst();
        productName = "Jupiter";
        versionName = "1.0.0";
        featureName = "Property request api";
        sprintName  = "Minimum Viable Product";

        Product product = peg.addProduct(productName);
        peg.productAclApi.grantGroupAccess(product.getId(), group.getId());
        Version version = peg.addVersion(product, versionName);
        Feature feature = peg.addFeature(version, featureName);
        Sprint  sprint  = peg.addSprint(feature, sprintName);

        // Set sprint status to STARTED to make it active
        sprint.setStatus(Status.STARTED);
        // Ensure sprint has feature reference for lane ID generation
        sprint.setFeature(feature);
        peg.sprintApi.update(sprint);

        User graceMartin = peg.userApi.getByEmail("grace.martin@kassandra.org").get();

        // Create a start milestone
        {
            LocalDateTime startDateTime  = LocalDateTime.parse("2025-05-05T08:00");
            Task          startMilestone = peg.addTask(sprint, null, "Start", startDateTime, Duration.ZERO, null, null, null, TaskMode.MANUALLY_SCHEDULED, true);
        }

        {
            story1 = peg.addParentTask("Config api implementation", sprint, null, null);
            task11 = peg.addTask("create controller", "4h", "6h", graceMartin, sprint, story1, null);
            task12 = peg.addTask("api documentation", "2h", "3h", graceMartin, sprint, story1, null);
            task13 = peg.addTask("api error handling", "5h", "7h", graceMartin, sprint, story1, null);
        }
        {
            story2 = peg.addParentTask("Config persistence implementation", sprint, null, null);
            task21 = peg.addTask("create repository", "4h", "6h", graceMartin, sprint, story2, null);
            task22 = peg.addTask("schema documentation", "2h", "3h", graceMartin, sprint, story2, null);
            task23 = peg.addTask("persistence error handling", "5h", "7h", graceMartin, sprint, story2, null);
        }
        {
            story3 = peg.addParentTask("Config security implementation", sprint, null, null);
            task31 = peg.addTask("implement authentication", "6h", "8h", graceMartin, sprint, story3, null);
            task32 = peg.addTask("security documentation", "1h", "2h", graceMartin, sprint, story3, null);
            task33 = peg.addTask("security audit", "8h", "10h", graceMartin, sprint, story3, null);
        }


        return sprint;
    }

}
