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

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.ui.component.EmptyState;
import de.bushnaq.abdalla.kassandra.ui.component.TaskGrid;
import de.bushnaq.abdalla.kassandra.ui.dialog.FeatureDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.ProductDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.SprintDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.VersionDialog;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.ui.util.ChartIds;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.util.AboutViewTester;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pages without data say what to do first, and lead a new user to the first task.
 */
@Tag("IntegrationUiTest")
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {"server.port=${test.server.port:0}", "spring.security.basic.enabled=false"}
)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class EmptyPagesIT extends AbstractKeycloakUiTestUtil {
    private static final String FIRST_ACTION = EmptyState.ID_ACTION_PREFIX + 1;
    @Autowired
    private AboutViewTester          aboutViewTester;
    @Autowired
    private HumanizedSeleniumHandler seleniumHandler;

    private void createEntry(String nameField, String name, String confirmButton) {
        seleniumHandler.click(FIRST_ACTION);
        seleniumHandler.setTextField(nameField, name);
        seleniumHandler.closeDialog(confirmButton);
    }

    private Sprint createSprint(Feature feature, String name, int start, int end) {
        Sprint sprint = new Sprint();
        sprint.setName(name);
        sprint.setFeatureId(feature.getId());
        sprint.setStatus(Status.CREATED);
        sprint.setStart(ParameterOptions.getLocalNow().plusDays(start));
        sprint.setEnd(ParameterOptions.getLocalNow().plusDays(end));
        return peg.sprintApi.persist(sprint);
    }

    private boolean isPrimary(String id) {
        return String.valueOf(seleniumHandler.findElement(By.id(id)).getDomAttribute("theme")).contains("primary");
    }

    private boolean isShown(String id) {
        return seleniumHandler.getDriver().findElements(By.id(id)).stream().anyMatch(WebElement::isDisplayed);
    }

    private void open(String address) {
        seleniumHandler.getAndCheck("http://localhost:" + allocatedPort + "/ui/" + address);
    }

    private void waitForMessage(String title) {
        seleniumHandler.waitUntil(ExpectedConditions.textToBePresentInElementLocated(By.id(EmptyState.ID), title));
        String folder = System.getProperty("empty.pages.pictures");
        if (folder != null) {
            seleniumHandler.waitForPageLoaded(400);
            seleniumHandler.takeScreenShot(folder + "/" + title.replaceAll("[^A-Za-z0-9]+", "-") + ".png");
        }
    }

    /**
     * The buttons of the messages are enough to get from an empty installation to a plan with a task.
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void leadsFromAnEmptyInstallationToTheFirstTask() throws Exception {
        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, null, null);
        open(MyWork.ROUTE);
        waitForMessage("You have no open task in a running sprint");
        open(SprintBoard.ROUTE);
        waitForMessage("No sprint is running");
        open(SprintPlan.ROUTE);
        waitForMessage("There is no sprint to plan");
        open("sprint-overview");
        waitForMessage("There is no sprint to show");
        open(AllSprintsList.ROUTE);
        waitForMessage("There are no sprints yet");
        assertFalse(isShown(AllSprintsList.SPRINT_GRID));
        open(AllSprintsTimeline.ROUTE);
        waitForMessage("There are no sprints yet");
        assertFalse(isShown(AllSprintsTimeline.OVERVIEW_CONTAINER_ID), "An empty calendar does not help");
        assertFalse(isShown(AbstractSprintsPage.CREATE_SPRINT_BUTTON), "A sprint needs a feature");

        seleniumHandler.click(FIRST_ACTION);
        waitForMessage("Create your first product");
        assertFalse(isPrimary(Products.CREATE_PRODUCT_BUTTON), "Only one button has the strong color");
        createEntry(ProductDialog.PRODUCT_NAME_FIELD, "Jupiter", ProductDialog.CONFIRM_BUTTON);
        waitForMessage("Next, add a version to Jupiter");
        createEntry(VersionDialog.VERSION_NAME_FIELD, "1.0.0", VersionDialog.CONFIRM_BUTTON);
        waitForMessage("Next, add a feature to 1.0.0");
        createEntry(FeatureDialog.FEATURE_NAME_FIELD, "Property API", FeatureDialog.CONFIRM_BUTTON);
        waitForMessage("Next, add a sprint to Property API");
        open(AllSprintsTimeline.ROUTE);
        waitForMessage("Create your first sprint");
        open(Products.ROUTE);
        waitForMessage("Next, add a sprint to Property API");
        createEntry(SprintDialog.SPRINT_NAME_FIELD, "Sydney", SprintDialog.CONFIRM_BUTTON);

        // The new sprint opens in its plan
        waitForMessage("Add the first story");
        assertFalse(isPrimary(SprintPlan.START_BUTTON_ID), "An empty sprint should not be started");
        assertFalse(isShown(SprintPlan.GANTT_CHART_CONTAINER_ID));
        Sprint sprint = peg.sprintApi.getAll().stream().filter(entry -> "Sydney".equals(entry.getName())).findFirst().orElseThrow();
        open("sprint-overview?sprint=" + sprint.getId());
        waitForMessage("This sprint has no dates yet");
        open(AllSprintsTimeline.ROUTE);
        seleniumHandler.waitUntil(ExpectedConditions.textToBePresentInElementLocated(By.id(AllSprintsTimeline.UNDATED_ID), "Sydney"));
        assertFalse(isShown(EmptyState.ID));
        assertTrue(isPrimary(AbstractSprintsPage.CREATE_SPRINT_BUTTON));

        open(SprintPlan.ROUTE + "?sprint=" + sprint.getId());
        waitForMessage("Add the first story");
        seleniumHandler.click(FIRST_ACTION);
        seleniumHandler.ensureIsInList(TaskGrid.TASK_GRID_NAME_PREFIX, "New Story-0");
        assertFalse(isShown(EmptyState.ID));
        assertTrue(isPrimary(SprintPlan.ADD_BUTTON_ID), "A story alone is not yet work");
        seleniumHandler.click(SprintPlan.ADD_BUTTON_ID);
        seleniumHandler.click(SprintPlan.CREATE_TASK_BUTTON_ID);
        seleniumHandler.ensureIsInList(TaskGrid.TASK_GRID_NAME_PREFIX, "New Task-1");
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_CHART);
        assertTrue(isPrimary(SprintPlan.START_BUTTON_ID));
        assertFalse(isPrimary(SprintPlan.ADD_BUTTON_ID));

        // An estimate looks as it was typed
        seleniumHandler.click(SprintPlan.EDIT_BUTTON_ID);
        seleniumHandler.setTextField(TaskGrid.TASK_GRID_MIN_EST_PREFIX + "New Task-1", "8h");
        seleniumHandler.setTextField(TaskGrid.TASK_GRID_MAX_EST_PREFIX + "New Task-1", "1d 4h");
        seleniumHandler.click(SprintPlan.SAVE_BUTTON_ID);
        seleniumHandler.waitForElementToBeClickable(SprintPlan.EDIT_BUTTON_ID);
        seleniumHandler.waitUntil(ExpectedConditions.textToBePresentInElementLocated(By.id(SprintPlan.TASK_GRID_ID), "8h"));
        assertTrue(seleniumHandler.findElement(By.id(SprintPlan.TASK_GRID_ID)).getText().contains("1d 4h"));
        List<Task> tasks = peg.taskApi.getAll(sprint.getId()).stream().filter(Task::isTask).toList();
        assertEquals(480, tasks.getFirst().getMinEstimate().toMinutes());
    }

    /**
     * The timeline shows the whole name of a short sprint next to it, also if another sprint starts soon after it.
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void timelineShowsTheNamesOfShortSprints() throws Exception {
        Feature feature = peg.addFeature(peg.addVersion(peg.addProduct("Short product"), "1.0.0"), "Short feature");
        List<Sprint> sprints = List.of(createSprint(feature, "Amsterdam", 6, 9), createSprint(feature, "Bratislava", 10, 12),
                createSprint(feature, "Copenhagen", 13, 15), createSprint(feature, "Reykjavik", 60, 62));
        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, null, null);
        open(AllSprintsTimeline.ROUTE);
        seleniumHandler.waitForChartRendered(ChartIds.SPRINTS_OVERVIEW_CHART);
        for (Sprint sprint : sprints) {
            // The chart draws itself again as soon as it knows its size, which replaces the names
            seleniumHandler.waitUntil(ExpectedConditions.textToBe(By.cssSelector(".sprint-name-outside[data-sprint-id='" + sprint.getId() + "']"), sprint.getName()));
        }
        String folder = System.getProperty("empty.pages.pictures");
        if (folder != null) {
            seleniumHandler.takeScreenShot(folder + "/short-names.png");
        }
    }
}
