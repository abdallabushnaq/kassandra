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
        video.setVersion(3);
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
        grace.narrateAsync(NORMAL, "Hi everyone, Grace Martin here from kassandra.org. Today I'm going to show you how to log work on your tasks using the Active Sprints view and the Worklog dialog. This is essential for tracking your progress and keeping the team informed about task status.");
        seleniumHandler.hideOverlay();


        //---------------------------------------------------------------------------------------
        // Explain and Demonstrate Filter Controls
        //---------------------------------------------------------------------------------------

        grace.narrate(NORMAL, "First, let me show you the controls at the top of the Active Sprints view. These filters help you focus on the work that matters to you.");
        grace.pause(2000);

        // Demonstrate Search Field
        grace.narrate(NORMAL, "The Filter button opens all filters. In the text field you can type a part of a task name, its description, or its number. Let me search for 'controller' to see only tasks related to the controller.");
        grace.pause(2000);

        seleniumHandler.click(FilterBar.ID_ADD_BUTTON);
        seleniumHandler.setTextField(FilterBar.ID_TEXT, "controller");
        grace.pauseIfDisabled(1000);
        grace.pause(2000);

        grace.narrate(NORMAL, "See how the board now shows only tasks matching 'controller', and how many they are. Now I'll clear this search by clicking the X button.");
        grace.pause(2000);

        seleniumHandler.clickClearButton(FilterBar.ID_TEXT);
        grace.pauseIfDisabled(1000);
        grace.pause(1500);

        // Demonstrate User Filter
        grace.narrate(NORMAL, "Next is the filter for people. You can select one or more team members to see only their tasks. Let me filter to show only my tasks by selecting Grace Martin.");
        grace.pause(2500);

        seleniumHandler.setMultiSelectComboBoxValue(FilterBar.ID_CHOICE_PREFIX + ActiveSprints.USERS_PARAMETER, new String[]{"Grace Martin"});
        seleniumHandler.closePopover(FilterBar.ID_TEXT);
        grace.pauseIfDisabled(1000);
        grace.pause(2000);

        grace.narrate(NORMAL, "Perfect! Now the board shows only tasks assigned to me. Every filter is a small label that I can remove again.");
        grace.pause(2000);

        // Explain Sprint Filter
        grace.narrate(NORMAL, "The sprint is a filter, too. If you have multiple active sprints, you can choose which ones to display. By default, the first active sprint is shown.");
        grace.pause(3000);

        // Demonstrate Grouping Mode Selector
        grace.narrate(NORMAL, "The Group by dropdown lets you organize the board in two ways. Right now, we're in Features mode, which groups all stories under their parent features. Let me switch to Stories mode.");
        grace.pause(2500);

        seleniumHandler.setComboBoxValue(ActiveSprints.ID_GROUPING_MODE_SELECTOR, "Stories");
        grace.pauseIfDisabled(1000);
        grace.pause(2500);

        grace.narrate(NORMAL, "In Stories mode, each story is shown individually with its own lanes. This gives you a more detailed view. Let me switch back to Features mode for our demo.");
        grace.pause(2500);

        seleniumHandler.setComboBoxValue(ActiveSprints.ID_GROUPING_MODE_SELECTOR, "Features");
        grace.pauseIfDisabled(1000);
        grace.pause(2000);

        // Demonstrate Clear Filter Button
        grace.narrate(NORMAL, "And finally, the Clear all button removes all filters at once. Let me click it now to show you.");
        grace.pause(2500);

        seleniumHandler.highlight(FilterBar.ID_CLEAR_BUTTON);
        seleniumHandler.click(FilterBar.ID_CLEAR_BUTTON);
        grace.pauseIfDisabled(1000);
        grace.pause(1500);

        grace.narrate(NORMAL, "Now let's get to work! I can see my tasks here in the Property request API feature, organized into the Config API Implementation story.");
        grace.pause(2000);

        //---------------------------------------------------------------------------------------
        // Introduction to Active Sprints View
        //---------------------------------------------------------------------------------------

        String inProgressLaneId = VaadinUtil.generateFeatureLaneId(story1.getSprint().getFeature(), TaskStatus.IN_PROGRESS);

        //---------------------------------------------------------------------------------------
        // Moving Task 11 (create controller) to IN PROGRESS
        //---------------------------------------------------------------------------------------
        {
            grace.narrate(NORMAL, "To start working on a task, I simply drag it from the to-do lane to the in-progress lane. Let me move the 'create controller' task. This tells the team that I've started working on it.");

            // Use real drag and drop - drag task card to IN_PROGRESS lane
            // ActiveSprints defaults to Feature grouping mode, so use feature-based lane ID
            String taskCardId = "task-card-" + task11.getId();

            grace.pause(500);
            seleniumHandler.dragAndDrop(taskCardId, inProgressLaneId);
            grace.pauseIfDisabled(1000);
            grace.pause(1500);

            grace.narrate(NORMAL, "Perfect! The task is now in the in-progress lane. Everyone can see that I'm actively working on it.").pause();

            //---------------------------------------------------------------------------------------
            // Opening Worklog Dialog
            //---------------------------------------------------------------------------------------

            grace.narrate(NORMAL, "Now, to log the time I've worked on this task, I click on the task card. This opens the Worklog dialog where I can enter details about my work.");

            seleniumHandler.click(taskCardId);
            grace.pauseIfDisabled(500);

            // Wait for worklog dialog to appear
            seleniumHandler.waitForElementToBeClickable(WorklogDialog.TITLE_ID);

            grace.pause(2000);

            grace.narrate(NORMAL, "Here's the Worklog dialog. It shows the task I'm logging work for at the top, and provides fields to enter my time and comments.").pause();

            //---------------------------------------------------------------------------------------
            // Filling Worklog Fields
            //---------------------------------------------------------------------------------------

            grace.narrate(NORMAL, "I'll enter the time I spent today. Let's say 1 hour. Notice how the Time Remaining field automatically updates based on what I enter.");

            seleniumHandler.setTextField(WorklogDialog.TIME_SPENT_FIELD, "1h");
            grace.pauseIfDisabled(1000);
            grace.narrate(NORMAL, "See that? Originally this task had 4 hours remaining, and now it shows 3 hours after logging 1 hour of work. The system automatically calculates the burndown for us!").pause();

            grace.narrate(NORMAL, "In the comment field, I'll add a description of what I did. This helps the team understand what progress was made.");

            seleniumHandler.setTextArea(WorklogDialog.COMMENT_FIELD, "Implemented basic controller structure and routing");
            grace.pause(2000);

            //---------------------------------------------------------------------------------------
            // Saving Worklog
            //---------------------------------------------------------------------------------------

            grace.narrate(NORMAL, "Now I'll click Save to record this worklog entry.");

            activeSprintsTester.closeDialog(WorklogDialog.SAVE_BUTTON);
            grace.pauseIfDisabled(500);

            // Wait for dialog to close
//            seleniumHandler.waitForElementInvisibility(WorklogDialog.WORKLOG_DIALOG);
//            grace.pause(1500);

            grace.narrate(NORMAL, "The dialog closes and we're back at the scrum board.").pause();

            //---------------------------------------------------------------------------------------
            // Show Results
            //---------------------------------------------------------------------------------------

            grace.narrate(NORMAL, "Look at the task card now. The remaining work has been updated to 3 hours. This is your burndown in action! The team can see that real progress is being made on this task.").pause();

            grace.narrate(NORMAL, "This information feeds into the sprint burndown chart, giving everyone visibility into how the sprint is progressing. It helps us track velocity and understand if we're on track to complete our commitments.").pause();
        }

        //---------------------------------------------------------------------------------------
        // Logging More Work on Another Task (api documentation)
        //---------------------------------------------------------------------------------------
        {

            grace.narrate(NORMAL, "Let me show you one more example. I'll move another task to in-progress and log some work on it too.");

            // Use real drag and drop for second task
            String task12CardId = "task-card-" + task12.getId();
            seleniumHandler.dragAndDrop(task12CardId, inProgressLaneId);
            grace.pauseIfDisabled(1000);

            grace.narrate(NORMAL, "Now I'll click on the API documentation task to log work.");
            seleniumHandler.click(task12CardId);
            grace.pauseIfDisabled(500);
            seleniumHandler.waitForElementToBeClickable(WorklogDialog.TITLE_ID);
            grace.pause(1500);

            grace.narrate(NORMAL, "I'll log 1 hour of work on this task.");
            seleniumHandler.setTextField(WorklogDialog.TIME_SPENT_FIELD, "1h");
            grace.pauseIfDisabled(1000);

            grace.narrate(NORMAL, "Notice that the system automatically reduced the remaining time. But wait - sometimes you spend time on a task without actually making progress. Maybe you hit unexpected complexity or had to research something.").pause();

            grace.narrate(NORMAL, "In this case, I spent an hour but realized the task will take longer than expected. So I need to adjust the remaining time back to 2 hours to reflect the actual work left.").pause();

            seleniumHandler.setTextField(WorklogDialog.TIME_REMAINING_FIELD, "2h");
            grace.pauseIfDisabled(1000);

            grace.narrate(NORMAL, "This is important for accurate tracking. We're being honest about both the time spent and the work remaining. This helps the team make better planning decisions.").pause();

            grace.narrate(NORMAL, "Now I'll add a comment explaining what happened.");
            seleniumHandler.setTextArea(WorklogDialog.COMMENT_FIELD, "Researched documentation approach - task more complex than expected");
            grace.pauseIfDisabled(1000);

            grace.narrate(NORMAL, "And I'll save this worklog entry.");
            activeSprintsTester.closeDialog(WorklogDialog.SAVE_BUTTON);
//            seleniumHandler.click(WorklogDialog.SAVE_BUTTON);
//            grace.pauseIfSilent(500);
//            seleniumHandler.waitForElementInvisibility(WorklogDialog.WORKLOG_DIALOG);
//            grace.pause(1500);

            grace.narrate(NORMAL, "Perfect! The task card still shows 2 hours remaining, accurately reflecting the reality. This is exactly how you track your daily progress in Kassandra - honestly and transparently.").pause();
        }

        //---------------------------------------------------------------------------------------
        // Complete a Task (api error handling) and Move to DONE
        //---------------------------------------------------------------------------------------
        {
            grace.narrate(NORMAL, "Now let me show you what happens when you complete a task. I'll work on the error handling task and finish it completely.").pause();

            // Drag the third task to IN_PROGRESS
            String task13CardId = "task-card-" + task13.getId();
            seleniumHandler.dragAndDrop(task13CardId, inProgressLaneId);
            grace.pauseIfDisabled(1000);

            grace.narrate(NORMAL, "I've moved the error handling task to in-progress. Notice something important: the story itself has now moved to the in-progress lane! This happened because all tasks in the story are now either in-progress or done - none are left in the to-do lane.").pause();

            grace.narrate(NORMAL, "The story status automatically changes from to-do to in-progress when all of its tasks have been started. This gives you a quick overview of which stories are actively being worked on.").pause();

            grace.narrate(NORMAL, "Now I'll log the work I did to complete this task.");

            // Open worklog dialog
            seleniumHandler.click(task13CardId);
            grace.pauseIfDisabled(500);
            seleniumHandler.waitForElementToBeClickable(WorklogDialog.TITLE_ID);

            grace.narrate(NORMAL, "This task has 5 hours remaining. I'll log 5 hours of work to complete it entirely.").pause();
            grace.pause(2000);

            seleniumHandler.setTextField(WorklogDialog.TIME_SPENT_FIELD, "5h");
            grace.pauseIfDisabled(1000);

            grace.narrate(NORMAL, "Notice how the remaining time automatically goes to zero. This means the task is now complete.").pause();

            seleniumHandler.setTextArea(WorklogDialog.COMMENT_FIELD, "Completed error handling implementation and testing");
            grace.pauseIfDisabled(1000);

            activeSprintsTester.closeDialog(WorklogDialog.SAVE_BUTTON);

            grace.narrate(NORMAL, "Now I'll move this completed task to the done lane by dragging it.");

            // Drag task to DONE lane
            String doneLaneId = VaadinUtil.generateFeatureLaneId(story1.getSprint().getFeature(), TaskStatus.DONE);
            seleniumHandler.dragAndDrop(task13CardId, doneLaneId);
            grace.pauseIfDisabled(1000);
            grace.pause(2000);

            grace.narrate(NORMAL, "Perfect! The task is now in the done lane, showing it's complete. The story remains in the in-progress lane because we still have other tasks in progress.").pause();
        }

        //---------------------------------------------------------------------------------------
        // Task Dialog: Viewing and Editing Worklogs
        //---------------------------------------------------------------------------------------
        {
            grace.narrate(NORMAL, "But what if I need to edit a worklog or even delete it?").pause();
            grace.narrate(NORMAL, "Great question! Worklogs can be accessed in the Task Dialog, which you open by clicking on the task title.").pause();
            grace.narrate(NORMAL, "Let me open the dialog for the 'API documentation' task title.").pause();
            String task12TitleId = TaskCard.TASK_CARD_TITLE_ID_PREFIX + task12.getKey();
            seleniumHandler.highlight(task12TitleId);
            seleniumHandler.click(task12TitleId);
            grace.pauseIfDisabled(500);
            new WebDriverWait(seleniumHandler.getDriver(), Duration.ofSeconds(30))
                    .until(ExpectedConditions.presenceOfElementLocated(By.id(TaskDialog.CANCEL_BUTTON)));
            seleniumHandler.executeJavaScript("document.getElementById(arguments[0]).scrollIntoView({block: 'center'});", TaskDialog.CANCEL_BUTTON);
            seleniumHandler.waitForElementToBeClickable(TaskDialog.CANCEL_BUTTON);
            grace.narrate(NORMAL, "This is the Task Dialog. It brings everything about the task together in one place. Let me walk you through it.").pause();
            grace.narrate(NORMAL, "At the top is the read-only summary section. It shows Time Spent, Remaining Estimate, and Progress — all automatically calculated from the logged worklogs. You cannot edit these directly; they reflect the true state of the task.").pause();
            grace.narrate(NORMAL, "Below the summary is the Edit Task section. Here you can rename the task, add or update notes, and adjust the minimum and maximum estimates. When you are happy with your changes, click Save Task to persist them.").pause();
            grace.narrate(NORMAL, "And at the bottom is the Work Logs section. You can see the entry we logged for this task: one hour with the adjusted remaining time. Each row shows the date, time spent, the comment, and the author.").pause();
            grace.narrate(NORMAL, "The pencil icon on the right opens the worklog entry in the Worklog Dialog so you can correct the time or the comment. The red trash icon lets you delete the entry entirely. Only the author of a worklog — or an administrator — can edit or delete it.").pause();
            grace.narrate(NORMAL, "You can also log fresh work directly from here by clicking the Log Work button next to the Work Logs heading, without having to go back to the board.").pause();
            grace.narrate(NORMAL, "Let me close this dialog and return to the board.");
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

        grace.narrate(NORMAL, "Logging work regularly like this is crucial for accurate sprint tracking and helps the team understand velocity and capacity. It also provides a history of what was done and when, which is invaluable for retrospectives and future planning.");
        grace.pause(2500);

        grace.narrate(NORMAL, "That's how easy it is to log work in Kassandra! Remember to log your time regularly to keep everyone informed about progress. Thanks for watching!");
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
