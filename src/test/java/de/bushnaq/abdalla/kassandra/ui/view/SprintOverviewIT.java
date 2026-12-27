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

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.ui.component.SentencePanel;
import de.bushnaq.abdalla.kassandra.ui.component.SideMenu;
import de.bushnaq.abdalla.kassandra.ui.dialog.TaskDialog;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractKeycloakUiTestUtil;
import de.bushnaq.abdalla.kassandra.ui.util.ChartIds;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.util.*;
import de.bushnaq.abdalla.kassandra.util.BurnDownUtil;
import de.bushnaq.abdalla.kassandra.util.NameGenerator;
import de.bushnaq.abdalla.kassandra.util.RandomCase;
import de.bushnaq.abdalla.kassandra.util.TestInfoUtil;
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
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
public class SprintOverviewIT extends AbstractKeycloakUiTestUtil {
    private static final String OTHER_SPRINT_NAME = "Other sprint";
    @Autowired
    AboutViewTester aboutViewTester;
    @Autowired
    private FeatureListViewTester    featureListViewTester;
    @Autowired
    private ProductListViewTester    productListViewTester;
    @Autowired
    private HumanizedSeleniumHandler seleniumHandler;
    @Autowired
    private SprintListViewTester     sprintListViewTester;
    @Autowired
    private VersionListViewTester    versionListViewTester;

    private static String generateFeatureName(int t) {
        return String.format("Feature-%d", t);
    }

    private int generateRandomValue(int minNumber, int maxNumber) {
        int valueCount = maxNumber - minNumber + 1;
        if (valueCount > 0) {
            return peg.random.nextInt(valueCount) + minNumber;
        }
        return (int) peg.random.nextLong(minNumber, (long) maxNumber + 1);
    }

    private void generateTasks(RandomCase randomCase) {
        peg.random.setSeed(randomCase.getSeed());
        int numberOfUsers    = generateRandomValue(randomCase.users().min(), randomCase.users().max());
        int numberOfFeatures = generateRandomValue(randomCase.stories().min(), randomCase.stories().max());
        int numberOfTasks    = generateRandomValue(randomCase.tasks().min(), randomCase.tasks().max());
        {
            peg.addRandomUsers(numberOfUsers);
            Product product = peg.addProduct(peg.nameGenerator.generateProductName(0));
            Version version = peg.addVersion(product, peg.nameGenerator.generateVersionName(0));
            Feature feature = peg.addFeature(version, peg.nameGenerator.generateFeatureName(0));
            peg.addSprint(feature, peg.nameGenerator.generateSprintName(0));
            peg.addSprint(feature, OTHER_SPRINT_NAME);
        }
        Sprint sprint = peg.getSprints().getFirst();

        Task startMilestone = peg.addTask(sprint, null, "Start", LocalDateTime.parse("2024-12-15T08:00:00"), Duration.ZERO, null, null, null, TaskMode.MANUALLY_SCHEDULED, true);
        for (int f = 0; f < numberOfFeatures; f++) {
            String featureName = generateFeatureName(f);
            Task   feature     = peg.addParentTask(featureName, sprint, null, startMilestone);
            for (int t = 0; t < numberOfTasks; t++) {
                User   user     = peg.getUsers().stream().toList().get(peg.random.nextInt(numberOfUsers));
                String duration = String.format("%dd", generateRandomValue(randomCase.taskDurationDays().min(), randomCase.taskDurationDays().max()));
                String workName = NameGenerator.generateWorkName(featureName, t);
                peg.addTask(workName, duration, null, user, sprint, feature, null);
            }
        }
    }

    /**
     * The menu opens another sprint in the same page. Nothing of the sprint before may stay.
     */
    private void checkSwitchToOtherSprint(Sprint sprint) {
        for (String name : List.of(OTHER_SPRINT_NAME, sprint.getName(), sprint.getName())) { // the last click opens the same sprint again
            seleniumHandler.click(SideMenu.ID_SPRINT_PREFIX + name);
            seleniumHandler.waitUntil(ExpectedConditions.textToBe(By.cssSelector(".smart-header-title"), name));
            seleniumHandler.waitUntil(driver -> driver.findElement(By.id(SentencePanel.ID_TEXT)).getText().startsWith(name + " "));
            seleniumHandler.waitForChartRendered(ChartIds.GANTT_BURNDOWN_CHART);
            for (String id : List.of(SentencePanel.ID_TEXT, SprintOverview.KEY_NUMBERS_ID, SprintOverview.GANTT_BURNDOWN_CONTAINER_ID)) {
                assertEquals(1, seleniumHandler.getDriver().findElements(By.id(id)).size(), id + " of " + name);
            }
        }
    }

    private static List<RandomCase> listRandomCases() {
        RandomCase[] randomCases = new RandomCase[]{//
                RandomCase.builder()
                        .testCaseIndex(1)
                        .now(OffsetDateTime.parse("2025-05-05T08:00:00+01:00"))
                        .startDate(LocalDate.parse("2024-12-15"))
                        .numberOfProducts(1, 1)
                        .numberOfVersions(1, 1)
                        .numberOfFeatures(1, 1)
                        .numberOfSprints(1, 1)
                        .taskDurationPerDay(1, 10).numberOfStories(1, 2)
                        .numberOfUsers(2, 2).numberOfUsersPerSprint(1, 2)
                        .numberOfTasks(1, 1).seed(1)
                        .build(),//
        };
        return Arrays.stream(randomCases).toList();
    }

    /**
     * Checks the numbers, the open tasks and the part with all other numbers.
     */
    private void checkOverview(Sprint sprint) {
        // The sentence is about this sprint and names no person
        String sentence = seleniumHandler.findElement(By.id(SentencePanel.ID_TEXT)).getText();
        assertTrue(sentence.startsWith(sprint.getName() + " "), sentence);
        assertTrue(peg.userApi.getAll().stream().noneMatch(user -> sentence.contains(user.getName())), sentence);
        List<String> labels = seleniumHandler.getDriver().findElements(By.cssSelector("#" + SprintOverview.KEY_NUMBERS_ID + " .sprint-overview-label"))
                .stream().map(WebElement::getText).toList();
        assertEquals(4, labels.size());
        assertEquals(List.of("Work left", "Done", "Planned end"), labels.subList(1, 4));

        List<Task> open = peg.taskApi.getAll(sprint.getId()).stream()
                .filter(task -> task.isTask() && task.isImpactOnCost() && task.getTaskStatus() != TaskStatus.DONE).toList();
        assertEquals(open.size(), seleniumHandler.getDriver().findElements(By.cssSelector("[id^='" + SprintOverview.OPEN_TASK_ID_PREFIX + "']")).size());
        if (!open.isEmpty()) {
            String linkId = SprintOverview.OPEN_TASK_ID_PREFIX + open.getFirst().getKey();
            seleniumHandler.executeJavaScript("document.getElementById(arguments[0]).scrollIntoView({block: 'center'})", linkId);
            seleniumHandler.click(linkId);
            seleniumHandler.waitUntil(ExpectedConditions.presenceOfElementLocated(By.id(TaskDialog.CANCEL_BUTTON)));
            assertEquals(open.getFirst().getName(), seleniumHandler.getTextField(TaskDialog.NAME_FIELD_ID));
            seleniumHandler.executeJavaScript("document.getElementById(arguments[0]).scrollIntoView({block: 'center'})", TaskDialog.CANCEL_BUTTON);
            seleniumHandler.closeDialog(TaskDialog.CANCEL_BUTTON);
        }

        assertFalse(seleniumHandler.findElement(By.id(SprintOverview.EXPORT_XLSX_BUTTON_ID)).isDisplayed());
        WebElement summary = seleniumHandler.findElement(By.cssSelector("#" + SprintOverview.ALL_NUMBERS_ID + " vaadin-details-summary"));
        seleniumHandler.executeJavaScript("arguments[0].scrollIntoView()", summary);
        summary.click();
        for (String id : List.of(SprintOverview.EXPORT_JSON_BUTTON_ID, SprintOverview.EXPORT_XML_BUTTON_ID, SprintOverview.EXPORT_XLSX_BUTTON_ID)) {
            seleniumHandler.waitForElementToBeClickable(id);
        }
        assertEquals(19, seleniumHandler.getDriver().findElements(By.cssSelector("#" + SprintOverview.ALL_NUMBERS_ID + " .cell-name")).size());
    }

    @ParameterizedTest
    @MethodSource("listRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void testShowProducts(RandomCase randomCase, TestInfo testInfo) throws Exception {
        TestInfoUtil.setTestMethod(testInfo, testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(this.getClass().getName(), testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        generateTasks(randomCase);
        Sprint sprint = peg.getSprints().getFirst();
        sprint.initialize();
        sprint.initUserMap(peg.userApi.getAll(sprint.getId()));
        sprint.initTaskMap(peg.taskApi.getAll(sprint.getId()), peg.worklogApi.getAll(sprint.getId()));

        levelResourcesAndPersist(testInfo, sprint, null);
        BurnDownUtil.generateWorklogs(peg, sprint, 0f, ParameterOptions.getLocalNow());
        // Only running sprints open this page from the menu
        Sprint other = peg.getSprints().stream().filter(candidate -> OTHER_SPRINT_NAME.equals(candidate.getName())).findFirst().orElseThrow();
        Task   start = peg.addTask(other, null, "Start", LocalDateTime.parse("2025-04-28T08:00:00"), Duration.ZERO, null, null, null, TaskMode.MANUALLY_SCHEDULED, true);
        Task   story = peg.addParentTask("Story", other, null, start);
        peg.addTask("Task", "10d", null, peg.getUsers().stream().toList().getFirst(), other, story, null);
        other.initialize();
        other.initUserMap(peg.userApi.getAll(other.getId()));
        other.initTaskMap(peg.taskApi.getAll(other.getId()), peg.worklogApi.getAll(other.getId()));
        levelResourcesAndPersist(testInfo, other, null);
        for (Sprint running : List.of(sprint, other)) {
            Sprint stored = peg.sprintApi.getById(running.getId());
            stored.setStatus(Status.STARTED);
            peg.sprintApi.update(stored);
        }
//        seleniumHandler.startRecording(testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));
        aboutViewTester.login(
                "christopher.paul@kassandra.org",
                "password",
                null,
                testInfo.getTestClass().get().getSimpleName(),
                generateTestCaseName(testInfo)
        );
        productListViewTester.switchToProductListView();
        productListViewTester.selectProduct(peg.nameGenerator.generateProductName(0));
        versionListViewTester.selectVersion(peg.nameGenerator.generateVersionName(0));
        featureListViewTester.selectFeature(peg.nameGenerator.generateFeatureName(0));
        sprintListViewTester.selectSprint(peg.nameGenerator.generateSprintName(0));
        seleniumHandler.waitUntil(ExpectedConditions.visibilityOfElementLocated(By.id(SprintOverview.GANTT_BURNDOWN_CONTAINER_ID)));
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_BURNDOWN_CHART);
        seleniumHandler.waitForChartRendered(ChartIds.BURNDOWN_CHART);

        checkOverview(sprint);
        checkSwitchToOtherSprint(sprint);

        WebDriver          driver     = seleniumHandler.getDriver();
        WebDriverWait      wait       = new WebDriverWait(driver, Duration.ofSeconds(30));
        JavascriptExecutor javascript = (JavascriptExecutor) driver;
        String             drawerId   = SprintOverview.HELP_BUTTON_ID + "-drawer";
        By                 drawer     = By.id(drawerId);
        By                 diagram    = By.cssSelector("#" + drawerId + " .help-vega-diagram svg");
        driver.findElement(By.id(SprintOverview.HELP_BUTTON_ID)).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(drawer));
        driver.findElement(drawer).findElement(By.xpath(".//vaadin-button[normalize-space(.)='Expand all']")).click();
        wait.until(ExpectedConditions.presenceOfElementLocated(diagram));
        assertEquals("img", driver.findElement(diagram).findElement(By.xpath("..")).getDomAttribute("role"));
        assertTrue(Boolean.TRUE.equals(javascript.executeScript(
                "return getComputedStyle(document.querySelector('#' + arguments[0] + ' .help-vega-diagram')).backgroundColor"
                        + " === 'rgba(0, 0, 0, 0)'", drawerId)));

        Dimension originalSize = driver.manage().window().getSize();
        try {
            driver.manage().window().setSize(new Dimension(650, 800));
            wait.until(webDriver -> Boolean.TRUE.equals(javascript.executeScript(
                    "const pre = document.querySelector('#' + arguments[0] + ' .help-vega-diagram');"
                            + " if (!pre || pre.scrollWidth <= pre.clientWidth || pre.getBoundingClientRect().right > window.innerWidth) return false;"
                            + " pre.scrollLeft = pre.scrollWidth; return pre.scrollLeft > 0;", drawerId)));
        } finally {
            driver.manage().window().setSize(originalSize);
        }

        javascript.executeScript(
                "const host = document.getElementById(arguments[0]).querySelector('vaadin-markdown');"
                        + " for (const [id, source] of [['help-test-valid', arguments[1]], ['help-test-invalid', arguments[2]]]) {"
                        + " const pre = document.createElement('pre'); pre.id = id;"
                        + " const code = document.createElement('code'); code.className = 'language-vega-lite';"
                        + " code.textContent = source; pre.appendChild(code); host.appendChild(pre); }",
                drawerId,
                "{\"title\":\"Other diagram\",\"description\":\"A point\",\"data\":{\"values\":[{\"x\":1}]},\"mark\":\"point\",\"encoding\":{\"x\":{\"field\":\"x\",\"type\":\"quantitative\"}}}",
                "{\"title\":\"Blocked\",\"description\":\"External data\",\"data\":{\"url\":\"https://example.invalid/data.json\"},\"mark\":\"point\"}");
        wait.until(ExpectedConditions.presenceOfElementLocated(By.cssSelector("#help-test-valid svg")));
        wait.until(ExpectedConditions.attributeToBe(By.id("help-test-invalid"), "role", "alert"));
        assertTrue(driver.findElement(By.id("help-test-invalid")).getText().contains("could not be displayed"));

        javascript.executeScript("document.getElementById(arguments[0]).click()", MainLayout.ID_THEME_TOGGLE);
        wait.until(webDriver -> Boolean.TRUE.equals(javascript.executeScript(
                "const dark = document.body.matches('[theme~=dark]') || document.documentElement.matches('[theme~=dark]');"
                        + " const svg = document.querySelector('#' + arguments[0] + ' .help-vega-diagram svg');"
                        + " return svg && svg.outerHTML.includes(dark ? '#e6edf3' : '#263746');", drawerId)));
        javascript.executeScript("document.getElementById('help-test-valid').remove(); document.getElementById('help-test-invalid').remove();");
        driver.findElement(drawer).findElement(By.cssSelector("vaadin-button[aria-label='Close help']")).click();
        seleniumHandler.waitUntilGone(drawer);
        driver.findElement(By.id(SprintOverview.HELP_BUTTON_ID)).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(drawer));
        wait.until(ExpectedConditions.presenceOfElementLocated(diagram));
    }

}
