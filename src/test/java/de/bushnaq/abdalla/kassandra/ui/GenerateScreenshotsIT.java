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

package de.bushnaq.abdalla.kassandra.ui;

import dasniko.testcontainers.keycloak.KeycloakContainer;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dao.OidcProviderDAO;
import de.bushnaq.abdalla.kassandra.dao.SecurityConfigurationDAO;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.report.dao.ETheme;
import de.bushnaq.abdalla.kassandra.repository.SecurityConfigurationRepository;
import de.bushnaq.abdalla.kassandra.rest.api.AuditLogApi;
import de.bushnaq.abdalla.kassandra.rest.api.ProductAclApi;
import de.bushnaq.abdalla.kassandra.rest.api.ServerSettingsApi;
import de.bushnaq.abdalla.kassandra.rest.api.UndoRedoApi;
import de.bushnaq.abdalla.kassandra.service.SecurityConfigurationService;
import de.bushnaq.abdalla.kassandra.ui.component.*;
import de.bushnaq.abdalla.kassandra.ui.component.FilterBar;
import de.bushnaq.abdalla.kassandra.ui.component.SearchDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.*;
import de.bushnaq.abdalla.kassandra.ui.introduction.util.InstructionVideo;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.ui.util.ChartIds;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.ScreenshotComparisonReport;
import de.bushnaq.abdalla.kassandra.ui.view.*;
import de.bushnaq.abdalla.kassandra.ui.view.MyWork;
import de.bushnaq.abdalla.kassandra.ui.view.util.*;
import de.bushnaq.abdalla.kassandra.util.RandomCase;
import de.bushnaq.abdalla.kassandra.util.TestInfoUtil;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("IntegrationUiTest")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {
                "server.port=${test.server.port:0}",
                "spring.security.basic.enabled=false",
                "kassandra.about.image-seed=1",
                "kassandra.about.image-lora=<lora:Test_Golden_Patterns.:1> gold patterns, gold and black spirit, "
                        + "liquid gold explosion, golden smoke magic, star dust, golden milky way, magic fog.",
                // Serve newly captured assets before the next build copies them onto the classpath.
                "spring.web.resources.static-locations=file:./src/main/resources/META-INF/resources/,classpath:/META-INF/resources/,classpath:/resources/,classpath:/static/,classpath:/public/"
        }
)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Slf4j
public class GenerateScreenshotsIT extends AbstractKeycloakUiTestUtil {
    /** The help shows these settings as examples; pictures of the others are not used. */
    private static final Set<String> SETTINGS_IN_HELP = Set.of("kassandra.undo-redo.history-limit", "kassandra.lm-studio.api-url", "kassandra.openai.api-key");
    /** Users that can sign in to the test Keycloak and are not administrators. */
    private static final List<String>                    BOARD_USERS                       = List.of("mark.moen@kassandra.org", "kristen.hubbell@kassandra.org",
            "bessie.richardson@kassandra.org", "claudine.fick@kassandra.org", "grace.martin@kassandra.org", "randy.asmus@kassandra.org");
    private static final String                          ADMINISTRATOR_USER_NAME           = "christopher.paul@kassandra.org";
    private static final String                          BACKLOG_SPRINT_NAME               = "Vienna";//manually picked after data generation
    private static final String                          MAIN_LAYOUT_USER_NAME             = "jennifer.holleman@kassandra.org";
    private static final String                          OVERVIEW_SPRINT_NAME_DELAYED = "Rome";//manually picked after data generation
    private static final String                          OVERVIEW_SPRINT_NAME_IN_TIME = "London";//manually picked after data generation
    private static final String                          SPRINT_OVERVIEW_NAME              = "London";//manually picked after data generation
    @Autowired
    private              StableDiffusionService          StableDiffusionService;
    @Autowired
    private              AboutViewTester                 aboutViewTester;
    @Autowired
    private              SprintBoardTester             sprintBoardTester;
    @Autowired
    private              AuditLogApi                     auditLogApi;
    @Autowired
    private              AvailabilityTester      availabilityTester;
    @Autowired
    private              SprintPlanTester                   sprintPlanTester;
    @Autowired
    private              FeatureTester           featureTester;
    private              String                          activeSprintName;
    private              String                          activeSprintUserName;
    private              String                          featureName;
    private final        LocalDate                       firstDay                          = LocalDate.of(2025, 6, 1);
    private final        LocalDate                       firstDayRecord1                   = LocalDate.of(2026, 8, 4);
    private              Availability                    lastAvailability                  = null;
    private final        LocalDate                       lastDay                           = LocalDate.of(2025, 6, 1);
    private final        LocalDate                       lastDayRecord1                    = LocalDate.of(2026, 8, 7);
    private              Location                        lastLocation                      = null;
    private              UserWorkWeek                    lastUserWorkWeek                  = null;
    @Autowired
    private              LocationTester          locationTester;
    @Autowired
    private              OffDayTester            offDayTester;
    @Autowired
    private              PasswordEncoder                 passwordEncoder;
    private              boolean                         previousForceScreenshotRefresh;
    private              Integer                         previousScreenshotTolerance;
    @Autowired
    private              ProductAclApi                   productAclApi;
    @Autowired
    private              ProductsTester           productsTester;
    private              String                          productName;
    private static       ScreenshotComparisonReport      screenshotComparisonReport;
    @Autowired
    private              SecurityConfigurationRepository securityConfigurationRepository;
    @Autowired
    private              SecurityConfigurationService    securityConfigurationService;
    @Autowired
    private              HumanizedSeleniumHandler        seleniumHandler;
    @Autowired
    private              ServerSettingsApi               serverSettingsApi;
    @Autowired
    private              AllSprintsListTester            allSprintsListTester;
    //    private              String                          sprintName;
    @Autowired
    private              TaskTester              taskTester;
    private              String                          taskName;
    private final        OffDayType                      typeRecord1                       = OffDayType.VACATION;
    @Autowired
    private              UndoRedoApi                     undoRedoApi;
    @Autowired
    private              PeopleGroupsTester         peopleGroupsTester;
    @Autowired
    private              PeopleUsersTester              peopleUsersTester;
    private              String                          userName;
    @Autowired
    private              PersonalPageTester           personalPageTester;
    @Autowired
    private              UserWorkWeekTester      userWorkWeekTester;
    @Autowired
    private              VersionTester           versionTester;
    private              String                          versionName;
    @Autowired
    private              PeopleWorkWeeksTester          peopleWorkWeeksTester;

    private void applyLoginTheme(ETheme theme) {
        // Login and recovery have no theme toggle; use the same persisted preference as MainLayout.
        seleniumHandler.executeJavaScript(
                "localStorage.setItem('theme', arguments[0]); document.documentElement.setAttribute('theme', arguments[0]); document.body.setAttribute('theme', arguments[0]);",
                theme.name());
        seleniumHandler.settleScreenshotCapture();
    }

    @BeforeEach
    void configureDocumentationScreenshots() {
        previousScreenshotTolerance    = seleniumHandler.getDocumentationScreenshotTolerance();
        previousForceScreenshotRefresh = seleniumHandler.isForceDocumentationScreenshotRefresh();
        int tolerance = Integer.parseInt(System.getProperty("screenshot.channel-tolerance", "8"));
        if (tolerance < 0 || tolerance > 255) {
            throw new IllegalArgumentException("screenshot.channel-tolerance must be between 0 and 255");
        }
        String force = System.getProperty("screenshot.force-refresh", "false");
        if (!"true".equalsIgnoreCase(force) && !"false".equalsIgnoreCase(force)) {
            throw new IllegalArgumentException("screenshot.force-refresh must be true or false");
        }
        seleniumHandler.setDocumentationScreenshotTolerance(tolerance);
        seleniumHandler.setForceDocumentationScreenshotRefresh(Boolean.parseBoolean(force));
        screenshotComparisonReport.startCollection();
    }

    @AfterAll
    static void exportScreenshotComparisonReport() throws IOException {
        screenshotComparisonReport.write(Path.of("target", "screenshot-discrepancies.csv"));
    }

    // Method to get the public-facing URL, fixing potential redirect issues
    private static String getPublicFacingUrl(KeycloakContainer container) {
        return String.format("http://%s:%s",
                container.getHost(),
                container.getMappedPort(8080));
    }

    @BeforeAll
    static void initializeScreenshotComparisonReport() {
        screenshotComparisonReport = new ScreenshotComparisonReport();
    }

    private void navigateTo(String route) {
        seleniumHandler.getAndCheck("http://localhost:" + allocatedPort + "/ui/" + route);
    }

    private void prepareScreenshotFixture(RandomCase randomCase, TestInfo testInfo) throws Exception {
        seleniumHandler.setWindowSize(InstructionVideo.VIDEO_WIDTH, InstructionVideo.VIDEO_EXTENDED_HEIGHT);
        de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService.setEnabled(true);
        TestInfoUtil.setTestMethod(testInfo, testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(this.getClass().getName(), testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        generateProductsIfNeeded(testInfo, randomCase);
        read();
        userName    = "Christopher Paul";
        productName = peg.nameGenerator.generateProductName(0);
        versionName = peg.nameGenerator.generateVersionName(0);
        featureName = peg.nameGenerator.generateFeatureName(0);
        pickActiveSprint();
//        sprintName  = peg.nameGenerator.generateSprintName(1);
    }

    private void printAuthentication() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()) {
            String username = authentication.getName();
            String password = "test-password";
            log.info("Running demo with user: {} and password: {}", username, password);
        } else {
            log.warn("No authenticated user found. Running demo without authentication.");
        }
    }

    private void read() {
        User paul = peg.userApi.getByEmail(ADMINISTRATOR_USER_NAME).get();
        lastAvailability = paul.getAvailabilities().getLast();
        lastLocation     = paul.getLocations().getLast();
        lastUserWorkWeek = paul.getUserWorkWeeks().getLast();
    }

    @AfterEach
    void restoreDocumentationScreenshots() {
        screenshotComparisonReport.stopCollection();
        seleniumHandler.setDocumentationScreenshotTolerance(previousScreenshotTolerance);
        seleniumHandler.setForceDocumentationScreenshotRefresh(previousForceScreenshotRefresh);
    }

    private void scrollIntoView(String id) {
        seleniumHandler.waitUntil(ExpectedConditions.refreshed(driver -> {
            WebElement element = ExpectedConditions.elementToBeClickable(By.id(id)).apply(driver);
            if (element == null)
                return false;
            seleniumHandler.executeJavaScript("arguments[0].scrollIntoView({block: 'start', inline: 'nearest'});", element);
            return true;
        }));
    }

    /**
     * The task dialog can be higher than the window. Selenium only sees its last button after scrolling.
     */
    private void scrollToTaskDialogEnd() {
        seleniumHandler.waitUntil(ExpectedConditions.presenceOfElementLocated(By.id(TaskDialog.CANCEL_BUTTON)));
        seleniumHandler.executeJavaScript("document.getElementById(arguments[0]).scrollIntoView({block: 'center'})", TaskDialog.CANCEL_BUTTON);
        seleniumHandler.waitForElementToBeClickable(TaskDialog.CANCEL_BUTTON);
    }

    /** The menu of a logged entry. Older entries are only shown after a click. */
    private void openWorklogMenu(Worklog worklog) {
        String menuId = TaskDialog.WORKLOG_MENU_BUTTON_PREFIX + worklog.getId();
        if (seleniumHandler.getDriver().findElements(By.id(menuId)).isEmpty()) {
            seleniumHandler.click(TaskDialog.SHOW_ALL_WORKLOGS_ID);
        }
        seleniumHandler.click(menuId);
    }

    private void selectActiveSprintsGrouping(GroupingMode mode) {
        seleniumHandler.setComboBoxValue(SprintBoard.ID_GROUPING_MODE_SELECTOR, mode.getDisplayName());
        seleniumHandler.waitUntil(ExpectedConditions.attributeToBe(
                By.cssSelector("#" + SprintBoard.ID_GROUPING_MODE_SELECTOR + " input"),
                "value", mode.getDisplayName()));
        seleniumHandler.waitUntil(ExpectedConditions.attributeToBe(By.id(SprintBoard.BOARD_ID), "data-grouping-mode", mode.name()));
    }

    /**
     * Looks for a running sprint with a person who can sign in and has a started task with logged work.
     */
    private void pickActiveSprint() {
        for (Sprint sprint : peg.sprintApi.getAll().stream().filter(candidate -> candidate.getStatus() == Status.STARTED).toList()) {
            List<Task>    tasks    = peg.taskApi.getAll(sprint.getId());
            List<Worklog> worklogs = peg.worklogApi.getAll(sprint.getId());
            for (String email : BOARD_USERS) {
                User user = peg.userApi.getByEmail(email).orElse(null);
                if (user != null && tasks.stream().anyMatch(task -> !task.isMilestone() && task.getParentTaskId() != null
                        && task.getTaskStatus() == TaskStatus.IN_PROGRESS && user.getId().equals(task.getResourceId())
                        && worklogs.stream().anyMatch(worklog -> task.getId().equals(worklog.getTaskId())))) {
                    activeSprintName     = sprint.getName();
                    activeSprintUserName = email;
                    return;
                }
            }
        }
        throw new IllegalStateException("No running sprint has a started task with logged work of a user who can sign in");
    }

    /** The pictures of single elements scroll the page. */
    private void scrollToTop() {
        seleniumHandler.executeJavaScript("document.querySelectorAll('*').forEach(e => { if (e.scrollTop > 0) e.scrollTop = 0; });");
    }

    private void takeActiveSprintsBoardScreenshot(String folder, GroupingMode mode) {
        selectActiveSprintsGrouping(mode);
        //        scrollIntoView(SprintBoard.BOARD_ID);/7no need to see the whole board
        seleniumHandler.takeScreenShot(folder + "/sprint-board-" + mode.name().toLowerCase(Locale.ROOT) + ".png");
    }

    /**
     * Takes screenshots of {@link WorklogDialog} and {@link TaskDialog} from the sprint board.
     * <p>
     * Selects the configured active sprint and an in-progress task assigned to the signed-in user.
     * Existing worklogs are edited and deleted only as previews; both dialogs are cancelled.
     *
     * @param folder destination folder for the screenshot files
     * @param theme  expected screenshot theme
     */
    private void takeActiveSprintsDialogScreenshots(String folder, ETheme theme) throws IOException {
        List<Sprint> allSprints = peg.sprintApi.getAll();
        Sprint sprint = allSprints.stream()
                .filter(s -> activeSprintName.equals(s.getName()) && s.getStatus() == Status.STARTED)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No started " + activeSprintName + " sprint found"));
        List<Task>    tasks       = peg.taskApi.getAll(sprint.getId());
        List<Worklog> worklogs    = peg.worklogApi.getAll(sprint.getId());
        User          currentUser = peg.userApi.getByEmail(activeSprintUserName).orElseThrow();
        Task leafTask = tasks.stream()
                .filter(t -> !t.isMilestone() && t.getParentTaskId() != null && t.getTaskStatus().equals(TaskStatus.IN_PROGRESS))
                .filter(t -> currentUser.getId().equals(t.getResourceId()))
                .filter(t -> worklogs.stream().anyMatch(w -> t.getId().equals(w.getTaskId())))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No in-progress task with worklogs assigned to the signed-in user"));
        navigateTo(SprintBoard.ROUTE + "?sprints=" + sprint.getId() + "&groupBy=" + GroupingMode.FEATURES.name());
        seleniumHandler.setHelpScreenshotTheme(theme);
        takeActiveSprintsBoardScreenshot(folder, GroupingMode.FEATURES);
        takeActiveSprintsBoardScreenshot(folder, GroupingMode.STORIES);

        // Only the own open tasks have the clock
        seleniumHandler.takeHelpRowActionScreenshot(SprintBoard.class, TaskCard.TASK_CARD_LOG_WORK_ID_PREFIX);

        // WorklogDialog — opened by clicking the task card body
        String taskCardId = "task-card-" + leafTask.getId();
        seleniumHandler.click(taskCardId);
        seleniumHandler.waitForElementToBeClickable(WorklogDialog.TITLE_ID);
        seleniumHandler.setTextField(WorklogDialog.TIME_SPENT_FIELD, "1h");
        takeWorklogHelpScreenshots();
        seleniumHandler.takeElementScreenShot(
                seleniumHandler.findDialogOverlayElement(WorklogDialog.WORKLOG_DIALOG),
                WorklogDialog.WORKLOG_DIALOG,
                folder + "/worklog-create-dialog.png");
        sprintBoardTester.closeDialog(WorklogDialog.CANCEL_BUTTON);

        // TaskDialog — opened by clicking the task card title link (stops card-click propagation)
        String taskTitleId = TaskCard.TASK_CARD_TITLE_ID_PREFIX + leafTask.getKey();
        seleniumHandler.click(taskTitleId);
        seleniumHandler.waitForElementToBeClickable(TaskDialog.NAME_FIELD_ID);
        takeDialogHelpElements(TaskDialog.class, TaskDialog.HELP_BUTTON_ID, TaskDialog.CALCULATIONS_ID,
                TaskDialog.NAME_FIELD_ID, TaskDialog.PERSON_FIELD_ID, TaskDialog.NOTES_FIELD_ID, TaskDialog.ESTIMATES_ID,
                TaskDialog.MANUAL_SCHEDULING_ID, TaskDialog.WORKLOGS_ID,
                TaskDialog.SAVE_TASK_BUTTON, TaskDialog.CANCEL_BUTTON, TaskDialog.LOG_WORK_BUTTON_ID);
        boolean manual = seleniumHandler.getCheckbox(TaskDialog.MANUAL_SCHEDULING_ID);
        try {
            seleniumHandler.setCheckCheckbox(TaskDialog.MANUAL_SCHEDULING_ID, true);
            seleniumHandler.takeHelpElementScreenshot(TaskDialog.class, TaskDialog.START_FIELD_ID);
        } finally {
            seleniumHandler.setCheckCheckbox(TaskDialog.MANUAL_SCHEDULING_ID, manual);
        }
        seleniumHandler.takeElementScreenShot(
                seleniumHandler.findDialogOverlayElement(TaskDialog.TASK_DIALOG),
                TaskDialog.TASK_DIALOG,
                folder + "/task-dialog.png");

        Worklog worklog = worklogs.stream().filter(w -> leafTask.getId().equals(w.getTaskId())).findFirst().orElseThrow();
        openWorklogMenu(worklog);
        seleniumHandler.click(TaskDialog.WORKLOG_EDIT_BUTTON_PREFIX + worklog.getId());
        seleniumHandler.waitForElementToBeClickable(WorklogDialog.CANCEL_BUTTON);
        takeDialogHelpElements(WorklogDialog.class, WorklogDialog.HELP_BUTTON_ID);
        takeDialogScreenshot(WorklogDialog.WORKLOG_DIALOG, folder + "/worklog-edit-dialog.png");
        seleniumHandler.click(WorklogDialog.CANCEL_BUTTON);
        openWorklogMenu(worklog);
        seleniumHandler.click(TaskDialog.WORKLOG_DELETE_BUTTON_PREFIX + worklog.getId());
        seleniumHandler.waitForElementToBeClickable(ConfirmDialog.CANCEL_BUTTON);
        takeDialogScreenshot(ConfirmDialog.CONFIRM_DIALOG, folder + "/worklog-delete-dialog.png");
        seleniumHandler.click(ConfirmDialog.CANCEL_BUTTON);
        scrollToTaskDialogEnd();
        sprintBoardTester.closeDialog(TaskDialog.CANCEL_BUTTON);
    }

    private void takeActiveSprintsElementScreenshots(String folder, ETheme theme) throws IOException {
        takeHelpElements(SprintBoard.class, "page-header", theme, FilterBar.ID_BAR, SprintBoard.ID_GROUPING_MODE_SELECTOR);
        takeFilterWindowScreenshot(SprintBoard.class, folder + "/filter-window-board.png");
        takeSearchScreenshots(folder);
        takeAgentScreenshot(folder);
        seleniumHandler.takeHelpVisibleElementScreenshot(SprintBoard.class, SprintBoard.BOARD_ID);
        seleniumHandler.takeHelpRowActionScreenshot(SprintBoard.class, TaskCard.TASK_CARD_TITLE_ID_PREFIX);
        seleniumHandler.prepareHelpScreenshots("page-header");
        takePageHelpScreenshot(SprintBoard.class, SprintBoard.HELP_BUTTON_ID);
    }

    private void takeAdministrationScreenshots(String folder, ETheme theme) throws IOException {
        seleniumHandler.click(MainLayout.ID_USER_MENU);
        seleniumHandler.click(MainLayout.ID_USER_MENU_AUDIT);
        seleniumHandler.waitForElementToBeClickable(AuditLogView.PAGE_TITLE_ID);
        seleniumHandler.takeScreenShot(folder + "/audit-log-view.png");
        takeHelpElements(AuditLogView.class, AuditLogView.PAGE_TITLE_ID, theme,
                AuditLogView.SEARCH_FIELD_ID, AuditLogView.USER_FILTER_ID, AuditLogView.ACTION_FILTER_ID,
                AuditLogView.FROM_FILTER_ID, AuditLogView.TO_FILTER_ID);
        seleniumHandler.takeHelpVisibleElementScreenshot(AuditLogView.class, AuditLogView.NAVIGATION_ID);
        takePageHelpScreenshot(AuditLogView.class, AuditLogView.HELP_BUTTON_ID);
        seleniumHandler.takeHelpGridScreenshot(AuditLogView.class, AuditLogView.GRID_ID);
        seleniumHandler.setTextField(AuditLogView.SEARCH_FIELD_ID, productName);
        seleniumHandler.click(AuditLogView.ACTION_FILTER_ID);
        By updateOption = By.xpath("//vaadin-select-item[normalize-space(.)='UPDATE']");
        seleniumHandler.waitUntil(ExpectedConditions.elementToBeClickable(updateOption));
        seleniumHandler.clickElement(seleniumHandler.findElement(updateOption));
        seleniumHandler.wait(1500); // the filters refresh the list a moment after the last key
        AuditEvent event    = auditLogApi.getPage(null, "UPDATE", productName, null, null, 0, 50).items().getFirst();
        String     eventKey = event.revision() + "-" + event.entityId();
        seleniumHandler.click(AuditLogView.EVENT_ID_PREFIX + eventKey);
        seleniumHandler.waitForElementToBeClickable(AuditLogView.DETAILS_ID_PREFIX + eventKey);
        seleniumHandler.takeScreenShot(folder + "/audit-log-details.png");
        seleniumHandler.takeHelpRowActionScreenshot(AuditLogView.class, AuditLogView.EVENT_ID_PREFIX);
        seleniumHandler.takeHelpRowActionScreenshot(AuditLogView.class, AuditLogView.DETAILS_ID_PREFIX);

        navigateTo(OidcProviderManagementView.ROUTE);
        seleniumHandler.waitForElementToBeClickable(OidcProviderManagementView.PAGE_TITLE_ID);
        seleniumHandler.waitForElementToBeClickable(OidcProviderManagementView.ADD_BUTTON_ID);
        seleniumHandler.takeScreenShot(folder + "/identity-providers-view.png");
        takeOidcProviderElementScreenshots(folder, theme);

        seleniumHandler.click(MainLayout.ID_USER_MENU);
        seleniumHandler.click(MainLayout.ID_USER_MENU_MANAGE_SETTINGS);
        seleniumHandler.waitForElementToBeClickable(ServerSettingsView.PAGE_TITLE_ID);
        List<ServerSetting> settings = serverSettingsApi.getAll();
        takeHelpElements(ServerSettingsView.class, ServerSettingsView.PAGE_TITLE_ID, theme, ServerSettingsView.HELP_BUTTON_ID);
        takePageHelpScreenshot(ServerSettingsView.class, ServerSettingsView.HELP_BUTTON_ID);
        for (String category : settings.stream().map(ServerSetting::getCategoryKey).distinct().toList()) {
            seleniumHandler.click(ServerSettingsView.CATEGORY_BUTTON_PREFIX + category);
            seleniumHandler.waitForElementToBeClickable(ServerSettingsView.CATEGORY_TITLE_PREFIX + category);
            boolean enableForCapture = ("lm-studio".equals(category) || "stable-diffusion".equals(category))
                    && settings.stream().filter(setting -> category.equals(setting.getCategoryKey()))
                    .noneMatch(ServerSetting::isCategoryEnabled);
            try {
                if (enableForCapture) {
                    String     checkboxId = ServerSettingsView.CATEGORY_ENABLED_PREFIX + category;
                    WebElement details    = seleniumHandler.findElement(By.id(ServerSettingsView.DETAILS_ID));
                    seleniumHandler.waitForElementToBeClickable(checkboxId);
                    seleniumHandler.setCheckCheckbox(checkboxId, true);
                    seleniumHandler.waitUntil(ExpectedConditions.stalenessOf(details));
                    seleniumHandler.waitUntil(ExpectedConditions.refreshed(ExpectedConditions.elementToBeSelected(
                            By.cssSelector("#" + checkboxId + " input[type='checkbox']"))));
                }
                takeServerSettingsElementScreenshots(theme, category, settings);
                takeScrollableScreenshots(ServerSettingsView.DETAILS_ID, folder + "/server-settings-" + category);
            } finally {
                if (enableForCapture) {
                    serverSettingsApi.updateCategoryEnabled(category, false);
                }
            }
        }
    }

    /**
     * Shows the agent next to a page, with a question that is not sent: an answer needs a language model.
     */
    private void takeAgentScreenshot(String folder) {
        seleniumHandler.click(MainLayout.ID_AI_PANEL_BUTTON);
        seleniumHandler.waitForElementToBeClickable(ChatAgentPanel.AI_SUBMIT_BUTTON);
        seleniumHandler.setTextArea(ChatAgentPanel.AI_QUERY_INPUT, "Which sprints are late?");
        seleniumHandler.takeScreenShot(folder + "/agent-panel.png");
        seleniumHandler.setTextArea(ChatAgentPanel.AI_QUERY_INPUT, "");
        seleniumHandler.click(MainLayout.ID_AI_PANEL_BUTTON);
        seleniumHandler.waitForPageLoaded(200);
    }

    private void takeAuthenticationScreenshots(String folder, ETheme theme) throws IOException {
        var                   configuration        = securityConfigurationService.getConfiguration();
        String                originalRecoveryHash = configuration.getRecoveryPasswordHash();
        var                   originalSetupState   = configuration.getSetupState();
        List<OidcProviderDAO> enabledProviders     = oidcProviderService.getProviders().stream().filter(OidcProviderDAO::isEnabled).toList();
        OidcProviderDAO       primary              = enabledProviders.getFirst();
        OidcProviderDAO       additional           = null;
        try {
            configuration.setRecoveryPasswordHash(passwordEncoder.encode("screenshot-recovery-password"));
            securityConfigurationRepository.saveAndFlush(configuration);
            takeLoginScreenshot(folder + "/login-view.png", theme, LoginView.OIDC_LOGIN_BUTTON);
            seleniumHandler.prepareHelpScreenshots(LoginView.LOGIN_VIEW);
            seleniumHandler.takeHelpElementScreenshot(LoginView.class, LoginView.OIDC_LOGIN_BUTTON);

            // Providers require distinct issuers; the existing master realm also supports discovery.
            additional = oidcProviderService.createProvider("Keycloak master", URI.create(primary.getIssuerUri()).resolve("master").toString(),
                    "admin-cli", "screenshot-client-secret", List.of(primary.getScopes().split(",")));
            takeLoginScreenshot(folder + "/login-multiple-providers.png", theme, LoginView.OIDC_PROVIDER_SELECTOR);
            seleniumHandler.prepareHelpScreenshots(LoginView.LOGIN_VIEW);
            seleniumHandler.takeHelpElementScreenshot(LoginView.class, LoginView.OIDC_PROVIDER_SELECTOR);
            seleniumHandler.takeHelpElementScreenshot(LoginView.class, LoginView.OIDC_PROVIDER_SIGN_IN_BUTTON);
            oidcProviderService.disableProvider(additional.getId());
            for (OidcProviderDAO provider : enabledProviders) {
                oidcProviderService.disableProvider(provider.getId());
            }
            takeLoginScreenshot(folder + "/login-no-providers.png", theme, LoginView.SETUP_LINK);
            seleniumHandler.prepareHelpScreenshots(LoginView.LOGIN_VIEW);
            seleniumHandler.takeHelpElementScreenshot(LoginView.class, LoginView.SETUP_LINK);
            navigateTo(RecoveryView.ROUTE);
            seleniumHandler.waitForElementToBeClickable(RecoveryView.VIEW_ID);
            applyLoginTheme(theme);
            seleniumHandler.takeScreenShot(folder + "/recovery-view.png");
            seleniumHandler.prepareHelpScreenshots(RecoveryView.VIEW_ID);
            seleniumHandler.takeHelpElementScreenshot(RecoveryView.class, RecoveryView.FORM_ID);
            takeSetupScreenshots(folder, theme);
        } finally {
            try {
                for (OidcProviderDAO provider : enabledProviders) {
                    oidcProviderService.enableProvider(provider.getId());
                }
            } finally {
                try {
                    if (additional != null) {
                        oidcProviderService.deleteProvider(additional.getId());
                    }
                } finally {
                    var current = securityConfigurationService.getConfiguration();
                    current.setRecoveryPasswordHash(originalRecoveryHash);
                    current.setSetupState(originalSetupState);
                    securityConfigurationRepository.saveAndFlush(current);
                }
            }
        }
    }

    /**
     * Takes screenshots of Availability create, edit and delete dialogs
     */
    private void takeAvailabilityDialogScreenshots(String folder) throws IOException {
        // Create availability dialog
        {
            seleniumHandler.click(PersonalPage.CREATE_AVAILABILITY_BUTTON);
            seleniumHandler.waitForElementToBeClickable(AvailabilityDialog.CANCEL_BUTTON); // Wait for dialog
            takeDialogHelpElements(AvailabilityDialog.class, AvailabilityDialog.HELP_BUTTON_ID,
                    AvailabilityDialog.AVAILABILITY_START_DATE_FIELD, AvailabilityDialog.AVAILABILITY_PERCENTAGE_FIELD,
                    AvailabilityDialog.CONFIRM_BUTTON, AvailabilityDialog.CANCEL_BUTTON);
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(AvailabilityDialog.AVAILABILITY_DIALOG), AvailabilityDialog.AVAILABILITY_DIALOG, folder + "/availability-create-dialog.png");
            availabilityTester.closeDialog(AvailabilityDialog.CANCEL_BUTTON);
        }

        // Edit availability dialog
        // We'll use the current date as a reference to find a record to edit
        {
            String dateStr = lastAvailability.getStart().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            availabilityTester.clickInRowMenu(PersonalPage.AVAILABILITY_MENU_PREFIX, PersonalPage.AVAILABILITY_EDIT_PREFIX, dateStr);
            seleniumHandler.waitForElementToBeClickable(AvailabilityDialog.CANCEL_BUTTON); // Wait for dialog
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(AvailabilityDialog.AVAILABILITY_DIALOG), AvailabilityDialog.AVAILABILITY_DIALOG, folder + "/availability-edit-dialog.png");
            availabilityTester.closeDialog(AvailabilityDialog.CANCEL_BUTTON);
        }

        // Delete availability dialog
        {
            // create something we can at least try to delete
            availabilityTester.createAvailabilityConfirm(firstDay, 50);
            String dateStr = firstDay.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            availabilityTester.clickInRowMenu(PersonalPage.AVAILABILITY_MENU_PREFIX, PersonalPage.AVAILABILITY_DELETE_PREFIX, dateStr);
            seleniumHandler.waitForElementToBeClickable(ConfirmDialog.CANCEL_BUTTON); // Wait for dialog
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(ConfirmDialog.CONFIRM_DIALOG), ConfirmDialog.CONFIRM_DIALOG, folder + "/availability-delete-dialog.png");
            availabilityTester.closeConfirmDialog(ConfirmDialog.CONFIRM_BUTTON);
        }
    }

    /**
     * Prepares a sprint for the pictures of its plan: it is not started yet, one task has no person, and there is work without a sprint.
     */
    private void preparePlan() {
        Sprint sprint = peg.sprintApi.getAll().stream().filter(candidate -> candidate.getName().equals(BACKLOG_SPRINT_NAME)).findFirst().orElseThrow();
        sprint.setStatus(Status.CREATED);
        peg.sprintApi.update(sprint);
        peg.taskApi.getAll(sprint.getId()).stream().filter(task -> task.isTask() && task.getResourceId() != null).findFirst().ifPresent(task -> {
            task.setResourceId(null);
            peg.taskApi.update(task);
        });
        Sprint backlog = peg.sprintApi.getBacklogSprint();
        if (peg.taskApi.getAll(backlog.getId()).isEmpty()) {
            User user  = peg.userApi.getByEmail("christopher.paul@kassandra.org").orElseThrow();
            Task story = peg.addParentTask("Export", backlog, null, null);
            peg.addTask("Export as table", "1d", "2d", null, backlog, story, null);
            peg.addTask("Export as picture", "4h", "1d", user, backlog, story, null);
        }
    }

    private void takeBacklogElementScreenshots(ETheme theme) throws IOException {
        takeHelpElements(SprintPlan.class, SprintPlan.PAGE_TITLE_ID, theme,
                FilterBar.ID_BAR, SprintPlan.ADD_BUTTON_ID, SprintPlan.MORE_BUTTON_ID, SprintPlan.START_BUTTON_ID,
                SprintPlan.EDIT_BUTTON_ID);
        for (String id : List.of(SprintPlan.CHECK_ID, SprintPlan.HOURS_ID, SprintPlan.BACKLOG_ID)) {
            seleniumHandler.takeHelpElementScreenshot(SprintPlan.class, id);
        }
        seleniumHandler.takeHelpElementScreenshot(SprintPlan.class, SprintPlan.TASK_GRID_ID);
        seleniumHandler.takeHelpRowActionScreenshot(SprintPlan.class, TaskGrid.TASK_GRID_MENU_PREFIX);
        seleniumHandler.takeHelpElementScreenshot(SprintPlan.class, SprintPlan.GANTT_CHART_CONTAINER_ID);
        seleniumHandler.click(SprintPlan.EDIT_BUTTON_ID);
        try {
            seleniumHandler.waitForElementToBeClickable(SprintPlan.CANCEL_BUTTON_ID);
            takeHelpElements(SprintPlan.class, SprintPlan.PAGE_TITLE_ID, theme,
                    SprintPlan.SAVE_BUTTON_ID, SprintPlan.CANCEL_BUTTON_ID);
        } finally {
            seleniumHandler.click(SprintPlan.CANCEL_BUTTON_ID);
            seleniumHandler.waitForChartRendered(ChartIds.GANTT_CHART);
            seleniumHandler.prepareHelpScreenshots(SprintPlan.PAGE_TITLE_ID);
        }
        takePageHelpScreenshot(SprintPlan.class, SprintPlan.HELP_BUTTON_ID);
    }

    /**
     * Enters the edit mode of the sprint plan and takes a screenshot of the {@link DependencyDialog}.
     * <p>
     * Requires the sprint plan to be already visible with {@code sprintName} selected and the Gantt
     * chart rendered.  After the screenshot the dialog and edit mode are both cancelled, leaving
     * the sprint plan in read-only state.
     *
     * @param folder destination folder for the screenshot file
     */
    private void takeDependencyDialogScreenshots(String folder) throws IOException {
        // Resolve a leaf task in the currently-selected sprint
        List<Sprint> allSprints = peg.sprintApi.getAll();
        Sprint sprint = allSprints.stream()
                .filter(s -> s.getName().equals(BACKLOG_SPRINT_NAME))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Sprint '" + BACKLOG_SPRINT_NAME + "' not found"));
        List<Task> tasks = peg.taskApi.getAll(sprint.getId());
        Task leafTask = tasks.stream()
                .filter(t -> !t.isMilestone() && t.getParentTaskId() != null)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No leaf task found in sprint '" + BACKLOG_SPRINT_NAME + "'"));

        // Switch to edit mode
        seleniumHandler.click(SprintPlan.EDIT_BUTTON_ID);
        seleniumHandler.waitForElementToBeClickable(SprintPlan.CANCEL_BUTTON_ID);
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_CHART);
        seleniumHandler.takeScreenShot(folder + "/sprint-plan-edit-mode.png");

        // Click the dependency cell for the leaf task to open DependencyDialog
        seleniumHandler.click(TaskGrid.TASK_GRID_DEPENDENCY_PREFIX + leafTask.getName());
        seleniumHandler.waitForElementToBeClickable(DependencyDialog.CANCEL_BUTTON);
        takeDialogHelpElements(DependencyDialog.class, DependencyDialog.HELP_BUTTON_ID, DependencyDialog.CHOICES_ID,
                DependencyDialog.QUICK_EDIT_ID, DependencyDialog.SAVE_BUTTON, DependencyDialog.CANCEL_BUTTON);
        seleniumHandler.takeElementScreenShot(
                seleniumHandler.findDialogOverlayElement(DependencyDialog.DEPENDENCY_DIALOG),
                DependencyDialog.DEPENDENCY_DIALOG,
                folder + "/dependency-dialog.png");

        // Close dialog and exit edit mode
        seleniumHandler.click(DependencyDialog.CANCEL_BUTTON);
        seleniumHandler.waitForElementToBeClickable(SprintPlan.CANCEL_BUTTON_ID);
        seleniumHandler.click(SprintPlan.CANCEL_BUTTON_ID);
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_CHART);
    }

    private void takeDialogHelpElements(Class<?> dialog, String helpButtonId, String... elementIds) throws IOException {
        seleniumHandler.prepareHelpScreenshots(elementIds.length == 0 ? helpButtonId : elementIds[0]);
        seleniumHandler.takeHelpElementScreenshot(dialog, helpButtonId);
        for (String elementId : elementIds) {
            seleniumHandler.takeHelpElementScreenshot(dialog, elementId);
        }
    }

    private void takeDialogScreenshot(String dialogId, String fileName) {
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(dialogId), dialogId, fileName);
    }

    /**
     * Takes screenshots of Project create, edit and delete dialogs
     */
    private void takeFeatureDialogScreenshots(String folder) throws IOException {
        // Create project dialog
        featureTester.clickInRowMenu(Products.VERSION_GRID_MENU_BUTTON_PREFIX, Products.ADD_FEATURE_BUTTON_PREFIX, versionName);
        seleniumHandler.waitForElementToBeClickable(FeatureDialog.CANCEL_BUTTON); // Wait for dialog
        takeDialogHelpElements(FeatureDialog.class, FeatureDialog.HELP_BUTTON_ID,
                FeatureDialog.CONFIRM_BUTTON, FeatureDialog.CANCEL_BUTTON);
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(FeatureDialog.FEATURE_DIALOG), FeatureDialog.FEATURE_DIALOG, folder + "/feature-create-dialog.png");
        featureTester.closeDialog(FeatureDialog.CANCEL_BUTTON);

        // Edit project dialog - open action menu first, then edit
        featureTester.clickInRowMenu(Products.FEATURE_GRID_MENU_BUTTON_PREFIX, Products.FEATURE_GRID_EDIT_BUTTON_PREFIX, featureName);
        seleniumHandler.waitForElementToBeClickable(FeatureDialog.CANCEL_BUTTON); // Wait for dialog
        takeDialogHelpElements(FeatureDialog.class, FeatureDialog.HELP_BUTTON_ID,
                FeatureDialog.FEATURE_NAME_FIELD, FeatureDialog.GENERATE_IMAGE_BUTTON);
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(FeatureDialog.FEATURE_DIALOG), FeatureDialog.FEATURE_DIALOG, folder + "/feature-edit-dialog.png");
        featureTester.closeDialog(FeatureDialog.CANCEL_BUTTON);

        // Delete project dialog - open action menu first, then delete
        featureTester.clickInRowMenu(Products.FEATURE_GRID_MENU_BUTTON_PREFIX, Products.FEATURE_GRID_DELETE_BUTTON_PREFIX, featureName);
        seleniumHandler.waitForElementToBeClickable(ConfirmDialog.CANCEL_BUTTON); // Wait for dialog
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(ConfirmDialog.CONFIRM_DIALOG), ConfirmDialog.CONFIRM_DIALOG, folder + "/feature-delete-dialog.png");
        featureTester.closeConfirmDialog(ConfirmDialog.CANCEL_BUTTON);
    }

    private void takeHelpElements(Class<?> view, String titleId, ETheme theme, String... elementIds) throws IOException {
        seleniumHandler.prepareHelpScreenshots(titleId);
        seleniumHandler.setHelpScreenshotTheme(theme);
        for (String elementId : elementIds) {
            seleniumHandler.takeHelpElementScreenshot(view, elementId);
        }
        assertEquals(ETheme.dark.equals(theme), Boolean.TRUE.equals(seleniumHandler.executeJavaScript(
                        "return document.body.matches('[theme~=dark]') || document.documentElement.matches('[theme~=dark]')")),
                "Captured controls must use the requested theme: " + view.getSimpleName());
        seleniumHandler.prepareHelpScreenshots(titleId);
    }

    /** Takes the pictures of a list in the new style: button, filters, table and the menu of a row. */
    private void takeHelpTableElements(Class<?> view, String titleId, ETheme theme, String gridId, String createId, String menuPrefix,
                                       String... additionalIds) throws IOException {
        takeHelpElements(view, titleId, theme, createId, FilterBar.ID_BAR);
        for (String elementId : additionalIds) {
            seleniumHandler.takeHelpElementScreenshot(view, elementId);
        }
        seleniumHandler.takeHelpGridScreenshot(view, gridId);
        seleniumHandler.takeHelpRowActionScreenshot(view, menuPrefix);
        seleniumHandler.prepareHelpScreenshots(titleId);
    }

    private void takeImagePromptHelpScreenshots(String buttonId, boolean headers) throws IOException {
        takeImagePromptHelpScreenshots(buttonId, headers, null);
    }

    private void takeImagePromptHelpScreenshots(String buttonId, boolean headers, String screenshotFile) throws IOException {
        seleniumHandler.click(buttonId);
        try {
            seleniumHandler.waitForElementToBeClickable(ImagePromptDialog.ID_CANCEL_BUTTON);
            if (headers) {
                takeDialogHelpElements(ImagePromptDialog.class, ImagePromptDialog.HELP_BUTTON_ID,
                        ImagePromptDialog.ID_AVATAR_PROMPT_FIELD, ImagePromptDialog.ID_NEGATIVE_PROMPT_FIELD,
                        ImagePromptDialog.ID_HEADER_PROMPT_FIELD, ImagePromptDialog.ID_STYLE_SELECT,
                        ImagePromptDialog.ID_RANDOM_STYLE_BUTTON, "light-column", "dark-column",
                        "light-header-column", "dark-header-column", ImagePromptDialog.ID_GENERATE_BUTTON,
                        ImagePromptDialog.ID_ACCEPT_BUTTON, ImagePromptDialog.ID_CANCEL_BUTTON);
            } else {
                // Avatar-only forms use the same controls but have no header editors.
                assertTrue(seleniumHandler.getDriver().findElements(By.id(ImagePromptDialog.ID_HEADER_PROMPT_FIELD)).isEmpty());
                assertTrue(seleniumHandler.findElement(By.id(ImagePromptDialog.HELP_BUTTON_ID)).isDisplayed());
            }
            if (screenshotFile != null) {
                takeDialogScreenshot(ImagePromptDialog.IMAGE_PROMPT_DIALOG, screenshotFile);
            }
        } finally {
            seleniumHandler.click(ImagePromptDialog.ID_CANCEL_BUTTON);
        }
    }

    /**
     * Takes screenshots of Location create, edit and delete dialogs
     */
    private void takeLocationDialogScreenshots(String folder) throws IOException {
        // Create location dialog
        {
            seleniumHandler.click(PersonalPage.CREATE_LOCATION_BUTTON);
            seleniumHandler.waitForElementToBeClickable(LocationDialog.CANCEL_BUTTON); // Wait for dialog
            takeDialogHelpElements(LocationDialog.class, LocationDialog.HELP_BUTTON_ID,
                    LocationDialog.LOCATION_COUNTRY_FIELD, LocationDialog.LOCATION_STATE_FIELD,
                    LocationDialog.LOCATION_START_DATE_FIELD, LocationDialog.CONFIRM_BUTTON, LocationDialog.CANCEL_BUTTON);
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(LocationDialog.LOCATION_DIALOG), LocationDialog.LOCATION_DIALOG, folder + "/location-create-dialog.png");
            locationTester.closeDialog(LocationDialog.CANCEL_BUTTON);
        }

        // Edit location dialog
        // We'll use the current date as a reference to find a record to edit
        {
            String dateStr = lastLocation.getStart().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            locationTester.clickInRowMenu(PersonalPage.LOCATION_MENU_PREFIX, PersonalPage.LOCATION_EDIT_PREFIX, dateStr);
            seleniumHandler.waitForElementToBeClickable(LocationDialog.CANCEL_BUTTON); // Wait for dialog
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(LocationDialog.LOCATION_DIALOG), LocationDialog.LOCATION_DIALOG, folder + "/location-edit-dialog.png");
            locationTester.closeDialog(LocationDialog.CANCEL_BUTTON);
        }

        // Delete location dialog
        {
            locationTester.createLocationConfirm(firstDay, "United States (US)", "California (ca)");
            String dateStr = firstDay.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            locationTester.clickInRowMenu(PersonalPage.LOCATION_MENU_PREFIX, PersonalPage.LOCATION_DELETE_PREFIX, dateStr);
            seleniumHandler.waitForElementToBeClickable(ConfirmDialog.CANCEL_BUTTON); // Wait for dialog
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(ConfirmDialog.CONFIRM_DIALOG), ConfirmDialog.CONFIRM_DIALOG, folder + "/location-delete-dialog.png");
            locationTester.closeConfirmDialog(ConfirmDialog.CONFIRM_BUTTON);
        }
    }

    private void takeLoginScreenshot(String fileName, ETheme theme, String readyId) {
        navigateTo(LoginView.ROUTE);
        seleniumHandler.waitForElementToBeClickable(readyId);
        applyLoginTheme(theme);
        seleniumHandler.takeElementScreenShot(seleniumHandler.findElement(By.id(LoginView.LOGIN_VIEW)), LoginView.LOGIN_VIEW, fileName);
    }

    private void takeMainLayoutElementScreenshots(ETheme theme, String audience) throws IOException {
        boolean admin = "admin".equals(audience);
        seleniumHandler.setHelpScreenshotTheme(theme);
        seleniumHandler.prepareHelpScreenshots(Products.PRODUCT_LIST_PAGE_TITLE);
        seleniumHandler.takeHelpContentScreenshot(MainLayout.class, MainLayout.ID_NAVIGATION, audience);
        seleniumHandler.takeHelpElementScreenshot(MainLayout.class, MainLayout.ID_USER_MENU, audience);
        if (admin) {
            seleniumHandler.takeHelpContentScreenshot(MainLayout.class, MainLayout.ID_BREADCRUMBS, null);
            for (String id : List.of(MainLayout.ID_LOGO,
                    MainLayout.ID_ACTION_HISTORY_BUTTON, MainLayout.ID_THEME_TOGGLE)) {
                seleniumHandler.takeHelpElementScreenshot(MainLayout.class, id);
            }
            seleniumHandler.click(SideMenu.ID_SECTION_PREFIX + "sprints");
            seleniumHandler.prepareHelpScreenshots(AllSprintsList.SPRINT_LIST_PAGE_TITLE);
            for (String route : List.of(AllSprintsTimeline.ROUTE, "all-sprints-list", "sprint-board")) {
                seleniumHandler.takeHelpElementScreenshot(MainLayout.class, MainLayout.ID_TAB_BASE + route);
            }
            seleniumHandler.click(SideMenu.ID_SPRINT_PREFIX + OVERVIEW_SPRINT_NAME_DELAYED);
            seleniumHandler.waitForChartRendered(ChartIds.GANTT_BURNDOWN_CHART);
            seleniumHandler.prepareHelpScreenshots("page-header");
            seleniumHandler.takeHelpElementScreenshot(MainLayout.class, SprintOverview.MENU_ITEM_ID);
            seleniumHandler.click(SideMenu.ID_SECTION_PREFIX + "products");
            seleniumHandler.prepareHelpScreenshots(Products.PRODUCT_LIST_PAGE_TITLE);
        }
        seleniumHandler.prepareHelpMenuScreenshot(MainLayout.ID_USER_MENU);
        seleniumHandler.click(MainLayout.ID_USER_MENU);
        seleniumHandler.waitForElementToBeClickable(MainLayout.ID_USER_MENU_VIEW_PROFILE);
        seleniumHandler.takeHelpMenuScreenshot(MainLayout.class, MainLayout.ID_USER_MENU, audience);
        List<String> adminItems = List.of(MainLayout.ID_USER_MENU_IDENTITY_PROVIDERS, MainLayout.ID_USER_MENU_MANAGE_USER_GROUPS,
                MainLayout.ID_USER_MENU_MANAGE_USERS, MainLayout.ID_USER_MENU_MANAGE_WORK_WEEKS,
                MainLayout.ID_USER_MENU_MANAGE_SETTINGS, MainLayout.ID_USER_MENU_AUDIT);
        if (admin) {
            for (String id : List.of(MainLayout.ID_USER_MENU_VIEW_PROFILE, MainLayout.ID_USER_MENU_ABOUT, MainLayout.ID_USER_MENU_LOGOUT)) {
                seleniumHandler.takeHelpElementScreenshot(MainLayout.class, id);
            }
            for (String id : adminItems) {
                seleniumHandler.takeHelpElementScreenshot(MainLayout.class, id);
            }
        } else {
            seleniumHandler.pushImplicitWait(Duration.ZERO);
            try {
                for (String id : adminItems) {
                    assertTrue(seleniumHandler.getDriver().findElements(By.id(id)).isEmpty(), "User menu must not contain " + id);
                }
            } finally {
                seleniumHandler.popImplicitWait();
            }
        }
        seleniumHandler.findElement(By.id(MainLayout.ID_USER_MENU_VIEW_PROFILE)).sendKeys(Keys.ESCAPE);
        seleniumHandler.waitUntilGone(By.id(MainLayout.ID_USER_MENU_VIEW_PROFILE));
        seleniumHandler.prepareHelpScreenshots(Products.PRODUCT_LIST_PAGE_TITLE);
    }

    private void takeMainLayoutHelpScreenshots(TestInfo testInfo, String captureProduct) throws Exception {
        String userEmail = MAIN_LAYOUT_USER_NAME;
        User   helpUser  = peg.userApi.getAll().stream().filter(user -> userEmail.equals(user.getEmail())).findFirst().orElse(null);
        if (helpUser == null) {
            helpUser = peg.addUser("Jennifer Holleman", userEmail, "USER", "de", "nw",
                    firstDay, peg.eg.generateUserColor(peg.getUserIndex()), 1f, null);
        }
        assertEquals("USER", helpUser.getRoles(), "The help account must be a regular user");
        var provider = oidcProviderService.getProviders().stream().filter(candidate -> "Test Keycloak".equals(candidate.getDisplayName())).findFirst().orElseThrow();
        oidcIdentityService.linkIdentity(helpUser.getId(), provider.getRegistrationId(), getKeycloakUserSubject(userEmail));
        Product product = peg.productApi.getAll().stream().filter(candidate -> captureProduct.equals(candidate.getName())).findFirst().orElseThrow();
        productAclApi.grantUserAccess(product.getId(), helpUser.getId());
//        aboutViewTester.logout();
        for (String audience : List.of("admin", "user")) {
            boolean admin      = "admin".equals(audience);
            String  loginEmail = admin ? ADMINISTRATOR_USER_NAME : userEmail;
            aboutViewTester.login(loginEmail, "password", null, testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));
            assertTrue(seleniumHandler.findElement(By.id(MainLayout.ID_USER_MENU)).getAttribute("aria-label").contains(loginEmail), "The browser must be signed in as " + loginEmail);
            productsTester.switchToProducts();
            for (ETheme theme : List.of(ETheme.light, ETheme.dark)) {
                takeMainLayoutElementScreenshots(theme, audience);
            }
        }
    }

    private void takeMyWorkScreenshots(String folder, ETheme theme) throws IOException {
        navigateTo(MyWork.ROUTE);
        seleniumHandler.waitForElementToBeClickable(MyWork.PAGE_TITLE_ID);
        seleniumHandler.takeScreenShot(folder + "/my-work.png");
        // The whole list does not fit into one picture
        seleniumHandler.executeJavaScript("document.querySelectorAll('#" + MyWork.NEXT_TASKS_ID + " > li:nth-child(n+5)').forEach(row => row.style.display = 'none')");
        takeHelpElements(MyWork.class, MyWork.PAGE_TITLE_ID, theme, MyWork.FIRST_TASK_ID, MyWork.NEXT_TASKS_ID, MyWork.HOURS_ID, MyWork.DAYS_OFF_ID);
        takePageHelpScreenshot(MyWork.class, MyWork.HELP_BUTTON_ID);
    }

    private void takeOffDayCalendarElementScreenshots(Class<?> view, String titleId, ETheme theme) throws IOException {
        takeHelpElements(view, titleId, theme, OffDaysCalendarComponent.CALENDAR_PREV_YEAR_BTN,
                OffDaysCalendarComponent.CALENDAR_NEXT_YEAR_BTN, OffDaysCalendarComponent.LEGEND_ITEM_ID_PREFIX_VACATION,
                OffDaysCalendarComponent.LEGEND_ITEM_ID_PREFIX_SICK_LEAVE, OffDaysCalendarComponent.LEGEND_ITEM_ID_PREFIX_HOLIDAY,
                OffDaysCalendarComponent.LEGEND_ITEM_ID_PREFIX_BUSINESS_TRIP);
    }

    /**
     * Takes screenshots of OffDay create, edit and delete dialogs
     */
    private void takeOffDayDialogScreenshots(String folder) throws IOException {
        // Create availability dialog
        {
            seleniumHandler.click(PersonalPage.CREATE_OFFDAY_BUTTON);
            seleniumHandler.setDatePickerValue(OffDayDialog.OFFDAY_START_DATE_FIELD, firstDay);
            seleniumHandler.setDatePickerValue(OffDayDialog.OFFDAY_END_DATE_FIELD, lastDay);
            seleniumHandler.setComboBoxValue(OffDayDialog.OFFDAY_TYPE_FIELD, PersonalPage.describeType(OffDayType.VACATION));
            seleniumHandler.waitForElementToBeClickable(OffDayDialog.CANCEL_BUTTON); // Wait for dialog
            takeDialogHelpElements(OffDayDialog.class, OffDayDialog.HELP_BUTTON_ID,
                    OffDayDialog.OFFDAY_START_DATE_FIELD, OffDayDialog.OFFDAY_END_DATE_FIELD, OffDayDialog.OFFDAY_TYPE_FIELD,
                    OffDayDialog.CONFIRM_BUTTON, OffDayDialog.CANCEL_BUTTON);
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(OffDayDialog.OFFDAY_DIALOG), OffDayDialog.OFFDAY_DIALOG, folder + "/offday-create-dialog.png");
            offDayTester.closeDialog(OffDayDialog.CANCEL_BUTTON);
        }

        // Edit availability dialog
        {
            // Create an initial record
            offDayTester.createOffDayConfirm(firstDayRecord1, lastDayRecord1, typeRecord1);

            offDayTester.clickEditButtonForRecord(firstDayRecord1);
            seleniumHandler.waitForElementToBeClickable(OffDayDialog.CANCEL_BUTTON); // Wait for dialog
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(OffDayDialog.OFFDAY_DIALOG), OffDayDialog.OFFDAY_DIALOG, folder + "/offday-edit-dialog.png");
            offDayTester.closeDialog(OffDayDialog.CANCEL_BUTTON);
        }

        // Delete availability dialog
        {
            offDayTester.clickDeleteButtonForRecord(firstDayRecord1);
            seleniumHandler.waitForElementToBeClickable(ConfirmDialog.CANCEL_BUTTON); // Wait for dialog
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(ConfirmDialog.CONFIRM_DIALOG), ConfirmDialog.CONFIRM_DIALOG, folder + "/offday-delete-dialog.png");
            offDayTester.closeConfirmDialog(ConfirmDialog.CONFIRM_BUTTON);
        }
    }

    private void takeOidcProviderElementScreenshots(String folder, ETheme theme) throws IOException {
        takeHelpElements(OidcProviderManagementView.class, OidcProviderManagementView.PAGE_TITLE_ID, theme, OidcProviderManagementView.ADD_BUTTON_ID);
        seleniumHandler.takeHelpGridScreenshot(OidcProviderManagementView.class, OidcProviderManagementView.GRID_ID);
        seleniumHandler.takeHelpRowActionScreenshot(OidcProviderManagementView.class, OidcProviderManagementView.MENU_BUTTON_PREFIX);
        seleniumHandler.click(OidcProviderManagementView.ADD_BUTTON_ID);
        seleniumHandler.waitForElementToBeClickable(OidcProviderDialog.CONFIRM_BUTTON);
        takeDialogHelpElements(OidcProviderDialog.class, OidcProviderDialog.HELP_BUTTON_ID, OidcProviderDialog.NAME_FIELD_ID, OidcProviderDialog.ISSUER_FIELD_ID,
                OidcProviderDialog.CLIENT_ID_FIELD_ID, OidcProviderDialog.CLIENT_SECRET_FIELD_ID, OidcProviderDialog.SCOPES_FIELD_ID,
                OidcProviderDialog.CONFIRM_BUTTON, OidcProviderDialog.CANCEL_BUTTON);
        takeDialogScreenshot(OidcProviderDialog.PROVIDER_DIALOG, folder + "/identity-provider-create-dialog.png");
        seleniumHandler.closeDialog(OidcProviderDialog.CANCEL_BUTTON);
        String providerId = String.valueOf(oidcProviderService.getProviders().getFirst().getId());
        seleniumHandler.click(OidcProviderManagementView.MENU_BUTTON_PREFIX + providerId);
        seleniumHandler.click(OidcProviderManagementView.DELETE_BUTTON_PREFIX + providerId);
        seleniumHandler.waitForElementToBeClickable(ConfirmDialog.CANCEL_BUTTON);
        takeDialogScreenshot(ConfirmDialog.CONFIRM_DIALOG, folder + "/identity-provider-delete-dialog.png");
        seleniumHandler.closeDialog(ConfirmDialog.CANCEL_BUTTON);
        seleniumHandler.prepareHelpScreenshots(OidcProviderManagementView.PAGE_TITLE_ID);
        takePageHelpScreenshot(OidcProviderManagementView.class, OidcProviderManagementView.HELP_BUTTON_ID);
    }

    private void takePageHelpScreenshot(Class<?> view, String helpButtonId) throws IOException {
        seleniumHandler.takeHelpElementScreenshot(view, helpButtonId);
    }

    /**
     * Takes screenshots of Product create, edit and delete dialogs
     */
    private void takeProductDialogScreenshots(String folder) throws IOException {
        // Create product dialog
        seleniumHandler.prepareHelpDialogScreenshots();
        seleniumHandler.click(Products.CREATE_PRODUCT_BUTTON);
        seleniumHandler.waitForElementToBeClickable(ProductDialog.CANCEL_BUTTON); // Wait for dialog
        takeDialogHelpElements(ProductDialog.class, ProductDialog.PRODUCT_HELP_BUTTON,
                ProductDialog.PRODUCT_ACL_USERS_FIELD, ProductDialog.PRODUCT_ACL_GROUPS_FIELD,
                ProductDialog.CONFIRM_BUTTON, ProductDialog.CANCEL_BUTTON);
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(ProductDialog.PRODUCT_DIALOG), ProductDialog.PRODUCT_DIALOG, folder + "/product-create-dialog.png");
        productsTester.closeDialog(ProductDialog.CANCEL_BUTTON);


        // Edit product dialog - open action menu first, then edit
        productsTester.clickInRowMenu(Products.PRODUCT_GRID_MENU_BUTTON_PREFIX, Products.PRODUCT_GRID_EDIT_BUTTON_PREFIX, productName);
        seleniumHandler.waitForElementToBeClickable(ProductDialog.CANCEL_BUTTON); // Wait for dialog
        takeDialogHelpElements(ProductDialog.class, ProductDialog.PRODUCT_HELP_BUTTON,
                ProductDialog.PRODUCT_NAME_FIELD, ProductDialog.PRODUCT_PREFIX_FIELD, ProductDialog.GENERATE_IMAGE_BUTTON);
        takeImagePromptHelpScreenshots(ProductDialog.GENERATE_IMAGE_BUTTON, true,
                folder + "/product-image-prompt-dialog.png");
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(ProductDialog.PRODUCT_DIALOG), ProductDialog.PRODUCT_DIALOG, folder + "/product-edit-dialog.png");
        productsTester.closeDialog(ProductDialog.CANCEL_BUTTON);

        // Delete product dialog - open action menu first, then delete
        productsTester.clickInRowMenu(Products.PRODUCT_GRID_MENU_BUTTON_PREFIX, Products.PRODUCT_GRID_DELETE_BUTTON_PREFIX, productName);
        seleniumHandler.waitForElementToBeClickable(ConfirmDialog.CANCEL_BUTTON); // Wait for dialog
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(ConfirmDialog.CONFIRM_DIALOG), ConfirmDialog.CONFIRM_DIALOG, folder + "/product-delete-dialog.png");
        productsTester.closeConfirmDialog(ConfirmDialog.CANCEL_BUTTON);
    }

    private void takeProductElementScreenshots(ETheme theme) throws IOException {
        productsTester.selectProduct(productName);
        versionTester.selectVersion(versionName);
        takeHelpTableElements(Products.class, Products.PRODUCT_LIST_PAGE_TITLE, theme, Products.PRODUCT_GRID,
                Products.CREATE_PRODUCT_BUTTON, Products.PRODUCT_GRID_MENU_BUTTON_PREFIX);
        takePageHelpScreenshot(Products.class, Products.PRODUCT_HELP_BUTTON);
        seleniumHandler.takeHelpRowActionScreenshot(Products.class, Products.PRODUCT_GRID_ACCESS_PREFIX);
        seleniumHandler.prepareHelpScreenshots(Products.PRODUCT_LIST_PAGE_TITLE);
    }

    private void takeProductHistoryScreenshots(String folder) throws IOException {
        Product product = peg.productApi.getAll().stream().filter(p -> productName.equals(p.getName()))
                .findFirst().orElseThrow();
        try {
            productsTester.clickInRowMenu(Products.PRODUCT_GRID_MENU_BUTTON_PREFIX, Products.PRODUCT_GRID_EDIT_BUTTON_PREFIX, productName);
            seleniumHandler.setTextField(ProductDialog.PRODUCT_NAME_FIELD, productName + " - planning update");
            productsTester.closeDialog(ProductDialog.CONFIRM_BUTTON);
            UndoRedoHistory.Operation operation = undoRedoApi.history(product.getId()).getOperations().getFirst();

            seleniumHandler.click(MainLayout.ID_ACTION_HISTORY_BUTTON);
            seleniumHandler.waitForElementToBeClickable(UndoHistoryOperationDetails.SUMMARY_ID_PREFIX + operation.getId());
            seleniumHandler.takeScreenShot(folder + "/product-history.png");
            seleniumHandler.click(UndoHistoryOperationDetails.SUMMARY_ID_PREFIX + operation.getId());
            seleniumHandler.waitForElementToBeClickable(UndoHistoryOperationDetails.ACTION_ID_PREFIX + operation.getId());
            seleniumHandler.takeScreenShot(folder + "/product-history-expanded.png");

            seleniumHandler.click(UndoHistoryOperationDetails.ACTION_ID_PREFIX + operation.getId());
            seleniumHandler.waitForElementToBeClickable(UndoHistoryConfirmationDialog.CONFIRM_BUTTON);
            takeReplayHelpScreenshots("undo");
            takeDialogScreenshot(UndoHistoryConfirmationDialog.DIALOG_ID, folder + "/undo-history-confirmation-dialog.png");
            seleniumHandler.click(UndoHistoryConfirmationDialog.CONFIRM_BUTTON);
            seleniumHandler.waitForElementToBeClickable(Products.PRODUCT_GRID_NAME_PREFIX + productName);

            seleniumHandler.click(MainLayout.ID_ACTION_HISTORY_BUTTON);
            seleniumHandler.click(UndoHistoryOperationDetails.SUMMARY_ID_PREFIX + operation.getId());
            seleniumHandler.waitForElementToBeClickable(UndoHistoryOperationDetails.ACTION_ID_PREFIX + operation.getId());
            seleniumHandler.takeScreenShot(folder + "/product-history-undone.png");
            seleniumHandler.click(UndoHistoryOperationDetails.ACTION_ID_PREFIX + operation.getId());
            seleniumHandler.waitForElementToBeClickable(UndoHistoryConfirmationDialog.CANCEL_BUTTON);
            takeReplayHelpScreenshots("redo");
            takeDialogScreenshot(UndoHistoryConfirmationDialog.DIALOG_ID, folder + "/redo-history-confirmation-dialog.png");
            // Complete the replay before restoring a regular revision as the next theme's baseline.
            seleniumHandler.click(UndoHistoryConfirmationDialog.CONFIRM_BUTTON);
            seleniumHandler.waitForElementToBeClickable(Products.PRODUCT_GRID_NAME_PREFIX + productName + " - planning update");
        } finally {
            Product current = peg.productApi.getById(product.getId());
            if (!productName.equals(current.getName())) {
                current.setName(productName);
                peg.productApi.update(current);
                navigateTo(Products.ROUTE);
                seleniumHandler.waitForElementToBeClickable(Products.PRODUCT_GRID_NAME_PREFIX + productName);
            }
        }
    }

    private void takeReplayHelpScreenshots(String direction) throws IOException {
        seleniumHandler.prepareHelpScreenshots(UndoHistoryConfirmationDialog.CANCEL_BUTTON);
        for (String id : List.of(UndoHistoryConfirmationDialog.HELP_BUTTON_ID,
                UndoHistoryConfirmationDialog.CONFIRM_BUTTON, UndoHistoryConfirmationDialog.CANCEL_BUTTON)) {
            seleniumHandler.takeHelpElementScreenshot(UndoHistoryConfirmationDialog.class, id, direction);
        }
        WebElement operations = seleniumHandler.findElement(By.id(UndoHistoryConfirmationDialog.OPERATIONS_ID));
        for (WebElement details : operations.findElements(By.cssSelector("vaadin-details"))) {
            if (details.getDomAttribute("opened") == null) {
                details.click();
            }
        }
        seleniumHandler.takeHelpElementScreenshot(UndoHistoryConfirmationDialog.class,
                UndoHistoryConfirmationDialog.OPERATIONS_ID, direction);
    }

    private void takeScreenshot(TestInfo testInfo, String folder, ETheme eTheme) throws Exception {

        //-----------------
        //AboutView
        //-----------------
        aboutViewTester.login(ADMINISTRATOR_USER_NAME, "password", null, testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));
        seleniumHandler.setHelpScreenshotTheme(eTheme);
        if (false) {
        }
        navigateTo(AboutView.ROUTE);
        // Allow for checkpoint loading and generation, then wait for browser-side image decoding.
        new WebDriverWait(seleniumHandler.getDriver(), Duration.ofMinutes(10))
                .withMessage("About View banner did not finish loading before screenshot capture")
                .until(ExpectedConditions.refreshed(driver -> driver.findElements(By.cssSelector("#" + AboutView.ABOUT_VIEW + " img"))
                        .stream()
                        .anyMatch(image -> image.isDisplayed()
                                && "true".equals(image.getDomProperty("complete"))
                                && Integer.parseInt(image.getDomProperty("naturalWidth")) > 0)));
        takeHelpElements(AboutView.class, AboutView.ABOUT_PAGE_TITLE, eTheme, AboutView.ABOUT_PAGE_TITLE, AboutView.LICENSE_LINK_ID, AboutView.GITHUB_LINK_ID, MainLayout.ID_THEME_TOGGLE, MainLayout.ID_USER_MENU);
        takePageHelpScreenshot(AboutView.class, AboutView.HELP_BUTTON_ID);
        scrollToTop();
        seleniumHandler.takeScreenShot(folder + "/about-view.png");
        //-----------------
        //MyWork
        //-----------------
        takeMyWorkScreenshots(folder, eTheme);

        //-----------------
        //Products
        //-----------------
        productsTester.switchToProducts();
        takeProductElementScreenshots(eTheme);
        seleniumHandler.takeScreenShot(folder + "/products.png");
        takeProductDialogScreenshots(folder);
        takeProductHistoryScreenshots(folder);
        productsTester.selectProduct(productName);

        takeVersionDialogScreenshots(folder);
        versionTester.selectVersion(versionName);
        takeFeatureDialogScreenshots(folder);
        featureTester.selectFeature(featureName);

        //-----------------
        //AllSprintsTimeline
        //-----------------
        String listAddress = seleniumHandler.getCurrentUrl();
        navigateTo(AllSprintsTimeline.ROUTE);
        seleniumHandler.waitForChartRendered(ChartIds.SPRINTS_OVERVIEW_CHART);
        takeHelpElements(AllSprintsTimeline.class, AllSprintsTimeline.SPRINT_LIST_PAGE_TITLE, eTheme, AllSprintsTimeline.OVERVIEW_CONTAINER_ID, AllSprintsTimeline.ATTENTION_TABLE);
        scrollToTop();
        seleniumHandler.takeScreenShot(folder + "/all-sprints-timeline.png");
        seleniumHandler.getAndCheck(listAddress);

        //-----------------
        //AllSprintsList
        //-----------------
        seleniumHandler.waitForElementToBeClickable(AllSprintsList.SPRINT_LIST_PAGE_TITLE);
        takeSprintElementScreenshots(folder, eTheme);
        seleniumHandler.takeScreenShot(folder + "/all-sprints-list.png");
        // Remove the filter for one feature, so that all sprints are in the list
        seleniumHandler.click(FilterBar.ID_CLEAR_BUTTON);
        seleniumHandler.waitUntilGone(By.id(FilterBar.ID_CLEAR_BUTTON)); // the other buttons move
        seleniumHandler.waitForElementToBeClickable(AllSprintsList.CREATE_SPRINT_BUTTON);
        takeSprintDialogScreenshots(folder);
        allSprintsListTester.selectSprint(OVERVIEW_SPRINT_NAME_DELAYED);


        //-----------------
        //SprintOverview
        //-----------------
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_BURNDOWN_CHART);
        takeSprintOverviewElementScreenshots(eTheme);
        seleniumHandler.takeScreenShot(folder + "/sprint-overview-delayed.png");
        seleniumHandler.click(SideMenu.ID_SPRINT_PREFIX + OVERVIEW_SPRINT_NAME_IN_TIME);
        seleniumHandler.waitUntil(ExpectedConditions.textToBe(By.cssSelector(".smart-header-title"), OVERVIEW_SPRINT_NAME_IN_TIME));
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_BURNDOWN_CHART);
        seleniumHandler.takeScreenShot(folder + "/sprint-overview-in-time.png");
        takeClosedSprintScreenshots(folder, eTheme);

        //-----------------
        //UserProfileView
        //-----------------
        takeUserProfileScreenshots(folder, eTheme);

        //-----------------
        //PeopleGroups
        //-----------------
        seleniumHandler.click(MainLayout.ID_USER_MENU);
        seleniumHandler.click(MainLayout.ID_USER_MENU_MANAGE_USER_GROUPS);
        seleniumHandler.waitForElementToBeClickable(PeopleGroups.GROUP_LIST_PAGE_TITLE);
        takeUserGroupElementScreenshots(eTheme);
        seleniumHandler.takeScreenShot(folder + "/people-groups.png");
        takeUserGroupDialogScreenshots(folder);


        //-----------------
        //Backlog
        //-----------------
        preparePlan();
        seleniumHandler.click(SideMenu.ID_SPRINT_PREFIX + BACKLOG_SPRINT_NAME);
        seleniumHandler.waitForElementToBeClickable(SprintPlan.START_BUTTON_ID);
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_CHART);
        takeBacklogElementScreenshots(eTheme);
        seleniumHandler.takeScreenShot(folder + "/sprint-plan.png");
        takeDependencyDialogScreenshots(folder);
        //-----------------
        //SprintBoard
        //-----------------
        sprintBoardTester.switchToActiveSprints();
        if (!seleniumHandler.getDriver().findElements(By.id(FilterBar.ID_CLEAR_BUTTON)).isEmpty()) {
            seleniumHandler.click(FilterBar.ID_CLEAR_BUTTON);
            seleniumHandler.waitUntilGone(By.id(FilterBar.ID_CLEAR_BUTTON)); // the other buttons move
        }
        seleniumHandler.waitForPageLoaded(200);
        seleniumHandler.click(FilterBar.ID_ADD_BUTTON);
        seleniumHandler.setMultiSelectComboBoxValue(FilterBar.ID_CHOICE_PREFIX + SprintBoard.SPRINTS_PARAMETER, new String[]{activeSprintName});
        seleniumHandler.closePopover(FilterBar.ID_TEXT);
        seleniumHandler.waitForPageLoaded(200);
        takeActiveSprintsElementScreenshots(folder, eTheme);
        aboutViewTester.login(activeSprintUserName, "password", null, testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));
        navigateTo(SprintBoard.ROUTE);
        seleniumHandler.setHelpScreenshotTheme(eTheme);
        seleniumHandler.takeScreenShot(folder + "/sprint-board.png");
        takeActiveSprintsDialogScreenshots(folder, eTheme);
        if (false) {
        }
        //-----------------
        //PeopleUsers
        //-----------------
        aboutViewTester.login(ADMINISTRATOR_USER_NAME, "password", null, testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));
        peopleUsersTester.switchToPeopleUsers(testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));
        takeUserElementScreenshots(eTheme);
        seleniumHandler.takeScreenShot(folder + "/people-users.png");
        takeUserDialogScreenshots(folder);
        //-----------------
        //Availability
        //-----------------
        availabilityTester.openPersonalPage(testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo), null);
        takeAvailabilityDialogScreenshots(folder);

        //-----------------
        //Location
        //-----------------
        locationTester.openPersonalPage(testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo), null);
        takeLocationDialogScreenshots(folder);

        //-----------------
        //Offday
        //-----------------
        offDayTester.openPersonalPage(testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo), null);
        takeOffDayDialogScreenshots(folder);

        //-----------------
        //Work week of a user
        //-----------------
        userWorkWeekTester.openPersonalPage(testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo), null);
        takeUserWorkWeekDialogScreenshots(folder);

        //-----------------
        //PeopleWorkWeeks
        //-----------------
        peopleWorkWeeksTester.switchToPeopleWorkWeeks(testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));
        takeWorkWeekElementScreenshots(eTheme);
        seleniumHandler.takeScreenShot(folder + "/people-work-weeks.png");
        takeWorkWeekDialogScreenshots(folder);

        takeAdministrationScreenshots(folder, eTheme);
        //aboutViewTester.logout();
        takeAuthenticationScreenshots(folder, eTheme);
    }

    /**
     * Restores or generates the showcase fixture once, then captures screens, dialogs
     * and help controls in light and dark themes, including shared administrator/user navigation.
     * Needs Stable Diffusion service to run.
     * AI interactions are excluded because they need separate GPU-backed services.
     * Runs for about 5 min 0 sec generating a new set of data without Stable Diffusion.
     * Runs for about x min y sec generating a new set of data with Stable Diffusion.
     * Runs for about 12 min 30 sec to take the screenshots.
     * <p>
     * How to generate
     * run Demo with new database and pick
     *
     * @param randomCase deterministic screenshot fixture
     * @param testInfo   current test metadata
     * @throws Exception when fixture generation or screenshot capture fails
     */
    @ParameterizedTest
    @MethodSource("de.bushnaq.abdalla.kassandra.ui.RandomCases#listRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void takeScreenshots(RandomCase randomCase, TestInfo testInfo) throws Exception {
        prepareScreenshotFixture(randomCase, testInfo);
        de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService.setEnabled(true);
        if (!StableDiffusionService.isAvailable())
            throw new Exception("Stable Diffusion service is not available. Please ensure the service is running and accessible.");
        seleniumHandler.startRecording(testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));
        takeScreenshot(testInfo, "../kassandra.wiki/light-screenshots/", ETheme.light);
        takeScreenshot(testInfo, "../kassandra.wiki/dark-screenshots/", ETheme.dark);
        if (false) {
        }
        takeMainLayoutHelpScreenshots(testInfo, productName);
        aboutViewTester.login("christopher.paul@kassandra.org", "password", null, testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));
        for (ETheme theme : List.of(ETheme.light, ETheme.dark)) {
            seleniumHandler.setWindowSize(1600, 1000);
            navigateTo(Products.ROUTE);
            seleniumHandler.setHelpScreenshotTheme(theme);
            seleniumHandler.prepareHelpScreenshots(Products.PRODUCT_LIST_PAGE_TITLE);
            seleniumHandler.takeHelpElementScreenshot(Products.class, "page-layout");
            seleniumHandler.setWindowSize(480, 1000);
            seleniumHandler.prepareHelpScreenshots(Products.PRODUCT_LIST_PAGE_TITLE);
            seleniumHandler.takeHelpElementScreenshot(Products.class, "page-layout", "narrow");
            seleniumHandler.setWindowSize(1600, 1000);
        }

        seleniumHandler.waitUntilBrowserClosed(1000);
    }

    private void takeScrollableScreenshots(String id, String filePrefix) {
        // The element itself or one around it scrolls
        WebElement scroller = (WebElement) seleniumHandler.executeJavaScript("""
                let e = arguments[0];
                while (e.parentElement && !(e.scrollHeight > e.clientHeight + 1 && /auto|scroll/.test(getComputedStyle(e).overflowY))) {
                    e = e.parentElement;
                }
                e.scrollTop = 0;
                return e;
                """, seleniumHandler.findElement(By.id(id)));
        int part = 1;
        while (true) {
            seleniumHandler.takeScreenShot(filePrefix + (part == 1 ? "" : "-" + part) + ".png");
            boolean advanced = Boolean.TRUE.equals(seleniumHandler.executeJavaScript(
                    "const e = arguments[0]; const before = e.scrollTop; e.scrollTop += e.clientHeight; return e.scrollTop > before;",
                    scroller));
            if (!advanced)
                break;
            part++;
        }
    }

    private void takeServerSettingsElementScreenshots(ETheme theme, String category, List<ServerSetting> settings) throws IOException {
        takeHelpElements(ServerSettingsView.class, ServerSettingsView.PAGE_TITLE_ID, theme,
                ServerSettingsView.CATEGORY_BUTTON_PREFIX + category, ServerSettingsView.CATEGORY_TITLE_PREFIX + category);
        ServerSetting definition = settings.stream().filter(setting -> category.equals(setting.getCategoryKey())).findFirst().orElseThrow();
        if (definition.isCategoryAllowDisable()) {
            seleniumHandler.takeHelpElementScreenshot(ServerSettingsView.class, ServerSettingsView.CATEGORY_ENABLED_PREFIX + category);
        }
        for (ServerSetting setting : settings.stream().filter(candidate -> category.equals(candidate.getCategoryKey()) && SETTINGS_IN_HELP.contains(candidate.getKey())).toList()) {
            seleniumHandler.takeHelpElementScreenshot(ServerSettingsView.class, ServerSettingsView.SETTING_FIELD_PREFIX + setting.getKey());
            seleniumHandler.takeHelpElementScreenshot(ServerSettingsView.class, ServerSettingsView.SAVE_BUTTON_PREFIX + setting.getKey());
            if (setting.isTestable()) {
                seleniumHandler.takeHelpElementScreenshot(ServerSettingsView.class, ServerSettingsView.TEST_BUTTON_PREFIX + setting.getKey());
            }
            if (setting.isSecret() && setting.isConfigured()) {
                seleniumHandler.takeHelpElementScreenshot(ServerSettingsView.class, ServerSettingsView.CLEAR_BUTTON_PREFIX + setting.getKey());
            }
        }
    }

    /**
     * Takes screenshots of Sprint create, edit and delete dialogs
     */
    /**
     * Closes the late sprint to show its result, and takes it back.
     */
    private void takeClosedSprintScreenshots(String folder, ETheme theme) throws IOException {
        seleniumHandler.click(SideMenu.ID_SPRINT_PREFIX + OVERVIEW_SPRINT_NAME_DELAYED);
        seleniumHandler.waitUntil(ExpectedConditions.textToBe(By.cssSelector(".smart-header-title"), OVERVIEW_SPRINT_NAME_DELAYED));
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_BURNDOWN_CHART);
        takeHelpElements(SprintOverview.class, "page-header", theme, SprintOverview.CLOSE_SPRINT_BUTTON_ID);
        seleniumHandler.click(SprintOverview.CLOSE_SPRINT_BUTTON_ID);
        seleniumHandler.waitForElementToBeClickable(CloseSprintDialog.CONFIRM_BUTTON);
        takeDialogHelpElements(CloseSprintDialog.class, CloseSprintDialog.HELP_BUTTON_ID, CloseSprintDialog.OPEN_TASKS_ID,
                CloseSprintDialog.TARGET_FIELD, CloseSprintDialog.CONFIRM_BUTTON, CloseSprintDialog.CANCEL_BUTTON);
        takeDialogScreenshot(CloseSprintDialog.CLOSE_SPRINT_DIALOG, folder + "/close-sprint-dialog.png");
        seleniumHandler.click(CloseSprintDialog.CONFIRM_BUTTON);
        Sprint closed = peg.sprintApi.getAll().stream().filter(sprint -> OVERVIEW_SPRINT_NAME_DELAYED.equals(sprint.getName())).findFirst().orElseThrow();
        seleniumHandler.waitForElementToBeClickable(SprintOverview.REOPEN_SPRINT_BUTTON_ID);
        try {
            seleniumHandler.waitForChartRendered(ChartIds.GANTT_BURNDOWN_CHART);
            takeHelpElements(SprintOverview.class, "page-header", theme, SprintOverview.REOPEN_SPRINT_BUTTON_ID, SprintOverview.CLOSED_NUMBERS_ID,
                    SprintOverview.ESTIMATES_ID, SprintOverview.MOVED_TASKS_ID);
            scrollToTop();
            seleniumHandler.takeScreenShot(folder + "/closed-sprint.png");
            seleniumHandler.click(SprintOverview.REOPEN_SPRINT_BUTTON_ID);
            seleniumHandler.waitForElementToBeClickable(ConfirmDialog.CANCEL_BUTTON);
            takeDialogScreenshot(ConfirmDialog.CONFIRM_DIALOG, folder + "/reopen-sprint-dialog.png");
            seleniumHandler.closeDialog(ConfirmDialog.CANCEL_BUTTON);
        } finally {
            undoRedoApi.undo(peg.versionApi.getById(peg.featureApi.getById(closed.getFeatureId()).getVersionId()).getProductId());
        }
        assertEquals(Status.STARTED, peg.sprintApi.getById(closed.getId()).getStatus());
    }

    /**
     * Shows the two steps of the first setup. The caller restores the configuration.
     */
    private void takeSetupScreenshots(String folder, ETheme theme) {
        var configuration = securityConfigurationService.getConfiguration();
        String recoveryHash = configuration.getRecoveryPasswordHash();
        configuration.setSetupState(SecurityConfigurationDAO.SetupState.SETUP_REQUIRED);
        configuration.setRecoveryPasswordHash(null);
        securityConfigurationRepository.saveAndFlush(configuration);
        takeSetupScreenshot(folder + "/setup-recovery-account.png", theme, SetupView.CLAIM_SETUP_BUTTON);

        // The second step is shown when there is a recovery password
        configuration = securityConfigurationService.getConfiguration();
        configuration.setRecoveryPasswordHash(recoveryHash);
        securityConfigurationRepository.saveAndFlush(configuration);
        takeSetupScreenshot(folder + "/setup-login-provider.png", theme, SetupView.VALIDATE_PROVIDER_BUTTON);
    }

    private void takeSetupScreenshot(String fileName, ETheme theme, String readyId) {
        navigateTo(SetupView.ROUTE);
        seleniumHandler.waitForElementToBeClickable(readyId);
        applyLoginTheme(theme);
        seleniumHandler.takeScreenShot(fileName);
    }

    private void takeSprintDialogScreenshots(String folder) throws IOException {
        // Create sprint dialog
        seleniumHandler.click(AllSprintsList.CREATE_SPRINT_BUTTON);
        seleniumHandler.waitForElementToBeClickable(SprintDialog.CANCEL_BUTTON); // Wait for dialog
        takeDialogHelpElements(SprintDialog.class, SprintDialog.HELP_BUTTON_ID,
                SprintDialog.CONFIRM_BUTTON, SprintDialog.CANCEL_BUTTON);
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(SprintDialog.SPRINT_DIALOG), SprintDialog.SPRINT_DIALOG, folder + "/sprint-create-dialog.png");
        allSprintsListTester.closeDialog(SprintDialog.CANCEL_BUTTON);

        // Edit sprint dialog - open action menu first, then edit
        allSprintsListTester.clickInMenu(AllSprintsList.SPRINT_GRID_EDIT_BUTTON_PREFIX, SPRINT_OVERVIEW_NAME);
        seleniumHandler.waitForElementToBeClickable(SprintDialog.CANCEL_BUTTON); // Wait for dialog
        takeDialogHelpElements(SprintDialog.class, SprintDialog.HELP_BUTTON_ID,
                SprintDialog.SPRINT_NAME_FIELD, SprintDialog.GENERATE_IMAGE_BUTTON);
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(SprintDialog.SPRINT_DIALOG), SprintDialog.SPRINT_DIALOG, folder + "/sprint-edit-dialog.png");
        allSprintsListTester.closeDialog(SprintDialog.CANCEL_BUTTON);

        // Delete sprint dialog - open action menu first, then delete
        allSprintsListTester.clickInMenu(AllSprintsList.SPRINT_GRID_DELETE_BUTTON_PREFIX, SPRINT_OVERVIEW_NAME);
        seleniumHandler.waitForElementToBeClickable(ConfirmDialog.CANCEL_BUTTON); // Wait for dialog
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(ConfirmDialog.CONFIRM_DIALOG), ConfirmDialog.CONFIRM_DIALOG, folder + "/sprint-delete-dialog.png");
        allSprintsListTester.closeConfirmDialog(ConfirmDialog.CANCEL_BUTTON);
    }

    private void takeFilterWindowScreenshot(Class<?> view, String fileName) throws IOException {
        seleniumHandler.click(FilterBar.ID_ADD_BUTTON);
        seleniumHandler.takeHelpElementScreenshot(view, FilterBar.ID_WINDOW);
        seleniumHandler.takeElementScreenShot(seleniumHandler.findElement(By.id(FilterBar.ID_WINDOW)), FilterBar.ID_WINDOW, fileName);
        seleniumHandler.closePopover(FilterBar.ID_TEXT);
    }

    /**
     * Shows the search on a page that can be filtered, so that all three groups are visible.
     */
    private void takeSearchScreenshots(String folder) throws IOException {
        seleniumHandler.takeHelpElementScreenshot(MainLayout.class, MainLayout.ID_SEARCH_BUTTON);
        seleniumHandler.click(MainLayout.ID_SEARCH_BUTTON);
        seleniumHandler.setTextField(SearchDialog.ID_FIELD, "design");
        seleniumHandler.waitForElementToBeClickable(SearchDialog.ID_ROW_ASK);
        seleniumHandler.takeHelpElementScreenshot(MainLayout.class, SearchDialog.ID_CONTENT);
        seleniumHandler.takeElementScreenShot(seleniumHandler.findElement(By.id(SearchDialog.ID_CONTENT)), SearchDialog.ID_CONTENT, folder + "/search-dialog.png");
        seleniumHandler.closePopover(SearchDialog.ID_FIELD);
    }

    private void takeSprintOverviewElementScreenshots(ETheme theme) throws IOException {
        takeHelpElements(SprintOverview.class, "page-header", theme, SentencePanel.ID_PANEL, SprintOverview.KEY_NUMBERS_ID,
                SprintOverview.OPEN_GANTT_BURNDOWN_CHART_BUTTON_ID, SprintOverview.GANTT_BURNDOWN_CONTAINER_ID, SprintOverview.OPEN_TASKS_ID);
        takePageHelpScreenshot(SprintOverview.class, SprintOverview.HELP_BUTTON_ID);
        WebElement summary = seleniumHandler.findElement(By.cssSelector("#" + SprintOverview.ALL_NUMBERS_ID + " vaadin-details-summary"));
        seleniumHandler.executeJavaScript("arguments[0].scrollIntoView()", summary);
        summary.click();
        seleniumHandler.waitForElementToBeClickable(SprintOverview.EXPORT_XLSX_BUTTON_ID);
        takeHelpElements(SprintOverview.class, "page-header", theme, SprintOverview.ALL_NUMBERS_ID, SprintOverview.EXPORT_JSON_BUTTON_ID,
                SprintOverview.EXPORT_XML_BUTTON_ID, SprintOverview.EXPORT_XLSX_BUTTON_ID);
        summary.click();
        seleniumHandler.executeJavaScript("document.getElementById('page-header').scrollIntoView()");
    }

    private void takeSprintElementScreenshots(String folder, ETheme theme) throws IOException {
        takeHelpElements(AllSprintsList.class, AllSprintsList.SPRINT_LIST_PAGE_TITLE, theme,
                AllSprintsList.CREATE_SPRINT_BUTTON, FilterBar.ID_BAR,
                AllSprintsList.SPRINT_AI_PANEL_BUTTON, MainLayout.ID_ACTION_HISTORY_BUTTON);
        seleniumHandler.takeHelpRowActionScreenshot(AllSprintsList.class, AllSprintsList.SPRINT_GRID_MENU_BUTTON_PREFIX);
        takeFilterWindowScreenshot(AllSprintsList.class, folder + "/filter-window-sprints.png");
        seleniumHandler.prepareHelpScreenshots(AllSprintsList.SPRINT_LIST_PAGE_TITLE);
        takePageHelpScreenshot(AllSprintsList.class, AllSprintsList.HELP_BUTTON_ID);
    }

    /**
     * Takes screenshots of User create, edit and delete dialogs
     */
    private void takeUserDialogScreenshots(String folder) throws IOException {
        // Create user dialog
        if (false) {
        }
        seleniumHandler.click(PeopleUsers.CREATE_USER_BUTTON);
        seleniumHandler.waitForElementToBeClickable(UserDialog.CANCEL_BUTTON); // Wait for dialog
        takeDialogHelpElements(UserDialog.class, UserDialog.HELP_BUTTON_ID,
                UserDialog.USER_EMAIL_FIELD, UserDialog.ROLES_FIELD_ID,
                UserDialog.USER_FIRST_WORKING_DAY_PICKER, UserDialog.USER_LAST_WORKING_DAY_PICKER,
                UserDialog.USER_LOCATION_COUNTRY_COMBO, UserDialog.USER_LOCATION_STATE_COMBO, UserDialog.USER_WORK_WEEK_COMBO,
                UserDialog.CONFIRM_BUTTON, UserDialog.CANCEL_BUTTON);
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(UserDialog.USER_DIALOG), UserDialog.USER_DIALOG, folder + "/user-create-dialog.png");
        peopleUsersTester.closeDialog(UserDialog.CANCEL_BUTTON);


        // Edit user dialog - open action menu first, then edit
        // Get first user in the list
        peopleUsersTester.clickInRowMenu(PeopleUsers.USER_GRID_MENU_BUTTON_PREFIX, PeopleUsers.USER_GRID_EDIT_BUTTON_PREFIX, userName);
        seleniumHandler.waitForElementToBeClickable(UserDialog.CANCEL_BUTTON); // Wait for dialog
        takeDialogHelpElements(UserDialog.class, UserDialog.HELP_BUTTON_ID, UserDialog.USER_NAME_FIELD, UserDialog.GENERATE_IMAGE_BUTTON);
        takeImagePromptHelpScreenshots(UserDialog.GENERATE_IMAGE_BUTTON, false,
                folder + "/user-image-prompt-dialog.png");
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(UserDialog.USER_DIALOG), UserDialog.USER_DIALOG, folder + "/user-edit-dialog.png");
        peopleUsersTester.closeDialog(UserDialog.CANCEL_BUTTON);

        // Delete user dialog - open action menu first, then delete
        peopleUsersTester.clickInRowMenu(PeopleUsers.USER_GRID_MENU_BUTTON_PREFIX, PeopleUsers.USER_GRID_DELETE_BUTTON_PREFIX, userName);
        seleniumHandler.waitForElementToBeClickable(ConfirmDialog.CANCEL_BUTTON); // Wait for dialog
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(ConfirmDialog.CONFIRM_DIALOG), ConfirmDialog.CONFIRM_DIALOG, folder + "/user-delete-dialog.png");
        peopleUsersTester.closeConfirmDialog(ConfirmDialog.CANCEL_BUTTON);
    }

    private void takeUserElementScreenshots(ETheme theme) throws IOException {
        takeHelpTableElements(PeopleUsers.class, PeopleUsers.USER_LIST_PAGE_TITLE, theme, PeopleUsers.USER_GRID,
                PeopleUsers.CREATE_USER_BUTTON, PeopleUsers.USER_GRID_MENU_BUTTON_PREFIX, PeopleUsers.USER_AI_PANEL_BUTTON);
        takePageHelpScreenshot(PeopleUsers.class, PeopleUsers.HELP_BUTTON_ID);
    }

    /**
     * Takes screenshots of the {@link PeopleGroups} and the UserGroup create, edit, and delete dialogs.
     * <p>
     * The edit screenshot uses the always-present "Team" group. The delete screenshot opens the confirm
     * dialog on the always-present "All" group and then cancels, leaving the data unchanged.
     *
     * @param folder destination folder for the screenshot files
     */
    private void takeUserGroupDialogScreenshots(String folder) throws IOException {
        // Create dialog
        {
            seleniumHandler.click(PeopleGroups.CREATE_GROUP_BUTTON);
            seleniumHandler.waitForElementToBeClickable(UserGroupDialog.CANCEL_BUTTON);
            takeDialogHelpElements(UserGroupDialog.class, UserGroupDialog.HELP_BUTTON_ID,
                    UserGroupDialog.GROUP_NAME_FIELD, UserGroupDialog.GROUP_DESCRIPTION_FIELD, UserGroupDialog.GROUP_MEMBERS_FIELD,
                    UserGroupDialog.CONFIRM_BUTTON, UserGroupDialog.CANCEL_BUTTON);
            seleniumHandler.takeElementScreenShot(
                    seleniumHandler.findDialogOverlayElement(UserGroupDialog.GROUP_DIALOG),
                    UserGroupDialog.GROUP_DIALOG,
                    folder + "/user-group-create-dialog.png");
            peopleGroupsTester.closeDialog(UserGroupDialog.CANCEL_BUTTON);
        }

        // Edit dialog – use the always-present "Team" group
        {
            peopleGroupsTester.clickInRowMenu(PeopleGroups.GROUP_GRID_MENU_BUTTON_PREFIX, PeopleGroups.GROUP_GRID_EDIT_BUTTON_PREFIX, "Team");
            seleniumHandler.waitForElementToBeClickable(UserGroupDialog.CANCEL_BUTTON);
            seleniumHandler.takeElementScreenShot(
                    seleniumHandler.findDialogOverlayElement(UserGroupDialog.GROUP_DIALOG),
                    UserGroupDialog.GROUP_DIALOG,
                    folder + "/user-group-edit-dialog.png");
            peopleGroupsTester.closeDialog(UserGroupDialog.CANCEL_BUTTON);
        }

        // Delete dialog – use the always-present "All" group; cancel to leave it intact
        {
            peopleGroupsTester.clickInRowMenu(PeopleGroups.GROUP_GRID_MENU_BUTTON_PREFIX, PeopleGroups.GROUP_GRID_DELETE_BUTTON_PREFIX, "All");
            seleniumHandler.waitForElementToBeClickable(ConfirmDialog.CANCEL_BUTTON);
            seleniumHandler.takeElementScreenShot(
                    seleniumHandler.findDialogOverlayElement(ConfirmDialog.CONFIRM_DIALOG),
                    ConfirmDialog.CONFIRM_DIALOG,
                    folder + "/user-group-delete-dialog.png");
            peopleGroupsTester.closeConfirmDialog(ConfirmDialog.CANCEL_BUTTON);
        }
    }

    private void takeUserGroupElementScreenshots(ETheme theme) throws IOException {
        takeHelpTableElements(PeopleGroups.class, PeopleGroups.GROUP_LIST_PAGE_TITLE, theme, PeopleGroups.GROUP_GRID,
                PeopleGroups.CREATE_GROUP_BUTTON, PeopleGroups.GROUP_GRID_MENU_BUTTON_PREFIX);
        takePageHelpScreenshot(PeopleGroups.class, PeopleGroups.HELP_BUTTON_ID);
    }

    /** Takes the pictures of the personal page, the profile dialog and the absences of the team, without the AI image generation. */
    private void takeUserProfileScreenshots(String folder, ETheme theme) throws IOException {
        seleniumHandler.click(MainLayout.ID_USER_MENU);
        seleniumHandler.click(MainLayout.ID_USER_MENU_VIEW_PROFILE);
        seleniumHandler.waitForElementToBeClickable(PersonalPage.PAGE_TITLE_ID);
        seleniumHandler.takeScreenShot(folder + "/personal-page.png");
        takeHelpElements(PersonalPage.class, PersonalPage.PAGE_TITLE_ID, theme, PersonalPage.EDIT_PROFILE_BUTTON, PersonalPage.CREATE_OFFDAY_BUTTON,
                PersonalPage.OFFDAY_LIST, PersonalPage.AVAILABILITY_LIST, PersonalPage.CREATE_AVAILABILITY_BUTTON, PersonalPage.WORK_WEEK_LIST,
                PersonalPage.LOCATION_LIST);
        takeOffDayCalendarElementScreenshots(PersonalPage.class, PersonalPage.PAGE_TITLE_ID, theme);
        takePageHelpScreenshot(PersonalPage.class, PersonalPage.HELP_BUTTON_ID);

        seleniumHandler.click(PersonalPage.EDIT_PROFILE_BUTTON);
        seleniumHandler.waitForElementToBeClickable(ProfileDialog.SAVE_PROFILE_BUTTON);
        takeDialogHelpElements(ProfileDialog.class, ProfileDialog.HELP_BUTTON_ID, ProfileDialog.USER_NAME_FIELD, ProfileDialog.USER_EMAIL_FIELD,
                ProfileDialog.USER_COLOR_PICKER, ProfileDialog.SAVE_PROFILE_BUTTON, ProfileDialog.CANCEL_BUTTON);
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(ProfileDialog.PROFILE_DIALOG), ProfileDialog.PROFILE_DIALOG, folder + "/profile-dialog.png");
        seleniumHandler.closeDialog(ProfileDialog.CANCEL_BUTTON);

        navigateTo(Absences.ROUTE);
        seleniumHandler.waitForElementToBeClickable(Absences.PAGE_TITLE_ID);
        seleniumHandler.takeScreenShot(folder + "/absences.png");
        // A whole team does not fit into one picture
        seleniumHandler.executeJavaScript("document.querySelectorAll('.absences-row:nth-child(n+10)').forEach(row => row.style.display = 'none')");
        takeHelpElements(Absences.class, Absences.PAGE_TITLE_ID, theme, Absences.SENTENCE_ID, Absences.TIMELINE_ID,
                Absences.PRODUCT_FIELD, Absences.EARLIER_BUTTON, Absences.LATER_BUTTON, Absences.AWAY_BUTTON);
        takePageHelpScreenshot(Absences.class, Absences.HELP_BUTTON_ID);
    }

    /**
     * Takes screenshots of UserWorkWeek create, edit and delete dialogs.
     */
    private void takeUserWorkWeekDialogScreenshots(String folder) throws IOException {
        // Create dialog
        {
            seleniumHandler.click(PersonalPage.CREATE_WORK_WEEK_BUTTON);
            seleniumHandler.waitForElementToBeClickable(UserWorkWeekDialog.CANCEL_BUTTON);
            takeDialogHelpElements(UserWorkWeekDialog.class, UserWorkWeekDialog.HELP_BUTTON_ID,
                    UserWorkWeekDialog.WORK_WEEK_COMBO_FIELD, UserWorkWeekDialog.START_DATE_FIELD,
                    UserWorkWeekDialog.CONFIRM_BUTTON, UserWorkWeekDialog.CANCEL_BUTTON);
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(UserWorkWeekDialog.USER_WORK_WEEK_DIALOG), UserWorkWeekDialog.USER_WORK_WEEK_DIALOG, folder + "/user-work-week-create-dialog.png");
            userWorkWeekTester.closeDialog(UserWorkWeekDialog.CANCEL_BUTTON);
        }

        // Edit dialog
        {
            String dateStr = lastUserWorkWeek.getStart().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            userWorkWeekTester.clickInRowMenu(PersonalPage.WORK_WEEK_MENU_PREFIX, PersonalPage.WORK_WEEK_EDIT_PREFIX, dateStr);
            seleniumHandler.waitForElementToBeClickable(UserWorkWeekDialog.CANCEL_BUTTON);
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(UserWorkWeekDialog.USER_WORK_WEEK_DIALOG), UserWorkWeekDialog.USER_WORK_WEEK_DIALOG, folder + "/user-work-week-edit-dialog.png");
            userWorkWeekTester.closeDialog(UserWorkWeekDialog.CANCEL_BUTTON);
        }

        // Delete dialog – create a temporary extra assignment so the delete button is enabled
        {
            userWorkWeekTester.createWorkWeekAssignmentConfirm(firstDay, DefaultEntitiesInitializer.WORK_WEEK_5X8);
            String dateStr = firstDay.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            userWorkWeekTester.clickInRowMenu(PersonalPage.WORK_WEEK_MENU_PREFIX, PersonalPage.WORK_WEEK_DELETE_PREFIX, dateStr);
            seleniumHandler.waitForElementToBeClickable(ConfirmDialog.CANCEL_BUTTON);
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(ConfirmDialog.CONFIRM_DIALOG), ConfirmDialog.CONFIRM_DIALOG, folder + "/user-work-week-delete-dialog.png");
            userWorkWeekTester.closeConfirmDialog(ConfirmDialog.CONFIRM_BUTTON);
        }
    }

    /**
     * Takes screenshots of Version create, edit and delete dialogs.
     */
    private void takeVersionDialogScreenshots(String folder) throws IOException {
        // Create version dialog
        versionTester.clickInRowMenu(Products.PRODUCT_GRID_MENU_BUTTON_PREFIX, Products.ADD_VERSION_BUTTON_PREFIX, productName);
        seleniumHandler.waitForElementToBeClickable(VersionDialog.CANCEL_BUTTON); // Wait for dialog
        takeDialogHelpElements(VersionDialog.class, VersionDialog.HELP_BUTTON_ID, VersionDialog.VERSION_NAME_FIELD,
                VersionDialog.CONFIRM_BUTTON, VersionDialog.CANCEL_BUTTON);
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(VersionDialog.VERSION_DIALOG), VersionDialog.VERSION_DIALOG, folder + "/version-create-dialog.png");
        versionTester.closeDialog(VersionDialog.CANCEL_BUTTON);

        // Edit version dialog - open action menu first, then edit

        versionTester.clickInRowMenu(Products.VERSION_GRID_MENU_BUTTON_PREFIX, Products.VERSION_GRID_EDIT_BUTTON_PREFIX, versionName);
        seleniumHandler.waitForElementToBeClickable(VersionDialog.CANCEL_BUTTON); // Wait for dialog
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(VersionDialog.VERSION_DIALOG), VersionDialog.VERSION_DIALOG, folder + "/version-edit-dialog.png");
        versionTester.closeDialog(VersionDialog.CANCEL_BUTTON);

        // Delete version dialog - open action menu first, then delete
        versionTester.clickInRowMenu(Products.VERSION_GRID_MENU_BUTTON_PREFIX, Products.VERSION_GRID_DELETE_BUTTON_PREFIX, versionName);
        seleniumHandler.waitForElementToBeClickable(ConfirmDialog.CANCEL_BUTTON); // Wait for dialog
        seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(ConfirmDialog.CONFIRM_DIALOG), ConfirmDialog.CONFIRM_DIALOG, folder + "/version-delete-dialog.png");
        versionTester.closeConfirmDialog(ConfirmDialog.CANCEL_BUTTON);
    }

    /**
     * Takes screenshots of WorkWeek create, edit and delete dialogs.
     */
    private void takeWorkWeekDialogScreenshots(String folder) throws IOException {
        // Create dialog
        {
            seleniumHandler.click(PeopleWorkWeeks.CREATE_BUTTON);
            seleniumHandler.waitForElementToBeClickable(WorkWeekDialog.CANCEL_BUTTON);
            takeDialogHelpElements(WorkWeekDialog.class, WorkWeekDialog.HELP_BUTTON_ID,
                    WorkWeekDialog.NAME_FIELD, WorkWeekDialog.DESCRIPTION_FIELD,
                    WorkWeekDialog.DAY_ROW_ID_PREFIX + "monday", WorkWeekDialog.CONFIRM_BUTTON, WorkWeekDialog.CANCEL_BUTTON);
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(WorkWeekDialog.WORK_WEEK_DIALOG), WorkWeekDialog.WORK_WEEK_DIALOG, folder + "/work-week-create-dialog.png");
            peopleWorkWeeksTester.closeDialog(WorkWeekDialog.CANCEL_BUTTON);
        }

        // Edit dialog – use the always-present default work week
        {
            peopleWorkWeeksTester.clickInRowMenu(PeopleWorkWeeks.GRID_MENU_BUTTON_PREFIX, PeopleWorkWeeks.GRID_EDIT_BUTTON_PREFIX, DefaultEntitiesInitializer.WORK_WEEK_5X8);
            seleniumHandler.waitForElementToBeClickable(WorkWeekDialog.CANCEL_BUTTON);
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(WorkWeekDialog.WORK_WEEK_DIALOG), WorkWeekDialog.WORK_WEEK_DIALOG, folder + "/work-week-edit-dialog.png");
            peopleWorkWeeksTester.closeDialog(WorkWeekDialog.CANCEL_BUTTON);
        }

        // Delete dialog – create a temporary work week first (WORK_WEEK_5X8 cannot be deleted)
        {
            peopleWorkWeeksTester.createWorkWeekConfirm("Islamic Sun-Wed 4x8", "Sunday–Wednesday 8-hour 4 day work week with a 1-hour lunch break");
            peopleWorkWeeksTester.clickInRowMenu(PeopleWorkWeeks.GRID_MENU_BUTTON_PREFIX, PeopleWorkWeeks.GRID_DELETE_BUTTON_PREFIX, "Islamic Sun-Wed 4x8");
            seleniumHandler.waitForElementToBeClickable(ConfirmDialog.CANCEL_BUTTON);
            seleniumHandler.takeElementScreenShot(seleniumHandler.findDialogOverlayElement(ConfirmDialog.CONFIRM_DIALOG), ConfirmDialog.CONFIRM_DIALOG, folder + "/work-week-delete-dialog.png");
            peopleWorkWeeksTester.closeConfirmDialog(ConfirmDialog.CONFIRM_BUTTON);
        }
    }

    private void takeWorkWeekElementScreenshots(ETheme theme) throws IOException {
        takeHelpTableElements(PeopleWorkWeeks.class, PeopleWorkWeeks.PAGE_TITLE, theme, PeopleWorkWeeks.GRID,
                PeopleWorkWeeks.CREATE_BUTTON, PeopleWorkWeeks.GRID_MENU_BUTTON_PREFIX);
        takePageHelpScreenshot(PeopleWorkWeeks.class, PeopleWorkWeeks.HELP_BUTTON_ID);
    }

    private void takeWorklogHelpScreenshots() throws IOException {
        takeDialogHelpElements(WorklogDialog.class, WorklogDialog.HELP_BUTTON_ID,
                WorklogDialog.TIME_SPENT_FIELD, WorklogDialog.TIME_REMAINING_FIELD,
                WorklogDialog.DAY_FIELD, WorklogDialog.FULL_DAY_BUTTON, WorklogDialog.COMMENT_FIELD, WorklogDialog.DONE_FIELD,
                WorklogDialog.SAVE_BUTTON, WorklogDialog.CANCEL_BUTTON);
    }

}
