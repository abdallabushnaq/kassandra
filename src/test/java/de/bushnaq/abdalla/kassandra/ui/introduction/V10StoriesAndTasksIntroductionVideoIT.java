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
import de.bushnaq.abdalla.kassandra.dao.TaskDAO;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Version;
import de.bushnaq.abdalla.kassandra.repository.TaskRepository;
import de.bushnaq.abdalla.kassandra.repository.UserRepository;
import de.bushnaq.abdalla.kassandra.ui.component.TaskGrid;
import de.bushnaq.abdalla.kassandra.ui.introduction.util.InstructionVideo;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.Backlog;
import de.bushnaq.abdalla.kassandra.ui.view.SprintListView;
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

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
public class V10StoriesAndTasksIntroductionVideoIT extends AbstractIntroductionVideo {
    public static final NarratorAttribute EXCITED       = new NarratorAttribute().withExaggeration(.7f).withCfgWeight(.3f).withTemperature(1f)/*.withVoice("chatterbox")*/;
    public static final String            NEW_MILESTONE = "New Milestone-";
    public static final String            NEW_STORY     = "New Story-";
    public static final String            NEW_TASK      = "New Task-";
    public static final NarratorAttribute NORMAL        = new NarratorAttribute().withExaggeration(.5f).withCfgWeight(.5f).withTemperature(1f)/*.withVoice("chatterbox")*/;
    @Autowired
    AboutViewTester aboutViewTester;
    @Autowired
    private AvailabilityListViewTester availabilityListViewTester;
    @Autowired
    private TaskRepository taskRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private FeatureListViewTester      featureListViewTester;
    private String                     featureName;
    @Autowired
    private LocationListViewTester     locationListViewTester;
    @Autowired
    private OffDayListViewTester       offDayListViewTester;
    @Autowired
    private ProductListViewTester      productListViewTester;
    private String                     productName;
    @Autowired
    private HumanizedSeleniumHandler   seleniumHandler;
    @Autowired
    private SprintListViewTester       sprintListViewTester;
    private String                     sprintName;
    @Autowired
    private TaskListViewTester         taskListViewTester;
    @Autowired
    private UserListViewTester         userListViewTester;
    @Autowired
    private VersionListViewTester      versionListViewTester;
    private String                     versionName;

    @BeforeAll
    static void beforeAll() {
        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
        video.setVersion(3);
        video.setTitle("10 Stories and Tasks in Kassandra");
        video.setDescription("Today we're going to learn about Stories and Tasks in Kassandra. A story is basically a container for a list of Tasks. Tasks represent the work we plan including the estimation for the effort. This is essential for accurate sprint planning and capacity calculations.");
    }

    @ParameterizedTest
    @MethodSource("de.bushnaq.abdalla.kassandra.ui.RandomCases#emptyRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void createVideo(RandomCase randomCase, TestInfo testInfo) throws Exception {
        seleniumHandler.setWindowSize(InstructionVideo.VIDEO_WIDTH, InstructionVideo.VIDEO_HEIGHT);
        //generate the users
        TestInfoUtil.setTestMethod(testInfo, testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(this.getClass().getName(), testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
        generateProductsIfNeeded(testInfo, randomCase);

        productName = "Jupiter";
        versionName = "1.0.0";
        featureName = "Property request api";
        sprintName  = "Minimum Viable Product";
        Product product = peg.addProduct(productName);
        Version version = peg.addVersion(product, versionName);
        Feature feature = peg.addFeature(version, featureName);
        Sprint  sprint  = peg.addSprint(feature, sprintName);

        Narrator paul  = createIntroductionNarrator("tts/" + testInfo.getTestClass().get().getSimpleName());
        Narrator grace = createIntroductionNarrator("tts/" + testInfo.getTestClass().get().getSimpleName(), "grace");
        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, null, null);
        productListViewTester.switchToProductListView();


        // Demo the natural language search capabilities
        productListViewTester.selectProduct(productName);
        versionListViewTester.selectVersion(versionName);
        featureListViewTester.selectFeature(featureName);
        sprintListViewTester.clickInMenu(SprintListView.SPRINT_GRID_CONFIG_BUTTON_PREFIX, sprintName);
        seleniumHandler.waitForElementToBeClickable(Backlog.EDIT_BUTTON_ID);

        HumanizedSeleniumHandler.setHumanize(true);
        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.VIDEO_SUBTITLE);
        startRecording();
        paul.pause(3000);
        paul.narrateAsync(NORMAL, "Hi everyone, Christopher Paul here from kassandra.org. Today we're going to learn about Stories and Tasks in Kassandra. A story is basically a container for a list of Tasks. Tasks represent the work we plan including the estimation for the effort. This is essential for accurate sprint planning and capacity calculations.");
        seleniumHandler.hideOverlay();

        int    orderId        = 0;
        String milestone1Name = NEW_MILESTONE + orderId++;
        String story1Name     = NEW_STORY + orderId++;
        String task11Name     = NEW_TASK + orderId++;
        String task12Name     = NEW_TASK + orderId++;
        String task13Name     = NEW_TASK + orderId++;
        String story2Name     = NEW_STORY + orderId++;
        String task21Name     = NEW_TASK + orderId++;
        String task22Name     = NEW_TASK + orderId++;
        String task23Name     = NEW_TASK + orderId++;

        //---------------------------------------------------------------------------------------..
        // Tasks Page
        //---------------------------------------------------------------------------------------..
        paul.narrate(NORMAL, "Lets start by adding a milestone that will fix the starting point of our sprint.").pause();

        paul.narrate(NORMAL, "Select the Create Milestone button...");
        seleniumHandler.click(Backlog.ADD_BUTTON_ID);
        seleniumHandler.click(Backlog.CREATE_MILESTONE_BUTTON_ID);
        seleniumHandler.ensureIsInList(TaskGrid.TASK_GRID_NAME_PREFIX, milestone1Name);

        String graceMartin = "Grace Martin";
        final LocalDateTime startDateTime = LocalDateTime.of(2025, 8, 18, 8, 0);
        {
            //first story
            paul.narrate(NORMAL, "Lets also create a story. We use stories as containers for the actual work items called tasks.");
            seleniumHandler.click(Backlog.ADD_BUTTON_ID);
            seleniumHandler.click(Backlog.CREATE_STORY_BUTTON_ID);
            seleniumHandler.ensureIsInList(TaskGrid.TASK_GRID_NAME_PREFIX, story1Name);

            paul.narrate(NORMAL, "You can see that all the new created items are always added to the end of our table.").pause();

            paul.narrateAsync(NORMAL, "Lets create 3 additional tasks as work units for our first sprint.");
            seleniumHandler.click(Backlog.ADD_BUTTON_ID);
            seleniumHandler.click(Backlog.CREATE_TASK_BUTTON_ID);
            seleniumHandler.ensureIsInList(TaskGrid.TASK_GRID_NAME_PREFIX, task11Name);

            seleniumHandler.click(Backlog.ADD_BUTTON_ID);
            seleniumHandler.click(Backlog.CREATE_TASK_BUTTON_ID);
            seleniumHandler.ensureIsInList(TaskGrid.TASK_GRID_NAME_PREFIX, task12Name);

            seleniumHandler.click(Backlog.ADD_BUTTON_ID);
            seleniumHandler.click(Backlog.CREATE_TASK_BUTTON_ID);
            seleniumHandler.ensureIsInList(TaskGrid.TASK_GRID_NAME_PREFIX, task13Name);

            paul.narrate(NORMAL, "If you look carefully, you will notice that all three tasks have been assigned to the story.").pause();
            paul.narrate(NORMAL, "The story is the parent of these tasks.").pause();
            paul.narrate(NORMAL, "Kassandra does that automatically. All three tasks also are automatically assigned to myself.").pause();

            //edit
            paul.narrate(NORMAL, "Select the edit button to change to whole table into edit mode...").pause();
            paul.pauseIfDisabled(200);
            seleniumHandler.click(Backlog.EDIT_BUTTON_ID);

            paul.narrate(NORMAL, "We can now edit all valid milestone, story or task cells.").pause();
            paul.narrate(NORMAL, "Lets give the milestone a name and fixed start date and time. We want our developers to start working first thing Monday morning.");
            paul.narrate(NORMAL, "Start is a short and descriptive name.");
            seleniumHandler.waitForPageLoaded();
            paul.pauseIfDisabled(200);
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_NAME_PREFIX + milestone1Name, "Start");
            paul.narrate(NORMAL, "Monday morning would be 8 AM.");
            seleniumHandler.setCheckCheckbox(TaskGrid.TASK_GRID_MANUALLY_SCHEDULED_PREFIX + milestone1Name, true);
            seleniumHandler.setDateTimePickerValue(TaskGrid.TASK_GRID_START_PREFIX + milestone1Name, startDateTime);

            paul.narrate(NORMAL, "Our first Story is all about the API.");
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_NAME_PREFIX + story1Name, "Config api implementation");

            paul.narrate(NORMAL, "We need a API controller.");
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_NAME_PREFIX + task11Name, "create controller");
            paul.narrate(NORMAL, "But, as i am not a developer, we will assign these tasks to a developer.");
            paul.narrate(NORMAL, "Lets assign it to Grace.");
            seleniumHandler.setComboBoxValue(TaskGrid.TASK_GRID_ASSIGNED_PREFIX + task11Name, graceMartin);

            paul.narrate(NORMAL, "Next we need to document our API.");
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_NAME_PREFIX + task12Name, "api documentation");
            seleniumHandler.setComboBoxValue(TaskGrid.TASK_GRID_ASSIGNED_PREFIX + task12Name, graceMartin);

            paul.narrate(NORMAL, "Never forget error handling.");
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_NAME_PREFIX + task13Name, "api error handling");
            seleniumHandler.setComboBoxValue(TaskGrid.TASK_GRID_ASSIGNED_PREFIX + task13Name, graceMartin);

            seleniumHandler.click(Backlog.SAVE_BUTTON_ID);
            story1Name = "Config api implementation";
            task11Name = "create controller";
            task12Name = "api documentation";
            task13Name = "api error handling";


            paul.narrate(NORMAL, "For every task we need to estimate minimum and maximum effort in person hours. This usually something a developer would do. So lets ask Grace to help us with that.");
            paul.narrate(NORMAL, "Grace, can you please take over and estimate the effort for your tasks?");
            grace.narrate(NORMAL, "Sure, Christopher! Let me take over.").pause();
            grace.narrate(NORMAL, "Lets got to edit mode.");

            seleniumHandler.click(Backlog.EDIT_BUTTON_ID);
            seleniumHandler.waitForPageLoaded();
            grace.pause(500);// for debugging purposes only, has an effect if narrator is set to silent

            grace.narrateAsync(NORMAL, "Lets set minimum to 4 hours and maximum to 6 hours.");
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_MIN_EST_PREFIX + task11Name, "4h");
            grace.narrate(NORMAL, "If we do not define the maximum, Kassandra will use the minimum instead.");
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_MAX_EST_PREFIX + task11Name, "6h");

            grace.narrateAsync(NORMAL, "Lets set minimum to 2 hours and maximum to 3 hours.");
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_MIN_EST_PREFIX + task12Name, "2h");
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_MAX_EST_PREFIX + task12Name, "3h");

            grace.narrateAsync(NORMAL, "Lets set minimum to 5 hours and maximum to 7 hours.");
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_MIN_EST_PREFIX + task13Name, "5h");
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_MAX_EST_PREFIX + task13Name, "7h");

            seleniumHandler.click(Backlog.SAVE_BUTTON_ID);
        }


        {
            // second story
            paul.narrate(NORMAL, "Lets create another story.");
            seleniumHandler.click(Backlog.ADD_BUTTON_ID);
            seleniumHandler.click(Backlog.CREATE_STORY_BUTTON_ID);
            seleniumHandler.ensureIsInList(TaskGrid.TASK_GRID_NAME_PREFIX, story2Name);

            seleniumHandler.click(Backlog.ADD_BUTTON_ID);
            seleniumHandler.click(Backlog.CREATE_TASK_BUTTON_ID);
            seleniumHandler.ensureIsInList(TaskGrid.TASK_GRID_NAME_PREFIX, task21Name);

            seleniumHandler.click(Backlog.ADD_BUTTON_ID);
            seleniumHandler.click(Backlog.CREATE_TASK_BUTTON_ID);
            seleniumHandler.ensureIsInList(TaskGrid.TASK_GRID_NAME_PREFIX, task22Name);

            seleniumHandler.click(Backlog.ADD_BUTTON_ID);
            seleniumHandler.click(Backlog.CREATE_TASK_BUTTON_ID);
            seleniumHandler.ensureIsInList(TaskGrid.TASK_GRID_NAME_PREFIX, task23Name);
            paul.narrate(NORMAL, "Have you noticed that the new tasks have been assigned to Grace automatically?").pause();
            paul.narrate(NORMAL, "Kassandra uses the assigned user of a previous task. In case there is no previous task, it will use the logged in user.").pause();

            //edit
            seleniumHandler.click(Backlog.EDIT_BUTTON_ID);
            seleniumHandler.waitForPageLoaded();
            paul.pause(500);// for debugging purposes only, has an effect if narrator is set to silent

            seleniumHandler.setTextField(TaskGrid.TASK_GRID_NAME_PREFIX + story2Name, "Config persistence implementation");

            seleniumHandler.setTextField(TaskGrid.TASK_GRID_NAME_PREFIX + task21Name, "create repository");

            seleniumHandler.setTextField(TaskGrid.TASK_GRID_NAME_PREFIX + task22Name, "schema documentation");

            seleniumHandler.setTextField(TaskGrid.TASK_GRID_NAME_PREFIX + task23Name, "persistence error handling");

            seleniumHandler.click(Backlog.SAVE_BUTTON_ID);
            story2Name = "Config persistence implementation";
            task21Name = "create repository";
            task22Name = "schema documentation";
            task23Name = "persistence error handling";


            paul.narrate(NORMAL, "Grace, can you take over again?");
            grace.narrate(NORMAL, "Let me take over.").pause();
            grace.narrate(NORMAL, "Edit mode...");

            seleniumHandler.click(Backlog.EDIT_BUTTON_ID);
            seleniumHandler.waitForPageLoaded();
            grace.pause(500);// for debugging purposes only, has an effect if narrator is set to silent

            seleniumHandler.setMoveMouse(false);
            grace.narrate(NORMAL, "I will need minimum 4 hours.").pause();
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_MIN_EST_PREFIX + task21Name, "4h");
            grace.narrate(NORMAL, "We can also navigate to the next field by pressing the tab key.").pause();
            seleniumHandler.showTransientTitle("Tab");
            seleniumHandler.sendKeys(TaskGrid.TASK_GRID_MIN_EST_PREFIX + task21Name, "\t");
            grace.pause();
            grace.narrate(NORMAL, "Maximum is about  6 hours.").pause();
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_MAX_EST_PREFIX + task21Name, "6h");
            seleniumHandler.setMoveMouse(true);

            grace.narrateAsync(NORMAL, "Lets set minimum to 2 hours and maximum to 3 hours.");
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_MIN_EST_PREFIX + task22Name, "2h");
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_MAX_EST_PREFIX + task22Name, "3h");

            grace.narrateAsync(NORMAL, "Lets set minimum to 5 hours and maximum to 7 hours.");
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_MIN_EST_PREFIX + task23Name, "5h");
            seleniumHandler.setTextField(TaskGrid.TASK_GRID_MAX_EST_PREFIX + task23Name, "7h");

            seleniumHandler.click(Backlog.SAVE_BUTTON_ID);
        }


        seleniumHandler.waitForElementToBeClickable(Backlog.EDIT_BUTTON_ID);
        List<TaskDAO> savedTasks = taskRepository.findBySprintId(sprint.getId());
        assertEquals(9, savedTasks.size(), "The sprint should contain one milestone, two stories, and six tasks");

        TaskDAO savedMilestone = taskNamed(savedTasks, "Start");
        assertTrue(savedMilestone.isMilestone());
        assertEquals(startDateTime, savedMilestone.getStart());

        TaskDAO savedStory1 = taskNamed(savedTasks, story1Name);
        TaskDAO savedStory2 = taskNamed(savedTasks, story2Name);
        TaskDAO savedTask11 = taskNamed(savedTasks, task11Name);
        TaskDAO savedTask12 = taskNamed(savedTasks, task12Name);
        TaskDAO savedTask13 = taskNamed(savedTasks, task13Name);
        TaskDAO savedTask21 = taskNamed(savedTasks, task21Name);
        TaskDAO savedTask22 = taskNamed(savedTasks, task22Name);
        TaskDAO savedTask23 = taskNamed(savedTasks, task23Name);

        assertEquals(savedStory1.getId(), savedTask11.getParentTaskId());
        assertEquals(savedStory1.getId(), savedTask12.getParentTaskId());
        assertEquals(savedStory1.getId(), savedTask13.getParentTaskId());
        assertEquals(savedStory2.getId(), savedTask21.getParentTaskId());
        assertEquals(savedStory2.getId(), savedTask22.getParentTaskId());
        assertEquals(savedStory2.getId(), savedTask23.getParentTaskId());

        assertEquals(Duration.ofHours(4), savedTask11.getMinEstimate());
        assertEquals(Duration.ofHours(6), savedTask11.getMaxEstimate());
        assertEquals(Duration.ofHours(2), savedTask12.getMinEstimate());
        assertEquals(Duration.ofHours(3), savedTask12.getMaxEstimate());
        assertEquals(Duration.ofHours(5), savedTask13.getMinEstimate());
        assertEquals(Duration.ofHours(7), savedTask13.getMaxEstimate());
        assertEquals(Duration.ofHours(4), savedTask21.getMinEstimate());
        assertEquals(Duration.ofHours(6), savedTask21.getMaxEstimate());
        assertEquals(Duration.ofHours(2), savedTask22.getMinEstimate());
        assertEquals(Duration.ofHours(3), savedTask22.getMaxEstimate());
        assertEquals(Duration.ofHours(5), savedTask23.getMinEstimate());
        assertEquals(Duration.ofHours(7), savedTask23.getMaxEstimate());

        var savedGrace = userRepository.findByName(graceMartin)
                .orElseThrow(() -> new AssertionError("Grace Martin should exist in the test fixture"));
        List.of(savedTask11, savedTask12, savedTask13, savedTask21, savedTask22, savedTask23)
                .forEach(task -> assertEquals(savedGrace.getId(), task.getResourceId(), task.getName() + " should be assigned to Grace Martin"));

        paul.narrate(NORMAL, "We want our story to depend on our milestone. The story can only start after the milestone.").pause();
        paul.narrate(NORMAL, "Defining such a dependency between a task or story to other tasks or stories can be done in 3 different ways...");


        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.COPYLEFT_SUBTITLE);
        seleniumHandler.waitUntilBrowserClosed(5000);
    }

    private TaskDAO taskNamed(List<TaskDAO> tasks, String name) {
        return tasks.stream()
                .filter(task -> name.equals(task.getName()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Task was not persisted: " + name));
    }

}
