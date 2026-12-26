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
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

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
                "spring.security.basic.enabled=false"// Disable basic authentication for these tests
        }
)
@AutoConfigureMockMvc
@AutoConfigureTestRestTemplate
public class V12StoryAndTaskRelationsIntroductionVideoIT extends AbstractIntroductionVideo {
    public static final NarratorAttribute EXCITED = new NarratorAttribute().withExaggeration(.7f).withCfgWeight(.3f).withTemperature(1f)/*.withVoice("chatterbox")*/;
    public static final NarratorAttribute NORMAL  = new NarratorAttribute().withExaggeration(.5f).withCfgWeight(.5f).withTemperature(1f)/*.withVoice("chatterbox")*/;
    @Autowired
    AboutViewTester aboutViewTester;
    @Autowired
    private FeatureListViewTester featureListViewTester;
    private String                featureName;
    User graceMartin;
    @Autowired
    private ProductListViewTester    productListViewTester;
    private String                   productName;
    @Autowired
    private HumanizedSeleniumHandler seleniumHandler;
    @Autowired
    private SprintListViewTester     sprintListViewTester;
    private String                   sprintName;
    Task startMilestone;
    private Task                  story1;
    private Task                  story2;
    private Task                  story3;
    private Task                  task11;
    private Task                  task12;
    private Task                  task13;
    private Task                  task21;
    private Task                  task22;
    private Task                  task23;
    private Task                  task31;
    private Task                  task32;
    private Task                  task33;
    @Autowired
    private VersionListViewTester versionListViewTester;
    private String                versionName;

    @BeforeAll
    static void beforeAll() {
        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
        video.setVersion(3);
        video.setTitle("12 Story and Task Relations in Kassandra");
        video.setDescription("Today we're going to learn about task and story dependencies. Dependencies let you define relationships between tasks and stories, ensuring that one task can only start after another task is finished. This is crucial for managing complex workflows and project schedules.");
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

        Narrator paul = createIntroductionNarrator("tts/" + testInfo.getTestClass().get().getSimpleName());
        //seleniumHandler.getAndCheck("http://localhost:" + "8080" + "/ui/" + LoginView.ROUTE);
        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, null, null);
        productListViewTester.switchToProductListView();

        // navigate to the sprint's task list view
        productListViewTester.selectProduct(productName);
        versionListViewTester.selectVersion(versionName);
        featureListViewTester.selectFeature(featureName);
        sprintListViewTester.clickInMenu(SprintListView.SPRINT_GRID_CONFIG_BUTTON_PREFIX, sprintName);
        seleniumHandler.waitForElementToBeClickable(Backlog.EDIT_BUTTON_ID);

        HumanizedSeleniumHandler.setHumanize(true);
        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.VIDEO_SUBTITLE);
        startRecording();
        paul.pause(3000);
        paul.narrateAsync(NORMAL, "Hi everyone, Christopher Paul here from kassandra.org. Today we're going to learn about task and story dependencies. Dependencies let you define relationships between tasks and stories, ensuring that one task can only start after another task is finished. This is crucial for managing complex workflows and project schedules.");
        seleniumHandler.hideOverlay();

        //---------------------------------------------------------------------------------------
        // Introduction to Dependencies
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "Let's look at our current sprint. We have three stories: Config API implementation, Config persistence implementation, and Config security implementation. Each story has its own tasks.");
        paul.pause(1000);

        paul.narrate(NORMAL, "We also have a milestone that is manually scheduled to start next week. But all stories are ignoring that.");
        paul.narrate(NORMAL, "Lets add a relation from teach story to ensure they can only start after the Start milestone.");


        //---------------------------------------------------------------------------------------
        // Creating Story Dependencies to milestone
        //---------------------------------------------------------------------------------------

        seleniumHandler.setMouseMoveStepsMultiplier(2.0);
        seleniumHandler.setMouseMoveDelayMultiplier(2);

        paul.narrate(NORMAL, "To create a dependency, we hold down the Control key and drag one task or story onto another. Let's make the API story depend on the Start milestone.");
        paul.narrate(NORMAL, "First, I'll hold down Control and drag the API story onto the milestone.");
        seleniumHandler.dragAndDropWithControl(TaskGrid.TASK_GRID_NAME_PREFIX + story1.getName(), TaskGrid.TASK_GRID_NAME_PREFIX + startMilestone.getName());
        paul.pauseIfDisabled(1000);
        paul.pause(1500);

        paul.narrate(NORMAL, "Notice in the Dependency column, the API story now shows the ID of the start milestone. This means the API story can only start after the milestone.");
        paul.narrate(NORMAL, "The Gantt chart was also update automatically and now shows that the story starts after the milestone. We can even see a small arrow representing the dependency.");
        paul.pause(1500);

        paul.narrate(NORMAL, "Now lets do that for the 2 other stories too.");
        seleniumHandler.dragAndDropWithControl(TaskGrid.TASK_GRID_NAME_PREFIX + story2.getName(), TaskGrid.TASK_GRID_NAME_PREFIX + startMilestone.getName());
        paul.pauseIfDisabled(1000);
        paul.pause(1500);
        paul.narrate(NORMAL, "The second story is now also dependent on the milestone, but as you can see in teh Gantt chart, it starts later, it actually starts after the first story. The reason for that is that all tasks in both stories are assigned to the same resource, 'Grace', and Grace can only work at one task at a time, so Kassandra schedules the tasks accordingly.");

        seleniumHandler.dragAndDropWithControl(TaskGrid.TASK_GRID_NAME_PREFIX + story3.getName(), TaskGrid.TASK_GRID_NAME_PREFIX + startMilestone.getName());
        paul.pauseIfDisabled(1000);
        paul.pause(1500);

        //---------------------------------------------------------------------------------------
        // Creating Task Dependencies
        //---------------------------------------------------------------------------------------


        paul.narrate(NORMAL, "We can also create dependencies between individual tasks. Let's say we need to create the controller before we can write the API documentation.");
        seleniumHandler.dragAndDropWithControl(TaskGrid.TASK_GRID_NAME_PREFIX + task12.getName(), TaskGrid.TASK_GRID_NAME_PREFIX + task11.getName());
        paul.pauseIfDisabled(1000);
        paul.pause(1500);
        paul.narrate(NORMAL, "Perfect! Now the API documentation task depends on the create controller task.");
        paul.pause(1000);

        //---------------------------------------------------------------------------------------
        // Cross-Story Dependencies
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "Dependencies can even cross story boundaries. Let's say the security audit task depends on the API error handling task being complete.");

        paul.narrate(NORMAL, "I'll hold Control and drag the security audit task from the security story onto the API error handling task in the API story.");
        seleniumHandler.dragAndDropWithControl(TaskGrid.TASK_GRID_NAME_PREFIX + task33.getName(), TaskGrid.TASK_GRID_NAME_PREFIX + task13.getName());
        paul.pauseIfDisabled(1000);
        paul.pause(1500);

        paul.narrate(NORMAL, "Excellent! Now the security audit won't start until the API error handling is complete. This gives us a clear path through our work.");
        paul.pause(1000);
        assertTrue(predecessorIds(peg.taskApi.getById(task33.getId())).contains(task13.getId()),
                "The security audit should depend on API error handling before the dependency is removed");

        //---------------------------------------------------------------------------------------
        // Removing Dependencies
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "What if we need to remove a dependency? It's just as easy. We simply hold Control and drag the task onto the same predecessor again. It acts like a toggle.");

        paul.narrate(NORMAL, "Let's remove the dependency between the security audit and API error handling.");
        seleniumHandler.dragAndDropWithControl(TaskGrid.TASK_GRID_NAME_PREFIX + task33.getName(), TaskGrid.TASK_GRID_NAME_PREFIX + task13.getName());
        paul.pauseIfDisabled(1000);
        paul.pause(1500);

        paul.narrate(NORMAL, "See? The dependency is gone. The Dependency column for the security audit task is now empty again.");
        paul.pause(1000);

        //---------------------------------------------------------------------------------------
        // Multiple Dependencies
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "Tasks can have multiple dependencies. Let's make the security implementation story depend on both the API and persistence stories.");

        paul.narrate(NORMAL, "I'll add a dependency from the security story to the API story.");
        seleniumHandler.dragAndDropWithControl(TaskGrid.TASK_GRID_NAME_PREFIX + story3.getName(), TaskGrid.TASK_GRID_NAME_PREFIX + story1.getName());
        paul.pauseIfDisabled(1000);
        paul.pause(1500);

        paul.narrate(NORMAL, "And now I'll add another dependency from the security story to the persistence story.");
        seleniumHandler.dragAndDropWithControl(TaskGrid.TASK_GRID_NAME_PREFIX + story3.getName(), TaskGrid.TASK_GRID_NAME_PREFIX + story2.getName());
        paul.pauseIfDisabled(1000);
        paul.pause(1500);

        paul.narrate(NORMAL, "Perfect! Now the security story has two dependencies. It can only start once both the API and persistence stories are complete. This is really powerful for managing complex project dependencies.");
        paul.pause(1500);

        List<Task> savedTasks = peg.taskApi.getAll(sprint.getId());
        Task savedStory1 = taskNamed(savedTasks, story1.getName());
        Task savedStory2 = taskNamed(savedTasks, story2.getName());
        Task savedStory3 = taskNamed(savedTasks, story3.getName());
        Task savedTask12 = taskNamed(savedTasks, task12.getName());
        Task savedTask33 = taskNamed(savedTasks, task33.getName());

        assertEquals(Set.of(startMilestone.getId()), predecessorIds(savedStory1));
        assertEquals(Set.of(startMilestone.getId()), predecessorIds(savedStory2));
        assertEquals(Set.of(startMilestone.getId(), story1.getId(), story2.getId()), predecessorIds(savedStory3));
        assertEquals(Set.of(task11.getId()), predecessorIds(savedTask12));
        assertFalse(predecessorIds(savedTask33).contains(task13.getId()), "Toggling the cross-story task dependency off should remove it");

        paul.narrate(NORMAL, "And that's all there is to managing task and story dependencies in Kassandra! Remember, hold Control and drag to create or remove dependencies. This feature helps you build realistic project schedules and ensures work happens in the right order. Thanks for watching!");
        paul.pause(1000);

        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.COPYLEFT_SUBTITLE);
        seleniumHandler.waitUntilBrowserClosed(5000);
    }

    private Task taskNamed(List<Task> tasks, String name) {
        return tasks.stream()
                .filter(task -> name.equals(task.getName()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Task was not persisted: " + name));
    }

    private Set<UUID> predecessorIds(Task task) {
        return task.getPredecessors().stream()
                .map(Relation::getPredecessorId)
                .collect(Collectors.toSet());
    }

    private Sprint generateData() {
        productName = "Jupiter";
        versionName = "1.0.0";
        featureName = "Property request api";
        sprintName  = "Minimum Viable Product";
        Product product = peg.addProduct(productName);
        Version version = peg.addVersion(product, versionName);
        Feature feature = peg.addFeature(version, featureName);
        Sprint  sprint  = peg.addSprint(feature, sprintName);

        User christopherPaul = peg.userApi.getByEmail("christopher.paul@kassandra.org").get();
        graceMartin = peg.userApi.getByEmail("grace.martin@kassandra.org").get();
        {
            LocalDateTime startDateTime = LocalDateTime.parse("2025-08-18T08:00");
            startMilestone = peg.addTask(sprint, null, "Start", startDateTime, Duration.ZERO, null, null, null, TaskMode.MANUALLY_SCHEDULED, true);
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
