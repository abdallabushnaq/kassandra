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

package de.bushnaq.abdalla.kassandra.ui.introduction;

import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.ai.tts.narrator.Narrator;
import de.bushnaq.abdalla.kassandra.ai.tts.narrator.NarratorAttribute;
import de.bushnaq.abdalla.kassandra.ui.introduction.util.InstructionVideo;
import de.bushnaq.abdalla.kassandra.ui.util.ChartIds;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.QualityBoard;
import de.bushnaq.abdalla.kassandra.ui.view.util.AboutViewTester;
import de.bushnaq.abdalla.kassandra.util.RandomCase;
import de.bushnaq.abdalla.kassandra.util.TestInfoUtil;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.openqa.selenium.*;
import org.openqa.selenium.interactions.Actions;
import org.openqa.selenium.interactions.WheelInput.ScrollOrigin;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Introduction video demonstrating the interactive Gantt and burndown chart on the Quality Board.
 */
@Tag("IntroductionVideo")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {
                "server.port=${test.server.port:0}",
                "spring.security.basic.enabled=false"
        }
)
@AutoConfigureMockMvc
@AutoConfigureTestRestTemplate
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
public class V16BurndownGanttChartIntroductionVideoIT extends AbstractIntroductionVideo {

    private static final String            CHART_VIEW_STATE_KEY = "kassandra.chart.quality-board-gantt-burndown.view";
    private static final NarratorAttribute NORMAL               = new NarratorAttribute()
            .withExaggeration(.5f).withCfgWeight(.5f).withTemperature(1f);
    private static final String            SPRINT_NAME          = "London";
    @Autowired
    private              AboutViewTester   aboutViewTester;

    /**
     * Configures metadata for the Burndown Gantt Chart introduction video.
     */
    @BeforeAll
    static void beforeAll() {
        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
        video.setVersion(1);
        video.setTitle("16 Burndown Gantt Chart");
        video.setDescription(
                "A guided tour of the interactive Gantt and burndown chart on Kassandra's Quality Board, "
                        + "including task inspection, zooming, work estimates, forecasts, and sprint milestones.");
    }

    /**
     * Records a guided tour of the Quality Board chart using the same deterministic random case as V01.
     *
     * @param randomCase deterministic data seed and shape used by the introduction-video suite
     * @param testInfo   JUnit test metadata used to name the recording and screenshots
     * @throws Exception if a Selenium interaction or video recording operation fails
     */
    @ParameterizedTest
    @MethodSource("de.bushnaq.abdalla.kassandra.ui.RandomCases#listRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void createVideo(RandomCase randomCase, TestInfo testInfo) throws Exception {
        seleniumHandler.setWindowSize(InstructionVideo.VIDEO_WIDTH, InstructionVideo.VIDEO_EXTENDED_HEIGHT);
        String testMethodName = testInfo.getTestMethod().orElseThrow().getName();
        String testClassName  = testInfo.getTestClass().orElseThrow().getSimpleName();
        TestInfoUtil.setTestMethod(testInfo, testMethodName + "-" + randomCase.getTestCaseIndex());
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(this.getClass().getName(), testMethodName + "-" + randomCase.getTestCaseIndex());

        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
        generateProductsIfNeeded(testInfo, randomCase);

        Narrator narrator = createIntroductionNarrator("tts/" + testClassName);
//        narrator.setEnabled(false);
        HumanizedSeleniumHandler.setHumanize(true);

        logHeader("Opening and login");
        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.VIDEO_SUBTITLE);
        startRecording();
        seleniumHandler.wait(3000);
        narrator.narrateAsync(NORMAL,
                "Hello everyone. In this video we are going to explore the Gantt and burndown chart on Kassandra's Quality Board. "
                        + "It brings the sprint schedule and real progress together so we can see how the team is tracking.");
        seleniumHandler.hideOverlay();
        aboutViewTester.login(
                "christopher.paul@kassandra.org", "password",
                "../kassandra.wiki/screenshots/login-view.png",
                testClassName, generateTestCaseName(testInfo));
        seleniumHandler.setHighlightEnabled(true);

        logHeader("Selecting the London Sprint");
        ((JavascriptExecutor) seleniumHandler.getDriver()).executeScript(
                "localStorage.removeItem(arguments[0]);", CHART_VIEW_STATE_KEY);
        seleniumHandler.click(QualityBoard.MENU_ITEM_ID);
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_BURNDOWN_CHART);
        seleniumHandler.waitForChartRendered(ChartIds.BURNDOWN_CHART);
        narrator.narrateAsync(NORMAL,
                "The Quality Board lets us choose a sprint and monitor its schedule and delivery. I have selected the London Sprint. "
                        + "The lower half is the Gantt schedule, and above it the burndown shows how much effort remains as the team logs work.");
        seleniumHandler.setComboBoxValue(QualityBoard.SPRINT_SELECTOR_ID, SPRINT_NAME);
        assertEquals(SPRINT_NAME, seleniumHandler.getComboBoxValue(QualityBoard.SPRINT_SELECTOR_ID),
                "The quality board should display the selected London sprint");
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_BURNDOWN_CHART);
        seleniumHandler.waitForChartRendered(ChartIds.BURNDOWN_CHART);

        narrator.narrate(NORMAL,
                "The combined view makes it easier to compare what was planned with what is actually happening, and to spot schedule or effort risks early.");

        WebDriver     driver        = seleniumHandler.getDriver();
        WebDriverWait browserWait   = new WebDriverWait(driver, Duration.ofSeconds(30));
        String        mainWindow    = driver.getWindowHandle();
        Point         videoPosition = driver.manage().window().getPosition();
        Dimension     videoSize     = driver.manage().window().getSize();

        logHeader("Opening the full-size chart");
        narrator.narrate(NORMAL, "Lets open the chart in its own browser window. That gives us a much larger canvas to inspect both timelines together.");
        Set<String> existingWindows = Set.copyOf(driver.getWindowHandles());
        seleniumHandler.click(QualityBoard.OPEN_GANTT_BURNDOWN_CHART_BUTTON_ID);
        String chartWindow = browserWait.until(webDriver -> webDriver.getWindowHandles().stream()
                .filter(handle -> !existingWindows.contains(handle))
                .findFirst()
                .orElse(null));
        driver.switchTo().window(chartWindow);
        driver.manage().window().setSize(videoSize);
        driver.manage().window().setPosition(videoPosition);
        seleniumHandler.resetBrowserChromeHeightCache();
        browserWait.until(webDriver -> videoSize.equals(webDriver.manage().window().getSize())
                && videoPosition.equals(webDriver.manage().window().getPosition()));
        browserWait.until(ExpectedConditions.presenceOfElementLocated(By.cssSelector("#chart svg")));
        browserWait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("#chart .gantt-inspection-viewport")));

        logHeader("Zooming in to one hundred twenty-one percent");
        narrator.narrate(NORMAL,
                "Let us zoom in to one hundred twenty-one percent. At this scale more of the schedule detail becomes readable, including task keys, "
                        + "progress bars, finer calendar divisions, and the task relationships that are too dense at a wider view.");
        dispatchAltWheel(driver, -100, 5);
        waitForZoomIndicator(browserWait, "121%");
        narrator.narrate(NORMAL,
                "We can see now holidays and sick leave days in the Gantt chart. Tasks now show progress percentage and are transparent over weekend days or vacation days."
                        + " All tasks on the critical path have a red border.");

        logHeader("Inspecting task T-36");
        narrator.narrate(NORMAL,
                "Selecting task T-36 opens this side-car details panel. It shows the task details including the tasks it depends on. "
                        + "This lets us inspect the task without leaving the chart.");
        WebElement task = browserWait.until(webDriver -> webDriver
                .findElements(By.cssSelector(".gantt-task[aria-label^='T-36']"))
                .stream()
                .findFirst()
                .orElse(null));
        String     taskId   = task.getAttribute("data-task-id");
        WebElement taskTarget = task.findElements(By.cssSelector(".task-body, text"))
                .stream()
                .filter(WebElement::isDisplayed)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Task T-36 has no visible body or label to select"));
        seleniumHandler.moveMouseToElement(taskTarget);
        taskTarget.click();
        browserWait.until(webDriver -> webDriver.findElements(By.cssSelector("#chart .gantt-inspection-layout"))
                .stream()
                .anyMatch(layout -> taskId.equals(layout.getAttribute("data-selected-task-id"))));
        browserWait.until(webDriver -> webDriver.findElements(By.cssSelector(".gantt-task.is-selected"))
                .stream()
                .anyMatch(selected -> taskId.equals(selected.getAttribute("data-task-id"))));
        WebElement taskDetails = browserWait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("#chart .gantt-task-details")));
        assertTrue(taskDetails.isDisplayed(), "The task details side-car panel should be visible");
        assertTrue(taskDetails.getText().contains("T-36"), "The visible side-car should describe task T-36");
        assertTrue(taskDetails.getText().contains("Assignee"), "The task details should show the assignee");
        seleniumHandler.wait(5000);
        taskDetails.findElement(By.cssSelector("button[aria-label='Close task details']")).click();

        logHeader("Zoom-o-meter and user values");
        dispatchAltWheel(driver, 100, 1);
        waitForZoomIndicator(browserWait, "110%");
        WebElement zoomIndicator = browserWait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("#chart .chart-zoom-indicator")));
        seleniumHandler.moveMouseToElement(zoomIndicator);
        narrator.narrate(NORMAL,
                "The zoom-o-meter at the top shows the available scale and our current position. Its threshold marks indicate when extra "
                        + "calendar and Gantt details become visible. Use Alt plus the mouse wheel to zoom in or out; the current marker moves "
                        + "along the meter as the scale changes.");
        narrator.narrate(NORMAL, "Here we have zoomed out one step to one hundred ten percent.").pause();
        dispatchAltWheel(driver, -100, 1);
        waitForZoomIndicator(browserWait, "121%");
        zoomIndicator = browserWait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("#chart .chart-zoom-indicator")));
        seleniumHandler.moveMouseToElement(zoomIndicator);
        narrator.narrate(NORMAL, "And one step back in brings us to one hundred twenty-one percent again.").pause();
        narrator.narrate(NORMAL, "The zoom level can be seen in the right upper corner of every chart.").pause();

        showUserPointTooltips(driver, narrator);

        logHeader("Horizontal scrolling");
        narrator.narrate(NORMAL,
                "I will widen the timeline scale so the full schedule extends beyond the window. Now the mouse wheel can move us through "
                        + "the dates while keeping the burndown and Gantt sections aligned.");
        demonstrateHorizontalScrolling(driver);

        logHeader("Minimum and maximum guides");
        WebElement chartViewport  = driver.findElement(By.cssSelector("#chart .gantt-inspection-viewport"));
        WebElement minEffortGuide = findVisibleGuide(driver, chartViewport, "#chart .min-effort-guide");
        seleniumHandler.moveMouseToElement(minEffortGuide);
        narrator.narrate(NORMAL,
                "The min-effort-guide is the lower bound for the sprint's remaining-work plan. For every task we estimate a minimum effort, "
                        + "and this guide uses the sum of those minimum estimates.").pause();
        WebElement maxEffortGuide = findVisibleGuide(driver, chartViewport, "#chart .max-effort-guide");
        seleniumHandler.moveMouseToElement(maxEffortGuide);
        narrator.narrate(NORMAL,
                "The max-effort-guide is the upper bound. It includes the schedule buffer tasks and the additional maximum effort estimated "
                        + "for tasks on the critical path.").pause();
        narrator.narrate(NORMAL,
                "Both guides use each task's scheduled duration and assigned availability, converted into cumulative remaining work day by day. "
                        + "They stay flat on weekends and holidays and follow the Gantt chart tasks, showing whether actual progress tracks the lean plan, "
                        + "the buffer-inclusive plan, or falls outside both.").pause();

        logHeader("Extrapolation and milestones");
        WebElement extrapolationLine = findVisibleGuide(driver, chartViewport, "#chart .extrapolation-line");
        seleniumHandler.moveMouseToElement(extrapolationLine);
        narrator.narrate(NORMAL,
                "The green or red dotted extrapolation line extrapolates the current work rate forward to estimate when the remaining work will finish. Its endpoint "
                        + "is the estimated release milestone, and its color indicates whether that forecast is before or after the planned sprint end.").pause();
        narrator.narrate(NORMAL,
                "The timeline milestones make the dates easy to compare: S is the sprint start, N is today, E is the planned sprint end, "
                        + "and R is the estimated release.").pause();

        logHeader("Closing");
        narrator.narrate(NORMAL,
                "The Gantt and burndown chart combines the schedule, actual work, estimates, and forecast in one interactive view. "
                        + "It gives the team an early warning when the plan needs attention. Thanks for watching.").pause();
        narrator.pauseIfDisabled(3000);
        driver.close();
        driver.switchTo().window(mainWindow);
        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.COPYLEFT_SUBTITLE);
        seleniumHandler.waitUntilBrowserClosed(5000);
    }

    private void demonstrateHorizontalScrolling(WebDriver driver) {
        WebElement   viewport = driver.findElement(By.cssSelector("#chart .gantt-inspection-viewport"));
        ScrollOrigin origin   = ScrollOrigin.fromElement(viewport);
        dispatchShiftWheel(driver, -100, 3);
        double initialOffset = getStoredScrollOffset(driver);
        int    direction     = 600;
        new Actions(driver).scrollFromOrigin(origin, direction, 0).perform();
        seleniumHandler.wait(500);
        double newOffset = getStoredScrollOffset(driver);
        if (Double.compare(initialOffset, newOffset) == 0) {
            direction = -direction;
            new Actions(driver).scrollFromOrigin(origin, direction, 0).perform();
            seleniumHandler.wait(500);
            newOffset = getStoredScrollOffset(driver);
        }
        assertTrue(Double.compare(initialOffset, newOffset) != 0,
                "Mouse-wheel input should scroll the London sprint chart horizontally; scroll offset remained " + initialOffset);
        new Actions(driver).scrollFromOrigin(origin, -direction, 0).perform();
    }

    private void dispatchAltWheel(WebDriver driver, int deltaY, int count) {
        WebElement viewport = driver.findElement(By.cssSelector("#chart .gantt-inspection-viewport"));
        Actions    actions  = new Actions(driver).moveToElement(viewport).keyDown(Keys.ALT);
        for (int i = 0; i < count; i++) {
            actions.scrollFromOrigin(ScrollOrigin.fromElement(viewport), 0, deltaY);
        }
        actions.keyUp(Keys.ALT).perform();
    }

    private void dispatchShiftWheel(WebDriver driver, int deltaY, int count) {
        WebElement viewport = driver.findElement(By.cssSelector("#chart .gantt-inspection-viewport"));
        Actions    actions  = new Actions(driver).moveToElement(viewport).keyDown(Keys.SHIFT);
        for (int i = 0; i < count; i++) {
            actions.scrollFromOrigin(ScrollOrigin.fromElement(viewport), 0, deltaY);
        }
        actions.keyUp(Keys.SHIFT).perform();
        seleniumHandler.wait(500);
    }

    private WebElement findVisibleGuide(WebDriver driver, WebElement viewport, String selector) {
        Rectangle viewportBounds = viewport.getRect();
        for (WebElement guide : driver.findElements(By.cssSelector(selector))) {
            Rectangle bounds  = guide.getRect();
            int       centerX = bounds.getX() + bounds.getWidth() / 2;
            int       centerY = bounds.getY() + bounds.getHeight() / 2;
            if (centerX >= viewportBounds.getX() && centerX <= viewportBounds.getX() + viewportBounds.getWidth()
                    && centerY >= viewportBounds.getY() && centerY <= viewportBounds.getY() + viewportBounds.getHeight()) {
                return guide;
            }
        }
        throw new IllegalStateException("Expected a visible chart guide matching " + selector);
    }

    private double getStoredScrollOffset(WebDriver driver) {
        Object value = ((JavascriptExecutor) driver).executeScript(
                "const state = JSON.parse(localStorage.getItem(arguments[0]) || 'null');"
                        + "return state ? state.scrollOffset : null;",
                CHART_VIEW_STATE_KEY);
        return value == null ? Double.NaN : Double.parseDouble(value.toString());
    }

    private void showUserPointTooltips(WebDriver driver, Narrator narrator) throws Exception {
        WebDriverWait           wait           = new WebDriverWait(driver, Duration.ofSeconds(15));
        WebElement              viewport       = driver.findElement(By.cssSelector("#chart .gantt-inspection-viewport"));
        Rectangle               viewportBounds = viewport.getRect();
        Map<String, WebElement> topPoints      = new LinkedHashMap<>();

        for (WebElement point : driver.findElements(By.cssSelector("#chart circle.burndown-actual-point"))) {
            String author = point.getAttribute("data-author");
            if (author == null || author.isBlank()) {
                continue;
            }
            Rectangle bounds  = point.getRect();
            int       centerX = bounds.getX() + bounds.getWidth() / 2;
            int       centerY = bounds.getY() + bounds.getHeight() / 2;
            if (centerX < viewportBounds.getX() || centerX > viewportBounds.getX() + viewportBounds.getWidth()
                    || centerY < viewportBounds.getY() || centerY > viewportBounds.getY() + viewportBounds.getHeight()) {
                continue;
            }
            WebElement current = topPoints.get(author);
            if (current == null || bounds.getY() < current.getRect().getY()) {
                topPoints.put(author, point);
            }
        }

        if (topPoints.size() < 3) {
            throw new IllegalStateException("Expected at least three visible user burndown points, found " + topPoints.size());
        }

        int shown = 0;
        for (Map.Entry<String, WebElement> entry : topPoints.entrySet()) {
            if (shown++ == 3) {
                break;
            }
            seleniumHandler.moveMouseToElement(entry.getValue());
            if (HumanizedSeleniumHandler.isSeleniumHeadless()) {
                // The humanized mouse does not move in headless mode, but the tooltip needs a real hover.
                new Actions(driver).moveToElement(entry.getValue()).perform();
            }

            String author = entry.getKey();
            wait.until(webDriver -> webDriver.findElements(By.cssSelector("#chart .burndown-point-readout")).stream()
                    .anyMatch(readout -> readout.isDisplayed() && readout.getText().contains(author)));
            wait.until(webDriver -> webDriver.findElements(By.cssSelector("#chart circle.burndown-point-marker")).stream()
                    .anyMatch(marker -> marker.getAttribute("display") == null));
            seleniumHandler.wait(5000);
            narrator.narrate(NORMAL,
                    "Hovering over " + author + "'s value shows the date, total remaining effort, and this person's contribution. "
                            + "The vertical guide and marker pinpoint the exact value on the chart.").pause();
        }
    }

    private void waitForZoomIndicator(WebDriverWait wait, String percentage) {
        wait.until(webDriver -> webDriver.findElements(By.cssSelector("#chart .chart-zoom-indicator")).stream()
                .anyMatch(indicator -> indicator.getText().contains("Zoom: " + percentage)));
    }
}
