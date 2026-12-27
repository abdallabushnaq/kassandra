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

package de.bushnaq.abdalla.kassandra.ui.view;

import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.dto.Worklog;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.FilterBar;
import de.bushnaq.abdalla.kassandra.ui.component.MergedScrumBoard;
import de.bushnaq.abdalla.kassandra.ui.component.PageFilter;
import de.bushnaq.abdalla.kassandra.ui.component.SearchDialog;
import de.bushnaq.abdalla.kassandra.ui.component.TaskCard;
import de.bushnaq.abdalla.kassandra.ui.dialog.TaskDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.WorklogDialog;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.util.AboutViewTester;
import de.bushnaq.abdalla.kassandra.ui.view.util.ProductListViewTester;
import de.bushnaq.abdalla.util.date.DateUtil;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.interactions.Actions;
import org.openqa.selenium.support.ui.ExpectedConditions;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Test class for the ActiveSprints view.
 * <p>
 * Tests that the active sprints view opens with sprint data.
 * </p>
 *
 * @author Abdalla Bushnaq
 * @version 1.0
 * @since 2025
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
@Slf4j
public class ActiveSprintsIT extends AbstractKeycloakUiTestUtil {

    @Autowired
    AboutViewTester aboutViewTester;
    private String                   featureName;
    @Autowired
    private ProductListViewTester    productListViewTester;
    private String                   productName;
    @Autowired
    private HumanizedSeleniumHandler seleniumHandler;
    private String                   sprintName;
    private Task                     story1;
    private Task                     story2;
    private Task                     task11;
    private Task                     task12;
    private Task                     task13;
    private Task                     task21;
    private Task                     task22;
    private Task                     task23;
    private String                   versionName;

    private Sprint generateData() {
        productName = "Jupiter";
        versionName = "1.0.0";
        featureName = "Property request api";
        sprintName  = "Sprint 1";

        peg.addRandomUsers(10);
        Product product = peg.addProduct(productName);
        Version version = peg.addVersion(product, versionName);
        Feature feature = peg.addFeature(version, featureName);
        Sprint  sprint  = peg.addSprint(feature, sprintName);

        // Set sprint status to STARTED to make it active
        sprint.setStatus(Status.STARTED);
        peg.sprintApi.update(sprint);

        User christopherPaul = peg.userApi.getByEmail("christopher.paul@kassandra.org").get();
        User graceMartin     = peg.userApi.getByEmail("grace.martin@kassandra.org").get();
        peg.productAclApi.grantUserAccess(product.getId(), graceMartin.getId());

        // Create a start milestone
        {
            LocalDateTime startDateTime  = LocalDateTime.parse("2025-05-05T08:00");
            Task          startMilestone = peg.addTask(sprint, null, "Start", startDateTime, Duration.ZERO, null, null, null, TaskMode.MANUALLY_SCHEDULED, true);
        }

        // Story 1: Config API implementation with tasks in different statuses
        {
            story1 = peg.addParentTask("Config api implementation", sprint, null, null);
            story1.setTaskStatus(TaskStatus.IN_PROGRESS);
            peg.taskApi.update(story1);

            task11 = peg.addTask("create controller", "4h", "6h", graceMartin, sprint, story1, null);
            task11.setTaskStatus(TaskStatus.IN_PROGRESS);
            task11.setRemainingEstimate(Duration.ofHours(3));
            peg.taskApi.update(task11);

            task12 = peg.addTask("api documentation", "2h", "3h", graceMartin, sprint, story1, null);
            task12.setTaskStatus(TaskStatus.TODO);
            task12.setRemainingEstimate(Duration.ofHours(2));
            peg.taskApi.update(task12);

            task13 = peg.addTask("api error handling", "5h", "7h", graceMartin, sprint, story1, null);
            task13.setTaskStatus(TaskStatus.TODO);
            task13.setRemainingEstimate(Duration.ofHours(5));
            peg.taskApi.update(task13);
        }

        // Story 2: Config persistence implementation with tasks in different statuses
        {
            story2 = peg.addParentTask("Config persistence implementation", sprint, null, null);
            story2.setTaskStatus(TaskStatus.IN_PROGRESS);
            peg.taskApi.update(story2);

            task21 = peg.addTask("create repository", "4h", "6h", christopherPaul, sprint, story2, null);
            task21.setTaskStatus(TaskStatus.DONE);
            task21.setRemainingEstimate(Duration.ZERO);
            peg.taskApi.update(task21);

            task22 = peg.addTask("schema documentation", "2h", "3h", christopherPaul, sprint, story2, null);
            task22.setTaskStatus(TaskStatus.DONE);
            task22.setRemainingEstimate(Duration.ZERO);
            peg.taskApi.update(task22);

            task23 = peg.addTask("persistence error handling", "5h", "7h", christopherPaul, sprint, story2, null);
            task23.setTaskStatus(TaskStatus.IN_PROGRESS);
            task23.setRemainingEstimate(Duration.ofHours(4));
            peg.taskApi.update(task23);
        }

        return sprint;
    }

    private void openSearch(String text) {
        // Vaadin ignores the shortcut while another window is still fading out
        seleniumHandler.waitUntil(ExpectedConditions.numberOfElementsToBe(By.cssSelector("#" + SearchDialog.ID_DIALOG + ", #" + TaskDialog.TASK_DIALOG), 0));
        new Actions(seleniumHandler.getDriver()).keyDown(Keys.CONTROL).sendKeys("k").keyUp(Keys.CONTROL).perform();
        seleniumHandler.setTextField(SearchDialog.ID_FIELD, text);
    }

    private void removeLabel(String key) {
        seleniumHandler.findElement(By.cssSelector("#" + FilterBar.ID_LABEL_PREFIX + key + "-0 vaadin-button")).click();
    }

    private static By cardIn(Task story, TaskStatus status, Task task) {
        return By.cssSelector("#" + VaadinUtil.generateStoryLaneId(story, status) + " [id='" + TaskCard.TASK_CARD_ID_PREFIX + task.getId() + "']");
    }

    private void openBoard(Sprint sprint) {
        seleniumHandler.getAndCheck("http://localhost:" + productListViewTester.getPort() + "/ui/" + ActiveSprints.ROUTE + "?sprints=" + sprint.getId());
        seleniumHandler.waitForElementToBeClickable(TaskCard.TASK_CARD_TITLE_ID_PREFIX + peg.taskApi.getById(task12.getId()).getKey());
    }

    private void setStatus(Sprint sprint, Status status) {
        Sprint saved = peg.sprintApi.getById(sprint.getId());
        saved.setStatus(status);
        peg.sprintApi.update(saved);
    }

    private void waitForCount(String text) {
        seleniumHandler.waitUntil(ExpectedConditions.textToBe(By.id(FilterBar.ID_COUNT), text));
    }

    /**
     * The dialogs show wrong input next to the field, calculate the work left, and Enter saves.
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void changesTaskInTheDialog() throws Exception {
        Sprint sprint = generateData();
        aboutViewTester.login("grace.martin@kassandra.org", "password", null, null, null);
        openBoard(sprint);
        String title = TaskCard.TASK_CARD_TITLE_ID_PREFIX + peg.taskApi.getById(task12.getId()).getKey();
        seleniumHandler.click(title);
        assertEquals(task12.getName(), seleniumHandler.getTextField(TaskDialog.NAME_FIELD_ID));
        seleniumHandler.waitUntil(ExpectedConditions.textToBePresentInElementLocated(By.id(TaskDialog.CALCULATIONS_ID), "2h left"));

        // Log work without and with a time
        seleniumHandler.click(TaskDialog.LOG_WORK_BUTTON_ID);
        seleniumHandler.click(WorklogDialog.SAVE_BUTTON);
        assertEquals("Write a time such as 3h 45m", seleniumHandler.getFieldErrorMessage(WorklogDialog.TIME_SPENT_FIELD));
        seleniumHandler.click(WorklogDialog.FULL_DAY_BUTTON);
        // The full day of a person depends on the availability, which is random for test users
        float availability = peg.userApi.getByEmail("grace.martin@kassandra.org").get().getAvailabilities().getFirst().getAvailability();
        assertEquals(DateUtil.createHoursString(Duration.ofMinutes(Math.round(450 * availability))), seleniumHandler.getTextField(WorklogDialog.TIME_SPENT_FIELD));
        assertEquals("0h", seleniumHandler.getTextField(WorklogDialog.TIME_REMAINING_FIELD));
        seleniumHandler.click(WorklogDialog.ONE_HOUR_BUTTON);
        assertEquals("1h", seleniumHandler.getTextField(WorklogDialog.TIME_REMAINING_FIELD));
        seleniumHandler.closeDialog(WorklogDialog.SAVE_BUTTON);
        seleniumHandler.waitUntil(ExpectedConditions.textToBePresentInElementLocated(By.id(TaskDialog.CALCULATIONS_ID), "1h left"));
        List<Worklog> worklogs = peg.worklogApi.getAll(sprint.getId()).stream().filter(worklog -> task12.getId().equals(worklog.getTaskId())).toList();
        assertEquals(1, worklogs.size());
        assertEquals(1, seleniumHandler.getDriver().findElements(By.cssSelector(".task-dialog-worklog")).size(), "The new entry is shown once");

        // Only the difference is subtracted when an entry is changed
        seleniumHandler.click(TaskDialog.WORKLOG_MENU_BUTTON_PREFIX + worklogs.getFirst().getId());
        seleniumHandler.click(TaskDialog.WORKLOG_EDIT_BUTTON_PREFIX + worklogs.getFirst().getId());
        assertEquals("1h", seleniumHandler.getTextField(WorklogDialog.TIME_SPENT_FIELD));
        seleniumHandler.setTextField(WorklogDialog.TIME_SPENT_FIELD, "30m");
        assertEquals("1h 30m", seleniumHandler.getTextField(WorklogDialog.TIME_REMAINING_FIELD));
        // Enter only saves the dialog in front, the task stays open
        seleniumHandler.findElement(By.cssSelector("#" + WorklogDialog.TIME_SPENT_FIELD + " input")).sendKeys(Keys.ENTER);
        seleniumHandler.waitUntil(ExpectedConditions.numberOfElementsToBe(By.id(WorklogDialog.WORKLOG_DIALOG), 0));
        seleniumHandler.waitUntil(ExpectedConditions.textToBePresentInElementLocated(By.id(TaskDialog.CALCULATIONS_ID), "1h 30m left"));

        // Wrong input keeps the dialog open
        seleniumHandler.setTextField(TaskDialog.MAX_ESTIMATE_FIELD_ID, "1h");
        seleniumHandler.click(TaskDialog.SAVE_TASK_BUTTON);
        assertEquals("The maximum is less than the minimum", seleniumHandler.getFieldErrorMessage(TaskDialog.MAX_ESTIMATE_FIELD_ID));
        seleniumHandler.setTextField(TaskDialog.MAX_ESTIMATE_FIELD_ID, "4h");
        seleniumHandler.setTextField(TaskDialog.NAME_FIELD_ID, "api documentation, part 1");
        seleniumHandler.findElement(By.cssSelector("#" + TaskDialog.NAME_FIELD_ID + " input")).sendKeys(Keys.ENTER);
        seleniumHandler.waitUntil(ExpectedConditions.numberOfElementsToBe(By.id(TaskDialog.TASK_DIALOG), 0));
        Task changed = peg.taskApi.getById(task12.getId());
        assertEquals("api documentation, part 1", changed.getName());
        assertEquals(Duration.ofHours(4), changed.getMaxEstimate());
        assertEquals(Duration.ofMinutes(90), changed.getRemainingEstimate());
        assertEquals(Duration.ofMinutes(30), changed.getTimeSpent());

        // Escape closes without saving
        seleniumHandler.waitForElementToBeClickable(title);
        seleniumHandler.click(title);
        seleniumHandler.setTextField(TaskDialog.NAME_FIELD_ID, "not saved");
        seleniumHandler.findElement(By.cssSelector("#" + TaskDialog.NAME_FIELD_ID + " input")).sendKeys(Keys.ESCAPE);
        seleniumHandler.waitUntil(ExpectedConditions.numberOfElementsToBe(By.id(TaskDialog.TASK_DIALOG), 0));
        assertEquals("api documentation, part 1", peg.taskApi.getById(task12.getId()).getName());
    }

    /**
     * Work can be logged on the card. The first work starts a task, and the dialog can finish it.
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void logsWorkOnTheBoardOfOneSprint() throws Exception {
        Sprint sprint = generateData();
        aboutViewTester.login("grace.martin@kassandra.org", "password", null, null, null);
        openBoard(sprint);
        assertEquals(sprintName, seleniumHandler.findElement(By.cssSelector("#page-header h2")).getText());
        seleniumHandler.waitForElementToBeClickable(MainLayout.ID_TAB_BASE + "sprint-overview");
        assertEquals("To do2", seleniumHandler.findElement(By.id(MergedScrumBoard.COLUMN_ID_PREFIX + "TODO")).getText().replaceAll("\\s+(?=\\d)", ""));

        // The first work starts the task
        Task   before = peg.taskApi.getById(task12.getId());
        String clock  = TaskCard.TASK_CARD_LOG_WORK_ID_PREFIX + before.getKey();
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(cardIn(story1, TaskStatus.TODO, task12)));
        seleniumHandler.click(clock);
        seleniumHandler.setTextField(WorklogDialog.TIME_SPENT_FIELD, "1h");
        seleniumHandler.closeDialog(WorklogDialog.SAVE_BUTTON);
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(cardIn(story1, TaskStatus.IN_PROGRESS, task12)));
        Task started = peg.taskApi.getById(task12.getId());
        assertEquals(TaskStatus.IN_PROGRESS, started.getTaskStatus());
        assertEquals(Duration.ofHours(1), started.getRemainingEstimate());
        assertEquals(before.getStart(), started.getStart(), "logging work must not plan the task again");
        assertEquals(before.getFinish(), started.getFinish(), "logging work must not plan the task again");

        // Without work left, the dialog offers to finish the task
        seleniumHandler.click(clock);
        seleniumHandler.setTextField(WorklogDialog.TIME_SPENT_FIELD, "1h");
        seleniumHandler.waitUntil(ExpectedConditions.textToBePresentInElementLocated(By.id(WorklogDialog.DONE_FIELD), "Nothing is left"));
        seleniumHandler.setCheckCheckbox(WorklogDialog.DONE_FIELD, true);
        seleniumHandler.closeDialog(WorklogDialog.SAVE_BUTTON);
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(cardIn(story1, TaskStatus.DONE, task12)));
        Task finished = peg.taskApi.getById(task12.getId());
        assertEquals(TaskStatus.DONE, finished.getTaskStatus());
        assertEquals(Duration.ZERO, finished.getRemainingEstimate());
        assertEquals(Duration.ofHours(2), finished.getTimeSpent());

        // Only the own open tasks have the clock
        String own     = TaskCard.TASK_CARD_LOG_WORK_ID_PREFIX + peg.taskApi.getById(task13.getId()).getKey();
        String foreign = TaskCard.TASK_CARD_LOG_WORK_ID_PREFIX + peg.taskApi.getById(task23.getId()).getKey();
        assertTrue(seleniumHandler.getDriver().findElements(By.id(clock)).isEmpty());
        assertFalse(seleniumHandler.getDriver().findElements(By.id(own)).isEmpty());
        assertTrue(seleniumHandler.getDriver().findElements(By.id(foreign)).isEmpty());

        seleniumHandler.dragAndDrop(TaskCard.TASK_CARD_ID_PREFIX + task13.getId(), VaadinUtil.generateStoryLaneId(story1, TaskStatus.IN_PROGRESS));
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(cardIn(story1, TaskStatus.IN_PROGRESS, task13)));
        assertEquals(TaskStatus.IN_PROGRESS, peg.taskApi.getById(task13.getId()).getTaskStatus());

        // A sprint in planning has a board, too. The board of a closed sprint cannot be changed.
        By movable = By.cssSelector(".task-card-movable");
        setStatus(sprint, Status.CREATED);
        openBoard(sprint);
        assertFalse(seleniumHandler.getDriver().findElements(movable).isEmpty());
        setStatus(sprint, Status.CLOSED);
        openBoard(sprint);
        assertTrue(seleniumHandler.getDriver().findElements(movable).isEmpty());
        assertTrue(seleniumHandler.getDriver().findElements(By.id(own)).isEmpty());
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testActiveSprintsView() throws Exception {
        // Generate test data
        generateData();
        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, null, null);
        productListViewTester.switchToProductListView();
        seleniumHandler.getAndCheck("http://localhost:" + productListViewTester.getPort() + "/ui/" + ActiveSprints.ROUTE);
        // Navigate to active sprints view
        // TODO: Implement navigation once the view is created
        // openUrl("/active-sprints");

        // Wait for page to load
        // waitForVaadin();
        // Thread.sleep(2000);

        // Take screenshot
        // takeScreenshot("active_sprints_initial");

        seleniumHandler.waitForElementToBeClickable(FilterBar.ID_ADD_BUTTON);

        // The number of a task finds the task
        String key      = peg.taskApi.getById(task12.getId()).getKey();
        String otherKey = peg.taskApi.getById(task23.getId()).getKey();
        By     card     = By.id(TaskCard.TASK_CARD_TITLE_ID_PREFIX + key);
        By     other    = By.id(TaskCard.TASK_CARD_TITLE_ID_PREFIX + otherKey);
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(other));
        waitForCount("6 tasks"); // the first visit shows all running sprints
        seleniumHandler.click(FilterBar.ID_ADD_BUTTON);
        seleniumHandler.setTextField(FilterBar.ID_TEXT, key);
        seleniumHandler.waitUntil(ExpectedConditions.invisibilityOfElementLocated(other));
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(card));
        waitForCount("1 of 6 tasks");

        // A second filter: this person has no task with this number
        seleniumHandler.setMultiSelectComboBoxValue(FilterBar.ID_CHOICE_PREFIX + ActiveSprints.USERS_PARAMETER, new String[]{"Christopher Paul"});
        waitForCount("0 of 6 tasks");
        seleniumHandler.closePopover(FilterBar.ID_TEXT);
        removeLabel(PageFilter.TEXT_PARAMETER);
        waitForCount("3 of 6 tasks");
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(other));
        seleniumHandler.waitUntil(ExpectedConditions.invisibilityOfElementLocated(card));

        // The address shows the same result again
        String address = seleniumHandler.getCurrentUrl();
        assertTrue(address.contains(ActiveSprints.USERS_PARAMETER + "="), address);
        seleniumHandler.getAndCheck(address);
        waitForCount("3 of 6 tasks");
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(other));
        removeLabel(ActiveSprints.USERS_PARAMETER);
        waitForCount("6 tasks");

        // Ctrl K, then the number of a task opens the task
        openSearch(key);
        seleniumHandler.waitUntil(ExpectedConditions.textToBePresentInElementLocated(By.id(SearchDialog.ID_ROW_PREFIX + "0"), key));
        assertEquals("1 of 6 tasks", seleniumHandler.findElement(By.cssSelector("#" + SearchDialog.ID_ROW_FILTER + " .search-dialog-detail")).getText());
        new Actions(seleniumHandler.getDriver()).sendKeys(Keys.ENTER).perform();
        // The dialog is higher than the window, so its last button must be scrolled into view
        seleniumHandler.waitUntil(ExpectedConditions.presenceOfElementLocated(By.id(TaskDialog.CANCEL_BUTTON)));
        seleniumHandler.executeJavaScript("document.getElementById(arguments[0]).scrollIntoView({block: 'center'})", TaskDialog.CANCEL_BUTTON);
        seleniumHandler.waitForElementToBeClickable(TaskDialog.CANCEL_BUTTON);
        assertEquals(task12.getName(), seleniumHandler.getTextField(TaskDialog.NAME_FIELD_ID));
        seleniumHandler.closeDialog(TaskDialog.CANCEL_BUTTON);

        // The arrow keys move to the filter of the page. Enter directly after typing uses the complete text.
        openSearch("persistence error");
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(By.id(SearchDialog.ID_ROW_FILTER)));
        new Actions(seleniumHandler.getDriver()).sendKeys(Keys.ARROW_DOWN).perform();
        seleniumHandler.waitUntil(ExpectedConditions.attributeContains(By.id(SearchDialog.ID_ROW_FILTER), "class", "search-dialog-marked"));
        new Actions(seleniumHandler.getDriver()).sendKeys(Keys.ENTER).perform();
        waitForCount("1 of 6 tasks");
        openSearch(sprintName);
        new Actions(seleniumHandler.getDriver()).sendKeys(Keys.ENTER).perform();
        seleniumHandler.waitForElementToBeLocated(SprintOverview.OPEN_GANTT_BURNDOWN_CHART_BUTTON_ID);
        log.info("ActiveSprints view test completed successfully");
    }
}
