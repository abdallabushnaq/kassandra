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

import de.bushnaq.abdalla.kassandra.util.PersistingEntityGenerator;
import de.bushnaq.abdalla.kassandra.ui.component.OffDaysCalendarComponent;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.rest.api.OffDayApi;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.SideMenu;
import de.bushnaq.abdalla.kassandra.ui.dialog.ProfileDialog;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.util.AboutViewTester;
import org.openqa.selenium.WebElement;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

import static org.junit.jupiter.api.Assertions.*;

/** Checks who sees what about the absences of a person, on the page of the team and on the personal page. */
@Tag("IntegrationUiTest")
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {"server.port=${test.server.port:0}", "spring.security.basic.enabled=false"}
)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class TeamAbsencesIT extends AbstractKeycloakUiTestUtil {
    private static final String                   ADMIN     = "christopher.paul@kassandra.org";
    private static final String                   COLLEAGUE = "jennifer.holleman@kassandra.org";
    @Autowired
    private              AboutViewTester          aboutViewTester;
    @Autowired
    private              OffDayApi                offDayApi;
    @Autowired
    private              HumanizedSeleniumHandler seleniumHandler;

    private boolean isShown(String id) {
        return seleniumHandler.getDriver().findElements(By.id(id)).stream().anyMatch(element -> element.isDisplayed());
    }

    private void open(String route) {
        seleniumHandler.getAndCheck("http://localhost:" + allocatedPort + "/ui/" + route);
    }

    @Test
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    void colleaguesSeeUnplannedAbsencesWithoutTheReason() throws Exception {
        peg.addRandomUsers(1);
        LocalDate today = ParameterOptions.getLocalNow().toLocalDate();
        LocalDate start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        User      admin = peg.userApi.getByEmail(ADMIN).orElseThrow();
        admin.getOffDays().forEach(offDay -> offDayApi.deleteById(admin.getId(), offDay.getId()));
        offDayApi.persist(new OffDay(start, start.plusDays(4), OffDayType.SICK), admin.getId());
        User colleague = peg.addUser("Jennifer Holleman", COLLEAGUE, "USER", "de", "nw", LocalDate.of(2025, 6, 1),
                peg.eg.generateUserColor(peg.getUserIndex()), 1f, null);
        var provider = oidcProviderService.getProviders().stream()
                .filter(candidate -> "Test Keycloak".equals(candidate.getDisplayName())).findFirst().orElseThrow();
        oidcIdentityService.linkIdentity(colleague.getId(), provider.getRegistrationId(), getKeycloakUserSubject(COLLEAGUE));
        String bar = TeamAbsences.BAR_PREFIX + ADMIN + "-" + start;

        // The colleague sees that the absence was not planned, but not the reason
        aboutViewTester.login(COLLEAGUE, "password", null, null, null);
        seleniumHandler.click(SideMenu.ID_SECTION_PREFIX + "absences");
        seleniumHandler.waitForElementToBeClickable(TeamAbsences.PAGE_TITLE_ID);
        assertTrue(seleniumHandler.findElement(By.id(bar)).getDomAttribute("aria-label").endsWith("away, unplanned"));
        open(PersonalPage.ROUTE + "/" + ADMIN);
        seleniumHandler.waitForElementToBeClickable(PersonalPage.PAGE_TITLE_ID);
        assertEquals("Away, unplanned", seleniumHandler.findElement(By.id(PersonalPage.OFFDAY_TYPE_PREFIX + start)).getText());
        assertFalse(isShown(PersonalPage.OFFDAY_MENU_PREFIX + start), "only the person can change an absence");
        assertFalse(isShown(PersonalPage.CREATE_OFFDAY_BUTTON));
        assertFalse(isShown(PersonalPage.EDIT_PROFILE_BUTTON));
        assertFalse(seleniumHandler.getDriver().getPageSource().toLowerCase().contains("sick leave"), "nothing on the page tells the reason");

        aboutViewTester.logout();
        seleniumHandler.destroy();

        // The person sees the reason, and a new name is shown in the menu at once
        aboutViewTester.login(ADMIN, "password", null, null, null);
        open(TeamAbsences.ROUTE);
        seleniumHandler.waitForElementToBeClickable(TeamAbsences.PAGE_TITLE_ID);
        assertTrue(seleniumHandler.findElement(By.id(bar)).getDomAttribute("aria-label").endsWith("sick leave"));
        seleniumHandler.click(MainLayout.ID_USER_MENU);
        seleniumHandler.click(MainLayout.ID_USER_MENU_VIEW_PROFILE);
        seleniumHandler.click(PersonalPage.EDIT_PROFILE_BUTTON);
        seleniumHandler.setTextField(ProfileDialog.USER_NAME_FIELD, "Christopher Wilson");
        seleniumHandler.closeDialog(ProfileDialog.SAVE_PROFILE_BUTTON);
        seleniumHandler.waitUntil(driver -> driver.findElement(By.id(MainLayout.ID_USER_MENU)).getText().contains("Christopher Wilson"));

        // The former addresses still work
        open("offday/" + ADMIN);
        seleniumHandler.waitForElementToBeClickable(PersonalPage.OFFDAY_MENU_PREFIX + start);

        // The legend only explains the line below a day when the calendar has one. The first location is no change
        assertFalse(isShown(OffDaysCalendarComponent.LEGEND_ITEM_ID_CHANGE));
        PersistingEntityGenerator.setUser(ADMIN, "ROLE_ADMIN");
        peg.addLocation(admin, "gb", "eng", today.withDayOfYear(1));
        open(PersonalPage.ROUTE + "/" + ADMIN);
        seleniumHandler.waitForElementToBeClickable(OffDaysCalendarComponent.LEGEND_ITEM_ID_CHANGE);

        // The same order as in the list of people, also for the own row
        open(TeamAbsences.ROUTE);
        seleniumHandler.waitForElementToBeClickable(TeamAbsences.PAGE_TITLE_ID);
        List<String> names = seleniumHandler.getDriver().findElements(By.cssSelector(".absences-person")).stream().map(WebElement::getText).toList();
        assertTrue(names.size() > 1);
        assertEquals(names.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList(), names);
    }
}
