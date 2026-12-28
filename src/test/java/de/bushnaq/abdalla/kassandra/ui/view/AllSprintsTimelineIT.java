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
import de.bushnaq.abdalla.kassandra.ui.util.ChartIds;
import de.bushnaq.abdalla.kassandra.ui.component.FilterBar;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.util.AboutViewTester;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.Actions;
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
 * Tests the timeline of all sprints with its filters, the table of the sprints that need attention, and the board.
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
class AllSprintsTimelineIT extends AbstractKeycloakUiTestUtil {
    @Autowired
    private AboutViewTester          aboutViewTester;
    @Autowired
    private HumanizedSeleniumHandler seleniumHandler;

    private Feature createFeature(String name) {
        return peg.addFeature(peg.addVersion(peg.addProduct(name + " product"), "1.0.0"), name);
    }

    private Sprint createSprint(String name, Feature feature, Status status, int start, int end) {
        Sprint sprint = new Sprint();
        sprint.setName(name);
        sprint.setFeatureId(feature.getId());
        sprint.setStatus(status);
        sprint.setStart(ParameterOptions.getLocalNow().plusDays(start));
        sprint.setEnd(ParameterOptions.getLocalNow().plusDays(end));
        return peg.sprintApi.persist(sprint);
    }

    private static By bar(Sprint sprint) {
        return By.cssSelector("#" + AllSprintsTimeline.OVERVIEW_CONTAINER_ID + " [data-sprint-id='" + sprint.getId() + "']");
    }

    /** The timeline is drawn again when the width of the page changes. Then the bar is a new element. */
    private void clickBar(Sprint sprint) {
        seleniumHandler.waitUntil(driver -> {
            try {
                new Actions(driver).moveToElement(driver.findElement(bar(sprint))).click().perform();
                return true;
            } catch (StaleElementReferenceException e) {
                return false;
            }
        });
    }

    private void waitForCount(String text) {
        seleniumHandler.waitUntil(ExpectedConditions.textToBe(By.id(FilterBar.ID_COUNT), text));
    }

    /**
     * A click on the timeline opens the sprint. The filters change the timeline and the table, and a link keeps them.
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void timelineShowsAndFiltersTheSprints() throws Exception {
        Feature first   = createFeature("First feature");
        Feature second  = createFeature("Second feature");
        Sprint  late    = createSprint("Late sprint", first, Status.STARTED, -20, -3);
        Sprint  running = createSprint("Running sprint", second, Status.STARTED, -1, 20);
        Sprint  planned = createSprint("Planned sprint", second, Status.CREATED, 5, 25);
        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, null, null);
        seleniumHandler.waitForChartRendered(ChartIds.SPRINTS_OVERVIEW_CHART);
        waitForCount("3 sprints");
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(bar(late)));

        // Only the late sprint is in the table
        By link = By.id(AllSprintsTimeline.ATTENTION_LINK_PREFIX + "Late sprint");
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(link));
        assertEquals(1, seleniumHandler.getDriver().findElements(By.cssSelector("[id^='" + AllSprintsTimeline.ATTENTION_LINK_PREFIX + "']")).size());
        assertTrue(seleniumHandler.findElement(By.id(AllSprintsTimeline.ATTENTION_TABLE)).getText().contains("Should have ended 3 days ago"));
        assertEquals("One of 2 running sprints needs attention: Late sprint.", seleniumHandler.findElement(By.id(SentencePanel.ID_TEXT)).getText());

        // Another feature: the late sprint is gone, also from the timeline
        String address = seleniumHandler.getCurrentUrl().replaceAll("\\?.*", "");
        seleniumHandler.getAndCheck(address + "?features=" + second.getId());
        waitForCount("2 of 3 sprints");
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(bar(running)));
        assertTrue(seleniumHandler.getDriver().findElements(bar(late)).isEmpty());
        assertTrue(seleniumHandler.getDriver().findElements(link).stream().noneMatch(WebElement::isDisplayed));
        seleniumHandler.getAndCheck(address + "?status=CREATED");
        waitForCount("1 of 3 sprints");
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(bar(planned)));

        // The click opens the plan of a planned sprint and the overview of a running one
        clickBar(planned);
        seleniumHandler.waitUntil(ExpectedConditions.urlContains("/ui/" + SprintPlan.ROUTE + "?sprint=" + planned.getId()));
        seleniumHandler.getAndCheck(address + "?status=STARTED");
        waitForCount("2 of 3 sprints");
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(bar(running)));
        clickBar(running);
        seleniumHandler.waitUntil(ExpectedConditions.urlContains("/ui/sprint-overview?sprint=" + running.getId()));
    }

    /**
     * The tab for the board shows all running sprints, grouped by sprint.
     */
    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void boardShowsAllRunningSprints() throws Exception {
        Feature feature = createFeature("Board feature");
        User    person  = peg.userApi.getByEmail("christopher.paul@kassandra.org").orElseThrow();
        for (String name : List.of("First sprint", "Second sprint")) {
            Sprint sprint = createSprint(name, feature, Status.STARTED, -1, 20);
            peg.addTask("Task of " + name, "4h", "6h", person, sprint, peg.addParentTask("Story of " + name, sprint, null, null), null);
        }
        createSprint("Planned sprint", feature, Status.CREATED, 5, 25);
        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, null, null);
        seleniumHandler.click(SideMenu.ID_SECTION_PREFIX + "sprints"); // with open tasks, the start page is My work
        seleniumHandler.click(SprintBoard.MENU_ITEM_ID);
        By groups = By.cssSelector(".board-row-title");
        seleniumHandler.waitUntil(ExpectedConditions.numberOfElementsToBe(groups, 2));
        assertEquals(List.of("First sprint", "Second sprint"),
                seleniumHandler.getDriver().findElements(groups).stream().map(WebElement::getText).sorted().toList());
        assertEquals("All sprints", seleniumHandler.findElement(By.cssSelector("#page-header h2")).getText());
        waitForCount("2 tasks");
    }
}
