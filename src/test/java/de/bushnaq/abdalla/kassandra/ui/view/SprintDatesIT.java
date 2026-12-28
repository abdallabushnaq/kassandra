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
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.dto.Version;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.ui.util.ChartIds;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.util.AboutViewTester;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

/**
 * All pages show the same dates of a sprint: after a change of the plan, after the start, and days later.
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
class SprintDatesIT extends AbstractKeycloakUiTestUtil {
    private static final LocalDateTime MONDAY = LocalDateTime.of(2025, 8, 4, 9, 0);
    @Autowired
    private AboutViewTester          aboutViewTester;
    @Autowired
    private HumanizedSeleniumHandler seleniumHandler;

    private Sprint createSprint() {
        Product product = new Product();
        product.setName("Dates product");
        product = peg.productApi.persist(product);
        Version version = new Version();
        version.setName("1.0.0");
        version.setProductId(product.getId());
        version = peg.versionApi.persist(version);
        Feature feature = new Feature();
        feature.setName("Dates feature");
        feature.setVersionId(version.getId());
        feature = peg.featureApi.persist(feature);
        Sprint sprint = new Sprint();
        sprint.setName("Lisbon");
        sprint.setFeatureId(feature.getId());
        return peg.sprintApi.persist(sprint);
    }

    private String day(Sprint sprint) {
        return SprintKeyNumbers.formatDay(peg.sprintApi.getById(sprint.getId()).getEnd(), ParameterOptions.getLocalNow());
    }

    private void open(String address) {
        seleniumHandler.getAndCheck("http://localhost:" + allocatedPort + "/ui/" + address);
    }

    private void setNow(LocalDateTime now) {
        ParameterOptions.setNow(now.atZone(ZoneId.systemDefault()).toOffsetDateTime());
    }

    private void waitForText(String text) {
        try {
            seleniumHandler.waitUntil(driver -> driver.findElement(By.tagName("body")).getText().contains(text));
        } catch (TimeoutException e) {
            fail("'" + text + "' is missing on " + seleniumHandler.getCurrentUrl() + ":\n"
                    + seleniumHandler.getDriver().findElement(By.tagName("body")).getText());
        }
    }

    @AfterEach
    void resetClock() {
        ParameterOptions.setNow(null);
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void allPagesShowTheSameEnd() throws Exception {
        setNow(MONDAY);
        Sprint sprint = createSprint();
        User   user   = peg.userApi.getByEmail("christopher.paul@kassandra.org").orElseThrow();
        Task   story  = peg.addParentTask("Dates story", sprint, null, null);
        peg.addTask("First task", "1d", "2d", user, sprint, story, null);
        peg.addTask("Second task", "1d", "2d", user, sprint, story, null);
        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, null, null);

        open(SprintPlan.ROUTE + "?sprint=" + sprint.getId());
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_CHART);
        seleniumHandler.click(SprintPlan.START_BUTTON_ID);
        seleniumHandler.waitUntil(ExpectedConditions.invisibilityOfElementLocated(By.id(SprintPlan.START_BUTTON_ID)));
        // This person works half time, so each task takes two days
        Sprint started = peg.sprintApi.getById(sprint.getId());
        assertEquals(Status.STARTED, started.getStatus());
        assertEquals(MONDAY.toLocalDate(), started.getStart().toLocalDate());
        assertEquals(MONDAY.toLocalDate().plusDays(3), started.getEnd().toLocalDate());
        waitForText(" to " + day(sprint));

        for (int days : new int[]{0, 3, 7}) {
            setNow(MONDAY.plusDays(days));
            open(SprintBoard.ROUTE + "?sprints=" + sprint.getId());
            waitForText(" to " + day(sprint));
            open(SprintPlan.ROUTE + "?sprint=" + sprint.getId());
            waitForText(" to " + day(sprint));
            open("sprint-overview?sprint=" + sprint.getId());
            waitForText(" to " + day(sprint));
            assertEquals(started.getEnd(), peg.sprintApi.getById(sprint.getId()).getEnd(), "a look at the pages changes nothing");
        }
        // After the end, without any work
        assertTrue(seleniumHandler.findElement(By.id(SprintOverview.KEY_NUMBERS_ID)).getText().contains("Behind the plan"));
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void aPlanWithOldDatesCanBeUpdated() throws Exception {
        setNow(MONDAY);
        Sprint sprint = createSprint();
        User   user   = peg.userApi.getByEmail("christopher.paul@kassandra.org").orElseThrow();
        Task   story  = peg.addParentTask("Dates story", sprint, null, null);
        peg.addTask("First task", "1d", "2d", user, sprint, story, null);
        peg.taskApi.schedule(sprint.getId());
        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, null, null);
        open(SprintPlan.ROUTE + "?sprint=" + sprint.getId());
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_CHART);
        assertTrue(seleniumHandler.getDriver().findElements(By.id(SprintPlan.UPDATE_DATES_ID)).isEmpty());

        setNow(MONDAY.plusDays(1));
        open(SprintPlan.ROUTE + "?sprint=" + sprint.getId());
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_CHART);
        seleniumHandler.click(SprintPlan.UPDATE_DATES_ID);
        seleniumHandler.waitUntil(ExpectedConditions.invisibilityOfElementLocated(By.id(SprintPlan.UPDATE_DATES_ID)));
        assertEquals(MONDAY.toLocalDate().plusDays(1), peg.sprintApi.getById(sprint.getId()).getStart().toLocalDate());
        waitForText(" to " + day(sprint));
    }
}
