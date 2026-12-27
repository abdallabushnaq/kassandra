/*
 *
 * Copyright (C) 2026-2026 Abdalla Bushnaq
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
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.SideMenu;
import de.bushnaq.abdalla.kassandra.ui.dialog.OffDayDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.TaskDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.WorklogDialog;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.util.AboutViewTester;
import de.bushnaq.abdalla.util.date.DateUtil;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks the page My work: the start after the login, the order of the tasks, logging work and entering an absence.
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
class MyWorkIT extends AbstractKeycloakUiTestUtil {
    private static final String                   USER = "christopher.paul@kassandra.org";
    @Autowired
    private              AboutViewTester          aboutViewTester;
    private              Task                     blocked;
    private              Task                     first;
    private              Task                     other;
    @Autowired
    private              HumanizedSeleniumHandler seleniumHandler;
    private              Sprint                   sprint;

    private void createSprint() {
        peg.addRandomUsers(1);
        User    user    = peg.userApi.getByEmail(USER).orElseThrow();
        Feature feature = peg.addFeature(peg.addVersion(peg.addProduct("My work product"), "1.0.0"), "My work feature");
        sprint = peg.addSprint(feature, "My work sprint");
        peg.addTask(sprint, null, "Start", ParameterOptions.getLocalNow().minusDays(3), Duration.ZERO, null, null, null, TaskMode.MANUALLY_SCHEDULED, true);
        Task story = peg.addParentTask("Story", sprint, null, null);
        other   = peg.addTask("Write the manual", "9h", "12h", user, sprint, story, null);
        first   = peg.addTask("Design the database", "20h", "30h", user, sprint, story, null);
        blocked = peg.addTask("Create the database", "10h", "12h", user, sprint, story, first);
        sprint.setStart(ParameterOptions.getLocalNow().minusDays(3));
        sprint.setEnd(ParameterOptions.getLocalNow().plusDays(20));
        sprint.setStatus(Status.STARTED);
        peg.sprintApi.update(sprint);
        first   = peg.taskApi.getById(first.getId());
        blocked = peg.taskApi.getById(blocked.getId());
        other   = peg.taskApi.getById(other.getId());
    }

    private String readText(String id) {
        return seleniumHandler.findElement(By.id(id)).getText();
    }

    private void waitForText(String id, String text) {
        seleniumHandler.waitUntil(ExpectedConditions.textToBePresentInElementLocated(By.id(id), text));
    }

    private boolean isShown(String id) {
        return seleniumHandler.getDriver().findElements(By.id(id)).stream().anyMatch(element -> element.isDisplayed());
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void startsWithTheMostUrgentTaskAndLogsAFullDay() throws Exception {
        createSprint();
        aboutViewTester.login(USER, "password", null, null, null);
        seleniumHandler.waitUntil(driver -> driver.getCurrentUrl().endsWith("/ui/" + MyWork.ROUTE));
        waitForText(MyWork.FIRST_TASK_ID, first.getName());
        assertTrue(readText(MyWork.FIRST_TASK_ID).contains("One other task waits for this one"), readText(MyWork.FIRST_TASK_ID));
        assertTrue(readText(MyWork.FIRST_TASK_ID).contains("20h left"));
        String next = readText(MyWork.NEXT_TASKS_ID);
        assertTrue(next.indexOf(other.getName()) < next.indexOf(blocked.getName()), "a waiting task is at the end: " + next);
        assertTrue(next.contains("Waits for " + first.getKey()), next);

        // Two clicks log a full day
        User     user    = peg.userApi.getByEmail(USER).orElseThrow();
        Duration fullDay = Duration.ofMinutes(Math.round(450 * user.getAvailabilities().getFirst().getAvailability()));
        seleniumHandler.click(MyWork.LOG_WORK_PREFIX + first.getKey());
        assertEquals(DateUtil.createHoursString(fullDay), seleniumHandler.getTextField(WorklogDialog.TIME_SPENT_FIELD));
        seleniumHandler.closeDialog(WorklogDialog.SAVE_BUTTON);
        waitForText(MyWork.HOURS_ID, "Today\n" + DateUtil.createHoursString(fullDay));
        List<Worklog> worklogs = peg.worklogApi.getAll(sprint.getId());
        assertEquals(1, worklogs.size());
        assertEquals(fullDay, worklogs.getFirst().getTimeSpent());
        assertEquals(TaskStatus.IN_PROGRESS, peg.taskApi.getById(first.getId()).getTaskStatus());

        // The day is full, so the next dialog suggests nothing
        seleniumHandler.click(MyWork.LOG_WORK_PREFIX + other.getKey());
        assertEquals("", seleniumHandler.getTextField(WorklogDialog.TIME_SPENT_FIELD));
        seleniumHandler.closeDialog(WorklogDialog.CANCEL_BUTTON);

        // The name opens the task
        seleniumHandler.click(MyWork.TASK_PREFIX + other.getKey());
        assertEquals(other.getName(), seleniumHandler.getTextField(TaskDialog.NAME_FIELD_ID));
        seleniumHandler.closeDialog(TaskDialog.CANCEL_BUTTON);

        // An absence shows in the list
        seleniumHandler.click(MyWork.AWAY_BUTTON);
        seleniumHandler.setDatePickerValue(OffDayDialog.OFFDAY_END_DATE_FIELD, ParameterOptions.getLocalNow().toLocalDate().plusDays(7));
        seleniumHandler.closeDialog(OffDayDialog.CONFIRM_BUTTON);
        waitForText(MyWork.DAYS_OFF_ID, "Vacation");
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void worksOnAPhoneAndWithoutTasks() throws Exception {
        createSprint();
        aboutViewTester.login(USER, "password", null, null, null);
        waitForText(MyWork.FIRST_TASK_ID, first.getName());
        String bottomSprints = MainLayout.ID_BOTTOM_PREFIX + "sprints";
        assertFalse(isShown(bottomSprints));
        assertFalse(isShown(MyWork.AWAY_BUTTON_NARROW));
        seleniumHandler.setWindowSize(500, 900); // the smallest window of Chrome
        try {
            seleniumHandler.waitUntil(ExpectedConditions.elementToBeClickable(By.id(bottomSprints)));
            assertTrue(isShown(MyWork.AWAY_BUTTON_NARROW));
            assertFalse(isShown(MyWork.AWAY_BUTTON));
            seleniumHandler.click(MyWork.LOG_WORK_PREFIX + first.getKey());
            seleniumHandler.closeDialog(WorklogDialog.CANCEL_BUTTON);

            // The agent covers the page, and the bar leads back to it
            seleniumHandler.click(MainLayout.ID_BOTTOM_PREFIX + "agent");
            seleniumHandler.waitUntil(ExpectedConditions.invisibilityOfElementLocated(By.id(MyWork.FIRST_TASK_ID)));
            seleniumHandler.click(MainLayout.ID_BOTTOM_PREFIX + "my_work");
            seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(By.id(MyWork.FIRST_TASK_ID)));
            seleniumHandler.click(bottomSprints);
            seleniumHandler.waitUntil(driver -> driver.getCurrentUrl().contains("/ui/" + AllSprintsTimeline.ROUTE));
        } finally {
            seleniumHandler.setWindowSize(1600, 1000);
        }

        // Without open tasks, the start page is All sprints
        sprint = peg.sprintApi.getById(sprint.getId());
        sprint.setStatus(Status.CLOSED);
        peg.sprintApi.update(sprint);
        seleniumHandler.getAndCheck("http://localhost:" + allocatedPort + "/ui/");
        seleniumHandler.waitUntil(driver -> driver.getCurrentUrl().contains("/ui/" + AllSprintsTimeline.ROUTE));
        seleniumHandler.click(SideMenu.ID_SECTION_PREFIX + "my_work");
        seleniumHandler.waitUntil(ExpectedConditions.textToBePresentInElementLocated(By.cssSelector(".my-work-content"), "You have no open task in a running sprint."));
    }
}
