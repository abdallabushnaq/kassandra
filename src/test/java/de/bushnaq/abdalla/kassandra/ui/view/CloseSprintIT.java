/*
 *
 * Copyright (C) 2026 Abdalla Bushnaq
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
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.ui.component.SentencePanel;
import de.bushnaq.abdalla.kassandra.ui.component.SideMenu;
import de.bushnaq.abdalla.kassandra.ui.component.TaskCard;
import de.bushnaq.abdalla.kassandra.ui.dialog.CloseSprintDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.ConfirmDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.TaskDialog;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.util.AboutViewTester;
import de.bushnaq.abdalla.kassandra.ui.view.util.AllSprintsListTester;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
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

import static org.junit.jupiter.api.Assertions.*;

/**
 * Closes a sprint with open tasks in the browser, reads its result and opens it again.
 */
@Tag("IntegrationUiTest")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {
                "server.port=${test.server.port:0}",
                "spring.security.basic.enabled=false"
        }
)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
public class CloseSprintIT extends AbstractKeycloakUiTestUtil {
    @Autowired
    private AboutViewTester          aboutViewTester;
    @Autowired
    private HumanizedSeleniumHandler seleniumHandler;
    @Autowired
    private AllSprintsListTester     allSprintsListTester;

    private void log(Task task, User user, int hours, int rest) {
        Worklog worklog = new Worklog();
        worklog.setTaskId(task.getId());
        worklog.setSprintId(task.getSprintId());
        worklog.setAuthorId(user.getId());
        worklog.setStart(ParameterOptions.getLocalNow().minusDays(1));
        worklog.setTimeSpent(Duration.ofHours(hours));
        worklog.setTimeRemainingEstimate(Duration.ofHours(rest));
        worklog.setComment("Work");
        peg.worklogApi.persist(worklog);
        Task stored = peg.taskApi.getById(task.getId());
        stored.setTaskStatus(rest == 0 ? TaskStatus.DONE : TaskStatus.IN_PROGRESS);
        peg.taskApi.update(stored);
    }

    private Sprint createSprint(Feature feature, String name, LocalDateTime start, Status status) {
        Sprint sprint = peg.addSprint(feature, name);
        peg.addTask(sprint, null, "Start of " + name, start, Duration.ZERO, null, null, null, TaskMode.MANUALLY_SCHEDULED, true);
        Sprint stored = peg.sprintApi.getById(sprint.getId());
        stored.setStatus(status);
        stored.setStart(start);
        stored.setEnd(start.plusDays(14));
        peg.sprintApi.update(stored);
        return sprint;
    }

    private void waitForText(String id, String text) {
        seleniumHandler.waitUntil(ExpectedConditions.textToBePresentInElementLocated(By.id(id), text));
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void closeSprintAndOpenItAgain() throws Exception {
        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, null, null);
        User          user    = peg.userApi.getByEmail("christopher.paul@kassandra.org").orElseThrow();
        Feature       feature = peg.addFeature(peg.addVersion(peg.addProduct("Close product"), "1.0.0"), "Close feature");
        LocalDateTime monday  = ParameterOptions.getLocalNow().minusDays(14).withHour(8).withMinute(0).withSecond(0).withNano(0);
        Sprint        sydney  = createSprint(feature, "Sydney", monday, Status.STARTED);
        Sprint        zurich  = createSprint(feature, "Zurich", ParameterOptions.getLocalNow().plusDays(5), Status.CREATED);
        createSprint(feature, "Lisbon", monday, Status.STARTED);
        Task story = peg.addParentTask("Voice Command", sydney, null, null);
        Task done  = peg.addTask("Design", "10h", "12h", user, sydney, story, null);
        Task half  = peg.addTask("Code", "10h", "15h", user, sydney, story, null);
        peg.addTask("Documentation", "4h", "5h", user, sydney, story, null);
        log(done, user, 30, 0);
        log(half, user, 6, 8);

        // The list offers it in the menu of the row
        allSprintsListTester.switchToList();
        allSprintsListTester.clickInMenu(AllSprintsList.SPRINT_GRID_CLOSE_BUTTON_PREFIX, "Sydney");
        seleniumHandler.waitForElementToBeClickable(CloseSprintDialog.CONFIRM_BUTTON);
        String tasks = seleniumHandler.findElement(By.id(CloseSprintDialog.OPEN_TASKS_ID)).getText();
        assertTrue(tasks.contains("Code") && tasks.contains("8h left") && tasks.contains("Documentation") && tasks.contains("4h left"), tasks);
        assertFalse(tasks.contains("Design"), tasks);
        List<String> choices = seleniumHandler.getDriver().findElements(By.cssSelector("#" + CloseSprintDialog.TARGET_FIELD + " vaadin-radio-button"))
                .stream().map(choice -> choice.getText().split("\n")[0].trim()).toList();
        assertEquals(List.of("Zurich", "Backlog", "Another sprint"), choices);
        String target = seleniumHandler.findElement(By.id(CloseSprintDialog.TARGET_FIELD)).getText();
        assertTrue(target.contains("Next sprint, starts ") && target.contains("Decide later"), target);
        assertEquals(1, seleniumHandler.getDriver().findElements(By.cssSelector("#" + CloseSprintDialog.TARGET_FIELD + " vaadin-radio-button[checked]")).size());

        // Another sprint has to be chosen first
        List<WebElement> buttons = seleniumHandler.getDriver().findElements(By.cssSelector("#" + CloseSprintDialog.TARGET_FIELD + " vaadin-radio-button"));
        buttons.getLast().click();
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(By.id(CloseSprintDialog.SPRINT_FIELD)));
        seleniumHandler.click(CloseSprintDialog.CONFIRM_BUTTON);
        seleniumHandler.waitUntil(driver -> driver.findElement(By.id(CloseSprintDialog.SPRINT_FIELD)).getDomAttribute("invalid") != null);
        assertEquals(Status.STARTED, peg.sprintApi.getById(sydney.getId()).getStatus());
        buttons.getFirst().click();
        seleniumHandler.click(CloseSprintDialog.CONFIRM_BUTTON);

        // The overview shows the result
        seleniumHandler.waitForElementToBeClickable(SprintOverview.REOPEN_SPRINT_BUTTON_ID);
        waitForText(SentencePanel.ID_TEXT, "Sydney ended");
        String sentence = seleniumHandler.findElement(By.id(SentencePanel.ID_TEXT)).getText();
        assertTrue(sentence.endsWith("with 2 open tasks. Voice Command needed more time than planned."), sentence);
        waitForText(SentencePanel.ID_SOURCE, "Written when the sprint was closed");
        waitForText(SprintOverview.CLOSED_NUMBERS_ID, "are now in Zurich");
        waitForText(SprintOverview.CLOSED_NUMBERS_ID, "1 of 3 tasks");
        waitForText(SprintOverview.ESTIMATES_ID, "24h to 32h planned");
        waitForText(SprintOverview.MOVED_TASKS_ID, "Zurich");
        seleniumHandler.waitUntilGone(By.id(SideMenu.ID_SPRINT_PREFIX + "Sydney"));
        assertEquals(List.of("Code", "Documentation"), peg.taskApi.getAll(zurich.getId()).stream().filter(Task::isTask).map(Task::getName).toList());

        // The plan of a closed sprint cannot be changed
        seleniumHandler.getAndCheck("http://localhost:" + allocatedPort + "/ui/" + SprintPlan.ROUTE + "?sprint=" + sydney.getId());
        seleniumHandler.waitForElementToBeClickable(SprintPlan.MORE_BUTTON_ID);
        assertTrue(seleniumHandler.getDriver().findElements(By.id(SprintPlan.EDIT_BUTTON_ID)).stream().noneMatch(WebElement::isDisplayed));
        assertTrue(seleniumHandler.getDriver().findElements(By.id(SprintPlan.ADD_BUTTON_ID)).stream().noneMatch(WebElement::isDisplayed));

        // Its tasks can be read, but not changed
        seleniumHandler.getAndCheck("http://localhost:" + allocatedPort + "/ui/" + SprintBoard.ROUTE + "?sprints=" + sydney.getId());
        seleniumHandler.click(TaskCard.TASK_CARD_TITLE_ID_PREFIX + peg.taskApi.getById(done.getId()).getKey());
        seleniumHandler.waitForElementToBeClickable(TaskDialog.CANCEL_BUTTON);
        assertNotNull(seleniumHandler.findElement(By.id(TaskDialog.NAME_FIELD_ID)).getDomAttribute("readonly"));
        for (String id : List.of(TaskDialog.SAVE_TASK_BUTTON, TaskDialog.LOG_WORK_BUTTON_ID)) {
            assertTrue(seleniumHandler.getDriver().findElements(By.id(id)).stream().noneMatch(WebElement::isDisplayed), id);
        }
        seleniumHandler.click(TaskDialog.CANCEL_BUTTON);
        seleniumHandler.waitUntilGone(By.id(TaskDialog.TASK_DIALOG));

        // It can be opened again on the page of the plan
        seleniumHandler.getAndCheck("http://localhost:" + allocatedPort + "/ui/" + SprintPlan.ROUTE + "?sprint=" + sydney.getId());
        seleniumHandler.waitForElementToBeClickable(SprintPlan.MORE_BUTTON_ID);
        seleniumHandler.click(SprintPlan.MORE_BUTTON_ID);
        seleniumHandler.click(SprintPlan.REOPEN_SPRINT_BUTTON_ID);
        seleniumHandler.click(ConfirmDialog.CONFIRM_BUTTON);
        seleniumHandler.waitForElementToBeClickable(SprintOverview.CLOSE_SPRINT_BUTTON_ID);
        assertEquals(Status.STARTED, peg.sprintApi.getById(sydney.getId()).getStatus());
        seleniumHandler.waitUntil(ExpectedConditions.presenceOfElementLocated(By.id(SideMenu.ID_SPRINT_PREFIX + "Sydney")));
        waitForText(SentencePanel.ID_TEXT, "It can be closed");
        // Nothing is left to do, so the button has the strong color
        assertTrue(seleniumHandler.findElement(By.id(SprintOverview.CLOSE_SPRINT_BUTTON_ID)).getDomAttribute("theme").contains("primary"));
        seleniumHandler.click(SprintOverview.CLOSE_SPRINT_BUTTON_ID);
        seleniumHandler.waitForElementToBeClickable(CloseSprintDialog.CONFIRM_BUTTON);
        assertTrue(seleniumHandler.getDriver().findElements(By.id(CloseSprintDialog.TARGET_FIELD)).isEmpty());
        seleniumHandler.click(CloseSprintDialog.CONFIRM_BUTTON);
        waitForText(SentencePanel.ID_TEXT, "Sydney ended");
    }
}
