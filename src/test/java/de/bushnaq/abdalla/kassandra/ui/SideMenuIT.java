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

package de.bushnaq.abdalla.kassandra.ui;

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.ui.component.SideMenu;
import de.bushnaq.abdalla.kassandra.ui.dialog.SprintDialog;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.*;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks the start page, the side menu and the tabs of its entries.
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
class SideMenuIT extends AbstractKeycloakUiTestUtil {
    @Autowired
    private AboutViewTester          aboutViewTester;
    @Autowired
    private HumanizedSeleniumHandler seleniumHandler;

    private Feature createFeature(String name) {
        Product product = new Product();
        product.setName(name + " product");
        product = peg.productApi.persist(product);
        Version version = new Version();
        version.setName("1.0.0");
        version.setProductId(product.getId());
        version = peg.versionApi.persist(version);
        Feature feature = new Feature();
        feature.setName(name);
        feature.setVersionId(version.getId());
        return peg.featureApi.persist(feature);
    }

    private Sprint createSprint(String name, Feature feature, Status status) {
        Sprint sprint = new Sprint();
        sprint.setName(name);
        sprint.setFeatureId(feature.getId());
        sprint.setStatus(status);
        sprint.setStart(ParameterOptions.getLocalNow().minusDays(1));
        sprint.setEnd(ParameterOptions.getLocalNow().plusDays(20));
        return peg.sprintApi.persist(sprint);
    }

    private static String sectionId(MenuSection section) {
        return SideMenu.ID_SECTION_PREFIX + section.name().toLowerCase(Locale.ROOT);
    }

    private void waitForRoute(String route, Sprint sprint) {
        waitForRoute(route);
        seleniumHandler.waitUntil(driver -> driver.getCurrentUrl().contains("sprint=" + sprint.getId()));
    }

    private void waitForRoute(String route) {
        seleniumHandler.waitUntil(driver -> driver.getCurrentUrl().contains("/ui/" + route));
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".smart-header")));
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void everyPageOfTheMenuCanBeOpened() throws Exception {
        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, null, null);
        createSprint("Menu sprint", createFeature("Menu feature"), Status.STARTED);
        for (MenuSection section : MenuSection.values()) {
            seleniumHandler.click(sectionId(section));
            waitForRoute(section.getPages().getFirst().route());
            for (MenuSection.Page page : section.getPages()) {
                String tabId = MainLayout.ID_TAB_BASE + page.route();
                if (page.view() == InsightsView.class && seleniumHandler.getDriver().findElements(By.id(tabId)).isEmpty()) {
                    continue; // an optional prototype page
                }
                if (section.getPages().size() == 1) {
                    seleniumHandler.waitUntil(ExpectedConditions.invisibilityOfElementLocated(By.id(tabId))); // no choice, no tabs
                } else {
                    seleniumHandler.click(tabId);
                    waitForRoute(page.route());
                    seleniumHandler.waitUntil(ExpectedConditions.attributeToBe(By.xpath("//*[@id='" + tabId + "']/ancestor::vaadin-tab"),
                            "aria-selected", "true"));
                }
                assertEquals(1, seleniumHandler.getDriver().findElements(By.cssSelector(".side-menu [aria-current='page']")).size(),
                        "One marked entry in the menu for " + page.title());
                if (page.view() == InsightsView.class) {
                    continue; // the prototype page has no help
                }
                assertEquals(1, seleniumHandler.getDriver().findElements(By.cssSelector(".top-bar-row vaadin-button[aria-label^='Help: ']")).size(),
                        "One help button in the top bar of " + page.title());
            }
        }
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void sprintLinksKeepTheSprintInTheTabs() throws Exception {
        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, null, null);
        Feature feature = createFeature("Link feature");
        Sprint  running = createSprint("Running sprint", feature, Status.STARTED);
        Sprint  planned = createSprint("Planned sprint", feature, Status.CREATED);
        createSprint("Closed sprint", feature, Status.CLOSED);
        seleniumHandler.click(sectionId(MenuSection.PRODUCTS)); // loads the menu again

        seleniumHandler.click(SideMenu.ID_SPRINT_PREFIX + "Running sprint");
        waitForRoute("sprint-overview", running);
        assertEquals(List.of("Overview", "Board", "Plan"), readTabs());
        seleniumHandler.click(MainLayout.ID_TAB_BASE + "active-sprints");
        waitForRoute("active-sprints");
        seleniumHandler.waitUntil(driver -> driver.getCurrentUrl().contains("sprints=" + running.getId()));
        assertEquals(List.of("Overview", "Board", "Plan"), readTabs());
        seleniumHandler.click(MainLayout.ID_TAB_BASE + Backlog.ROUTE);
        waitForRoute(Backlog.ROUTE, running);
        assertEquals(List.of("Overview", "Board", "Plan"), readTabs());
        seleniumHandler.click(SideMenu.ID_SPRINT_PREFIX + "Planned sprint");
        waitForRoute(Backlog.ROUTE, planned);
        assertTrue(seleniumHandler.getDriver().findElements(By.id(SideMenu.ID_SPRINT_PREFIX + "Closed sprint")).isEmpty());

        // The area shows its own tabs again, and old links still work
        seleniumHandler.click(sectionId(MenuSection.SPRINTS));
        waitForRoute(AllSprints.ROUTE);
        assertTrue(readTabs().containsAll(List.of("Timeline", "List", "Board")), readTabs().toString());
        seleniumHandler.getAndCheck("http://localhost:" + allocatedPort + "/ui/quality-board?sprint=" + running.getId());
        waitForRoute("sprint-overview", running);
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void startPageShowsAllSprintsAndCreateAsksForTheFeature() throws Exception {
        Feature first  = createFeature("First feature");
        Feature second = createFeature("Second feature");
        createSprint("First sprint", first, Status.STARTED);
        createSprint("Second sprint", second, Status.STARTED);
        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, null, null);
        waitForRoute(AllSprints.ROUTE);
        seleniumHandler.click(MainLayout.ID_TAB_BASE + "sprint-list");
        waitForRoute("sprint-list");
        seleniumHandler.ensureIsInList(SprintListView.SPRINT_GRID_NAME_PREFIX, "First sprint");
        seleniumHandler.ensureIsInList(SprintListView.SPRINT_GRID_NAME_PREFIX, "Second sprint");

        seleniumHandler.click(SprintListView.CREATE_SPRINT_BUTTON);
        seleniumHandler.setTextField(SprintDialog.SPRINT_NAME_FIELD, "Third sprint");
        seleniumHandler.setComboBoxValue(SprintDialog.FEATURE_FIELD, "Second feature product / 1.0.0 / Second feature");
        seleniumHandler.click(SprintDialog.CONFIRM_BUTTON);
        seleniumHandler.waitUntilGone(By.id(SprintDialog.SPRINT_DIALOG));
        seleniumHandler.ensureIsInList(SprintListView.SPRINT_GRID_NAME_PREFIX, "Third sprint");
        Sprint third = peg.sprintApi.getAll().stream().filter(sprint -> "Third sprint".equals(sprint.getName())).findFirst().orElseThrow();
        assertEquals(second.getId(), third.getFeatureId());
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void peopleIsOnlyForAdministrators() throws Exception {
        String userEmail = "jennifer.holleman@kassandra.org";
        User   user      = peg.addUser("Jennifer Holleman", userEmail, "USER", "de", "nw",
                LocalDate.of(2025, 6, 1), peg.eg.generateUserColor(peg.getUserIndex()), 1f, null);
        var provider = oidcProviderService.getProviders().stream()
                .filter(candidate -> "Test Keycloak".equals(candidate.getDisplayName())).findFirst().orElseThrow();
        oidcIdentityService.linkIdentity(user.getId(), provider.getRegistrationId(), getKeycloakUserSubject(userEmail));

        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, null, null);
        assertEquals(List.of("my_work", "sprints", "products", "people", "absences"), readSections());
        aboutViewTester.logout();
        seleniumHandler.destroy();
        aboutViewTester.login(userEmail, "password", null, null, null);
        assertEquals(List.of("my_work", "sprints", "products", "absences"), readSections());
    }

    private List<String> readTabs() {
        return seleniumHandler.getDriver().findElements(By.cssSelector(".top-bar-tabs a")).stream().map(WebElement::getText).toList();
    }

    private List<String> readSections() {
        return seleniumHandler.getDriver().findElements(By.cssSelector("a[id^='" + SideMenu.ID_SECTION_PREFIX + "']")).stream()
                .map(link -> link.getDomAttribute("id").substring(SideMenu.ID_SECTION_PREFIX.length()))
                .filter(id -> !id.startsWith("sprint-")).toList();
    }
}
