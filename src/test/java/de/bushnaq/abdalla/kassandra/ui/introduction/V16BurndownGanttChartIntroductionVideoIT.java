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
import de.bushnaq.abdalla.kassandra.ui.component.SideMenu;
import de.bushnaq.abdalla.kassandra.ui.util.ChartIds;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.SprintOverview;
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
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Introduction video demonstrating the interactive Gantt and burndown chart on the sprint overview.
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

    private static final String            CHART_VIEW_STATE_KEY = "kassandra.chart.sprint-overview-gantt-burndown.view";
    /**
     * Horizontal chart position, at which the guides are far enough apart to point at one of them.
     */
    private static final NarratorAttribute NORMAL               = new NarratorAttribute()
            .withExaggeration(.5f).withCfgWeight(.5f).withTemperature(1f);
    private static final String            NARRATOR_NAME        = "Christopher Paul";
    private static final int               REPLAY_DAYS          = 25;
    private static final String            SPRINT_NAME          = "London";
    @Autowired
    private              AboutViewTester   aboutViewTester;

    /**
     * Configures metadata for the Burndown Gantt Chart introduction video.
     */
    @BeforeAll
    static void beforeAll() {
        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
        video.setVersion(4);
        video.setTitle("16 Burndown Gantt Chart");
        video.setDescription(
                "How to read the Gantt and burndown chart on the overview of a sprint in Kassandra: remaining work, guardrails, "
                        + "delivery buffer, critical path, milestones, and release forecast, including zooming and the replay slider.");
    }

    /**
     * Records a guided tour of the sprint overview chart using the same deterministic random case as V01.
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

        Narrator narrator = createIntroductionNarrator("cache/tts/" + testClassName);
//        narrator.setEnabled(false);
        HumanizedSeleniumHandler.setHumanize(true);

        logHeader("Opening and login");
        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.VIDEO_SUBTITLE);
        startRecording();
        narrator.pause(3000);
        narrator.narrateAsync(NORMAL,
                "Hi everyone, Christopher Paul here from kassandra.org. Today we're going to learn how to read the Gantt and burndown chart. "
                        + "It answers the two questions that come up in every sprint: are we on track, and when will we be done?");
        seleniumHandler.hideOverlay();
        aboutViewTester.login(
                "christopher.paul@kassandra.org", "password",
                null,
                testClassName, generateTestCaseName(testInfo));
        seleniumHandler.setHighlightEnabled(true);

        logHeader("Selecting the London Sprint");
        ((JavascriptExecutor) seleniumHandler.getDriver()).executeScript(
                "localStorage.removeItem(arguments[0]);", CHART_VIEW_STATE_KEY);
        narrator.narrateAsync(NORMAL, "You find the chart on the overview of a sprint. I will open the London sprint, which is still in progress.");
        seleniumHandler.click(SideMenu.ID_SPRINT_PREFIX + SPRINT_NAME);
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_BURNDOWN_CHART);
        seleniumHandler.waitForChartRendered(ChartIds.BURNDOWN_CHART);
        assertEquals(SPRINT_NAME, seleniumHandler.findElement(By.cssSelector(".smart-header-title")).getText(),
                "The overview should display the London sprint");
        narrator.narrate(NORMAL, "The chart has two halves that share the same dates.").pause();
        narrator.narrateAsync(NORMAL, "The lower half is the Gantt chart. It is our plan: who works on which task, and when.");
        moveMouseTo(seleniumHandler.getDriver(), findMiddleElement(seleniumHandler.getDriver(), ".gantt-task"));
        awaitNarration(narrator);
        narrator.pause();
        narrator.narrateAsync(NORMAL,
                "The upper half is the burndown chart. It shows how much work is left, day by day. As the team logs work, it goes down. "
                        + "When it reaches zero, the sprint is done.");
        moveMouseTo(seleniumHandler.getDriver(), findMiddleElement(seleniumHandler.getDriver(), ".burndown-actual-work polygon"));
        awaitNarration(narrator);
        narrator.pause();

        WebDriver     driver        = seleniumHandler.getDriver();
        WebDriverWait browserWait   = new WebDriverWait(driver, Duration.ofSeconds(30));
        String        mainWindow    = driver.getWindowHandle();
        Point         videoPosition = driver.manage().window().getPosition();
        Dimension     videoSize     = driver.manage().window().getSize();
        long          mainBarHeight = browserBarHeight(driver);

        logHeader("Opening the full-size chart");
        narrator.narrateAsync(NORMAL, "Let's open the chart in its own window, so that we have more room.");
        Set<String> existingWindows = Set.copyOf(driver.getWindowHandles());
        seleniumHandler.click(SprintOverview.OPEN_GANTT_BURNDOWN_CHART_BUTTON_ID);
        String chartWindow = browserWait.until(webDriver -> webDriver.getWindowHandles().stream()
                .filter(handle -> !existingWindows.contains(handle))
                .findFirst()
                .orElse(null));
        driver.switchTo().window(chartWindow);
        driver.manage().window().setSize(videoSize);
        // The recorder keeps capturing the content area of the main window. The bar of a popup window is lower,
        // so move the popup down, otherwise the top of the page is cut off in the video.
        Point chartPosition = videoPosition.moveBy(0, (int) (mainBarHeight - browserBarHeight(driver)));
        driver.manage().window().setPosition(chartPosition);
        seleniumHandler.resetBrowserChromeHeightCache();
        browserWait.until(webDriver -> videoSize.equals(webDriver.manage().window().getSize())
                && chartPosition.equals(webDriver.manage().window().getPosition()));
        browserWait.until(ExpectedConditions.presenceOfElementLocated(By.cssSelector("#chart svg")));
        browserWait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("#chart .gantt-inspection-viewport")));

        logHeader("Zooming");
        narrator.narrateAsync(NORMAL, "To zoom in, hold the Alt key and turn the mouse wheel.");
        dispatchAltWheel(driver, -100, 5);
        waitForZoomIndicator(browserWait, "121%");
        awaitNarration(narrator);
        narrator.narrate(NORMAL,
                "The closer we get, the more detail the chart shows. Now we also see the task keys, the progress of each task "
                        + "in percent, and which days are weekends or holidays.").pause();
        narrator.narrateAsync(NORMAL, "When I zoom out one step, the task keys and percentages disappear.");
        dispatchAltWheel(driver, 100, 1);
        waitForZoomIndicator(browserWait, "110%");
        awaitNarration(narrator);
        narrator.narrateAsync(NORMAL, "One step back in, and they return.");
        dispatchAltWheel(driver, -100, 1);
        waitForZoomIndicator(browserWait, "121%");
        awaitNarration(narrator);
        narrator.pause();

        logHeader("Reading the burndown");
        narrator.narrateAsync(NORMAL, "Let's read the burndown chart first. The scale on the left is the remaining work, here in hours.");
        moveMouseTo(driver, findMiddleElement(driver, "#chart .y-axis-label"));
        awaitNarration(narrator);
        narrator.narrateAsync(NORMAL, "Every color is one person, and it is the same color as their tasks in the Gantt chart.");
        moveMouseTo(driver, findMiddleElement(driver, "#chart .burndown-actual-work polygon"));
        awaitNarration(narrator);
        narrator.narrateAsync(NORMAL, "The upper edge of all colors is the remaining work of the whole team.");
        seleniumHandler.moveMouseAlong(findUpperEdge(driver), narrator.getLength());
        awaitNarration(narrator);
        narrator.pause();
        showUserPointTooltips(driver, narrator);

        logHeader("Guides");
        List<Point> lowerGuardrail = findLine(driver, "#chart .min-effort-guide");
        List<Point> upperGuardrail = findLine(driver, "#chart .max-effort-guide");
        narrator.narrateAsync(NORMAL,
                "But is this good or bad? That is what the two guardrails are for. They are calculated from the Gantt chart, "
                        + "and show how the remaining work should go down if everything goes to plan.");
        seleniumHandler.moveMouseAlong(upperGuardrail, narrator.getLength());
        awaitNarration(narrator);
        narrator.narrateAsync(NORMAL, "This is the lower guardrail. It uses the minimum estimate of every task.");
        seleniumHandler.moveMouseAlong(lowerGuardrail, narrator.getLength());
        awaitNarration(narrator);
        narrator.pause();
        narrator.narrateAsync(NORMAL, "This is the upper guardrail. It adds the delivery buffer.");
        seleniumHandler.moveMouseAlong(upperGuardrail, narrator.getLength());
        awaitNarration(narrator);
        narrator.narrateAsync(NORMAL,
                "The buffer is the gray task at the end of the Gantt chart. "
                        + "Its size is the difference between the maximum and the minimum estimates of all tasks on the critical path.");
        moveMouseTo(driver, findChartElement(driver, "#chart .gantt-task[aria-label*='Delivery buffer'] .task-body"));
        awaitNarration(narrator);
        narrator.pause();
        narrator.narrateAsync(NORMAL, "So here is how to read it. If the remaining work follows the lower guardrail, everything goes to plan.");
        seleniumHandler.moveMouseAlong(lowerGuardrail, narrator.getLength());
        awaitNarration(narrator);
        Point lower = lowerGuardrail.get(lowerGuardrail.size() / 4);
        Point upper = upperGuardrail.get(upperGuardrail.size() / 4);
        narrator.narrateAsync(NORMAL, "Between the guardrails, we are using up our buffer.");
        seleniumHandler.moveMouseAlong(List.of(new Point((lower.getX() + upper.getX()) / 2, (lower.getY() + upper.getY()) / 2)), Duration.ZERO);
        awaitNarration(narrator);
        narrator.narrateAsync(NORMAL, "Above the upper guardrail, the buffer is gone, and the sprint is at risk.");
        seleniumHandler.moveMouseAlong(List.of(upper.moveBy(0, -40)), Duration.ZERO);
        awaitNarration(narrator);
        narrator.pause();
        narrator.narrateAsync(NORMAL, "In this sprint, the remaining work is far above the upper guardrail, from the first day until today.");
        seleniumHandler.moveMouseAlong(findUpperEdge(driver), narrator.getLength());
        awaitNarration(narrator);
        narrator.narrate(NORMAL,
                "The tasks turned out to be much bigger than we had estimated. Even our maximum estimates were too optimistic. That is a clear warning.").pause();
        showRemainingWorkOfToday(driver, narrator);

        logHeader("Gantt chart");
        narrator.narrateAsync(NORMAL,
                "So let's look at the Gantt chart. A small letter marks a day on which somebody is not available: H is a public holiday, S is sick leave, "
                        + "and V is vacation. The strong part of a bar is finished, and the pale part is still open. "
                        + "Tasks with a red border are on the critical path. If one of them is late, the whole sprint is late.");
        moveMouseTo(driver, findMiddleElement(driver, "#chart .gantt-task"));
        awaitNarration(narrator);
        narrator.pause();
        inspectTask(driver, browserWait, narrator);

        logHeader("Milestones and forecast");
        narrator.narrate(NORMAL, "Now to the second question: when will we be done? For this, we look at the names on the right side of the burndown chart.");
        narrator.narrateAsync(NORMAL, "The red line marks today in both charts.");
        moveMouseTo(driver, findLabel(driver, "Today"));
        awaitNarration(narrator);
        narrator.pause();
        narrator.narrateAsync(NORMAL, "This is the planned end of the sprint.");
        moveMouseTo(driver, findLabel(driver, "Planned end"));
        awaitNarration(narrator);
        narrator.pause();
        narrator.narrateAsync(NORMAL, "The forecast is much later, so I scroll to the right.");
        ScrollOrigin chart = ScrollOrigin.fromElement(driver.findElement(By.cssSelector("#chart .gantt-inspection-viewport")));
        scrollHorizontally(driver, chart, 1200);
        awaitNarration(narrator);
        assertTrue(isInsideViewport(driver, findMiddleElement(driver, "#chart .y-axis-label")), "The hours should stay visible when the chart is scrolled");
        WebElement forecast = findLabel(driver, "Forecast");
        assertTrue(forecast.getText().startsWith("Forecast, May"), "The narration says that the work takes until May, but the chart says " + forecast.getText());
        narrator.narrateAsync(NORMAL, "This is the forecast. On this day, we expect to be done.");
        moveMouseTo(driver, forecast);
        awaitNarration(narrator);
        narrator.pause();
        List<Point> forecastLine = findLine(driver, "#chart .extrapolation-line");
        narrator.narrateAsync(NORMAL,
                "It comes from this dashed line. Kassandra plays the rest of the sprint, day by day, until no work is left. Everybody works on their own tasks, "
                        + "at the pace of the work they have logged so far, and only on days on which they are there.");
        seleniumHandler.moveMouseAlong(forecastLine, narrator.getLength());
        awaitNarration(narrator);
        narrator.pause();
        narrator.narrate(NORMAL, "Here, all the work that is left is mine, and I only work half days.");
        int size = forecastLine.size();
        narrator.narrateAsync(NORMAL, "The line is flat on weekends, on holidays, and during my vacation in April.");
        seleniumHandler.moveMouseAlong(forecastLine.subList(size * 35 / 100, size * 58 / 100), narrator.getLength()); // the vacation
        awaitNarration(narrator);
        narrator.narrateAsync(NORMAL,
                "So it takes until May. That is later than the planned end, so the line is red. If we were on time, it would be green.");
        moveMouseTo(driver, forecast);
        awaitNarration(narrator);
        narrator.pause();

        demonstrateReplay(driver, browserWait, narrator);

        logHeader("Horizontal scrolling");
        narrator.narrateAsync(NORMAL, "For long sprints, hold the Shift key and turn the mouse wheel. This makes the days wider, but keeps the text size.");
        dispatchShiftWheel(driver, -100, 3);
        awaitNarration(narrator);
        narrator.narrateAsync(NORMAL,
                "If the chart does not fit into the window, scroll sideways, or drag it with the left mouse button. Both halves always move together.");
        demonstrateHorizontalScrolling(driver);
        awaitNarration(narrator);
        dispatchShiftWheel(driver, 100, 1);

        logHeader("Closing");
        narrator.narrate(NORMAL,
                "Let's sum it up. First, compare the remaining work with the two guardrails. Then check if the forecast is before the planned end. "
                        + "And if something looks wrong, the Gantt chart shows you where to look. Thanks for watching!").pause();
        narrator.pauseIfDisabled(3000);
        driver.close();
        driver.switchTo().window(mainWindow);
        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.COPYLEFT_SUBTITLE);
        seleniumHandler.waitUntilBrowserClosed(5000);
    }

    /**
     * Waits until the most recent asynchronous narration has been played.
     */
    private void awaitNarration(Narrator narrator) throws Exception {
        if (narrator.getPlayback() != null) {
            narrator.getPlayback().await();
        }
    }

    /**
     * Returns the height of the title and address bar above the content of the current window.
     */
    private long browserBarHeight(WebDriver driver) {
        return ((Number) ((JavascriptExecutor) driver).executeScript("return window.outerHeight - window.innerHeight;")).longValue();
    }

    /**
     * Scrolls the chart sideways and back, and verifies that it moved.
     */
    private void demonstrateHorizontalScrolling(WebDriver driver) {
        WebElement   viewport      = driver.findElement(By.cssSelector("#chart .gantt-inspection-viewport"));
        ScrollOrigin origin        = ScrollOrigin.fromElement(viewport);
        double       initialOffset = getStoredScrollOffset(driver);
        int          distance      = 600;
        scrollHorizontally(driver, origin, distance);
        double newOffset = getStoredScrollOffset(driver);
        if (Double.compare(initialOffset, newOffset) == 0) {
            distance = -distance;
            scrollHorizontally(driver, origin, distance);
            newOffset = getStoredScrollOffset(driver);
        }
        assertTrue(Double.compare(initialOffset, newOffset) != 0,
                "Mouse-wheel input should scroll the London sprint chart horizontally; scroll offset remained " + initialOffset);
        seleniumHandler.wait(1000);
        scrollHorizontally(driver, origin, -distance);
    }

    /**
     * Scrolls back and zooms out, until the start of the sprint, the replay slider and the forecast are visible together.
     */
    private void showWholeSprint(WebDriver driver) {
        ScrollOrigin chart = ScrollOrigin.fromElement(driver.findElement(By.cssSelector("#chart .gantt-inspection-viewport")));
        scrollHorizontally(driver, chart, -1200);
        dispatchAltWheel(driver, 100, 3);
        seleniumHandler.wait(300);
        // Leave only the space for the hours at the left, so that the forecast fits in at the right
        double zoom = .91;
        new Actions(driver).scrollFromOrigin(chart, (int) ((findUpperEdge(driver).getFirst().getX() - 100) / zoom), 0).perform();
        seleniumHandler.wait(300);
        findLabel(driver, "Forecast");
        assertTrue(findUpperEdge(driver).getFirst().getX() > 60, "The start of the sprint should be visible during the replay");
    }

    /**
     * Moves the replay slider back in time and returns it to today.
     */
    private void demonstrateReplay(WebDriver driver, WebDriverWait wait, Narrator narrator) throws Exception {
        logHeader("Replay slider");
        int today = getReplayDay(driver);
        narrator.narrateAsync(NORMAL,
                "The chart can also travel back in time. This red handle is the replay slider. You can drag it with the mouse, or use the arrow keys.");
        showWholeSprint(driver);
        moveMouseTo(driver, findChartElement(driver, "#chart [data-replay-slider] circle"));
        awaitNarration(narrator);
        ((JavascriptExecutor) driver).executeScript("document.querySelector('#chart [data-replay-slider]').focus();");
        narrator.narrateAsync(NORMAL,
                "I will go back day by day. The remaining work, the forecast, and the progress of every task are calculated again for the selected day. "
                        + "The plan and the guardrails stay as they are.");
        for (int step = 1; step <= REPLAY_DAYS; step++) {
            new Actions(driver).sendKeys(Keys.ARROW_LEFT).perform();
            waitForReplayDay(wait, today - step);
            seleniumHandler.wait(400);
        }
        awaitNarration(narrator);
        narrator.narrate(NORMAL, "This was the end of February. The total work was still smaller, and the forecast was about two weeks earlier. "
                + "This way, you can see how a sprint has changed over time.").pause();
        narrator.narrateAsync(NORMAL, "The End key brings us back to today.");
        new Actions(driver).sendKeys(Keys.END).perform();
        waitForReplayDay(wait, today);
        awaitNarration(narrator);
        narrator.pause();
    }

    private void dispatchAltWheel(WebDriver driver, int deltaY, int count) {
        // The chart zooms at the mouse, so the start of the sprint stays where it is
        Point start = findUpperEdge(driver).getFirst();
        seleniumHandler.moveMouseAlong(List.of(start), Duration.ZERO);
        Actions actions = new Actions(driver).keyDown(Keys.ALT);
        for (int i = 0; i < count; i++) {
            actions.scrollFromOrigin(ScrollOrigin.fromViewport(start.getX(), start.getY()), 0, deltaY);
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

    private WebElement findChartElement(WebDriver driver, String selector) {
        return new WebDriverWait(driver, Duration.ofSeconds(15))
                .until(ExpectedConditions.presenceOfElementLocated(By.cssSelector(selector)));
    }

    /**
     * Returns the middle one of all matching elements, to point at a part of the chart.
     */
    private WebElement findMiddleElement(WebDriver driver, String selector) {
        List<WebElement> elements = driver.findElements(By.cssSelector(selector));
        assertFalse(elements.isEmpty(), "Expected chart elements matching " + selector);
        return elements.get(elements.size() / 2);
    }

    /**
     * Finds the name of a day in the burndown chart and verifies that the viewer can see it.
     */
    private WebElement findLabel(WebDriver driver, String name) {
        WebElement label = driver.findElements(By.cssSelector("#chart .chart-label")).stream()
                .filter(element -> element.getText().startsWith(name))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("The burndown chart has no label " + name + ", only "
                        + driver.findElements(By.cssSelector("#chart .chart-label")).stream().map(element -> element.getAttribute("textContent")).toList()));
        assertTrue(isInsideViewport(driver, label), name + " should be visible while it is explained");
        return label;
    }

    /**
     * Returns points on the visible part of a line of the chart, from the left to the right, so that the mouse can follow it.
     */
    private List<Point> findLine(WebDriver driver, String selector) {
        return toPoints(((JavascriptExecutor) driver).executeScript("""
                const line = document.querySelector(arguments[0]);
                const view = document.querySelector('#chart .gantt-inspection-viewport').getBoundingClientRect();
                const matrix = line.getScreenCTM();
                const points = [];
                for (let i = 0; i <= 200; i++) {
                    const point = line.getPointAtLength(line.getTotalLength() * i / 200).matrixTransform(matrix);
                    if (point.x > view.left && point.x < view.right - 20)
                        points.push([Math.round(point.x), Math.round(point.y)]);
                }
                return points;""", selector), selector);
    }

    /**
     * Returns points just above the colors of all persons, one for each day until today.
     */
    private List<Point> findUpperEdge(WebDriver driver) {
        return toPoints(((JavascriptExecutor) driver).executeScript("""
                const days = {};
                for (const point of document.querySelectorAll('#chart circle.burndown-actual-point')) {
                    const box = point.getBoundingClientRect();
                    const y = box.top + box.height / 2 - 14;
                    if (!days[point.dataset.date] || y < days[point.dataset.date][1])
                        days[point.dataset.date] = [Math.round(box.left + box.width / 2), Math.round(y)];
                }
                return Object.keys(days).sort().map(day => days[day]).filter(point => point[0] > 0);"""), "upper edge");
    }

    @SuppressWarnings("unchecked")
    private static List<Point> toPoints(Object result, String name) {
        List<Point> points = ((List<List<Number>>) result).stream().map(point -> new Point(point.get(0).intValue(), point.get(1).intValue())).toList();
        assertTrue(points.size() > 10, name + " should be visible while it is explained, but only has " + points.size() + " points in the window");
        return points;
    }

    private int getReplayDay(WebDriver driver) {
        return Integer.parseInt(findChartElement(driver, "#chart [data-replay-slider]").getAttribute("aria-valuenow"));
    }

    private double getStoredScrollOffset(WebDriver driver) {
        Object value = ((JavascriptExecutor) driver).executeScript(
                "const state = JSON.parse(localStorage.getItem(arguments[0]) || 'null');"
                        + "return state ? state.scrollOffset : null;",
                CHART_VIEW_STATE_KEY);
        return value == null ? Double.NaN : Double.parseDouble(value.toString());
    }

    /**
     * Opens the details of a late task on the critical path and closes them again.
     */
    private void inspectTask(WebDriver driver, WebDriverWait wait, Narrator narrator) throws Exception {
        // The generator numbers the tasks of all sprints one after the other
        String key = (String) entityManager.createNativeQuery("""
                SELECT CONCAT(p.task_prefix, '-', t.task_number) FROM tasks t JOIN sprints s ON s.id = t.sprint_id
                JOIN features f ON f.id = s.feature_id JOIN versions v ON v.id = f.version_id JOIN products p ON p.id = v.product_id
                WHERE t.order_id = 36""").getSingleResult();
        logHeader("Inspecting task " + key);
        WebElement task = wait.until(webDriver -> webDriver
                .findElements(By.cssSelector(".gantt-task[aria-label^='" + key + " ']"))
                .stream()
                .findFirst()
                .orElse(null));
        String taskId = task.getAttribute("data-task-id");
        WebElement taskTarget = task.findElements(By.cssSelector(".task-body, text"))
                .stream()
                .filter(WebElement::isDisplayed)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Task " + key + " has no visible body or label to select"));
        narrator.narrateAsync(NORMAL,
                "Let's click on one of the tasks. The panel on the right shows its details, like the planned start and finish, the assignee, the progress, "
                        + "and the tasks it depends on.");
        seleniumHandler.moveMouseToElement(taskTarget);
        taskTarget.click();
        wait.until(webDriver -> webDriver.findElements(By.cssSelector("#chart .gantt-inspection-layout"))
                .stream()
                .anyMatch(layout -> taskId.equals(layout.getAttribute("data-selected-task-id"))));
        wait.until(webDriver -> webDriver.findElements(By.cssSelector(".gantt-task.is-selected"))
                .stream()
                .anyMatch(selected -> taskId.equals(selected.getAttribute("data-task-id"))));
        WebElement taskDetails = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("#chart .gantt-task-details")));
        String details = taskDetails.getText();
        assertTrue(details.contains(key), "The visible side-car should describe task " + key);
        assertTrue(details.contains("Assignee"), "The task details should show the assignee");
        assertTrue(details.matches("(?s).*Progress\\s+0%.*"), "The narration says that the task has not been started, but the details are: " + details);
        assertTrue(details.matches("(?s).*Critical\\s+Yes.*"), "The narration says that the task is critical, but the details are: " + details);
        awaitNarration(narrator);
        narrator.narrate(NORMAL,
                "This one should have been finished at the beginning of March, but it is still at zero percent. Look at the letters: I was sick during exactly these days. "
                        + "And the task is on the critical path. This is one of the reasons why we are behind.").pause();
        taskDetails.findElement(By.cssSelector("button[aria-label='Close task details']")).click();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.cssSelector("#chart .gantt-task-details")));
        // The chart gets its full width back
        seleniumHandler.wait(500);
    }

    private boolean isInsideViewport(WebDriver driver, WebElement element) {
        Rectangle viewport = driver.findElement(By.cssSelector("#chart .gantt-inspection-viewport")).getRect();
        Rectangle bounds   = element.getRect();
        int       centerX  = bounds.getX() + bounds.getWidth() / 2;
        int       centerY  = bounds.getY() + bounds.getHeight() / 2;
        return centerX >= viewport.getX() && centerX <= viewport.getX() + viewport.getWidth()
                && centerY >= viewport.getY() && centerY <= viewport.getY() + viewport.getHeight();
    }

    /**
     * Moves the mouse to a chart element. The humanized mouse does not move in headless mode, so a real hover is sent there.
     */
    private void moveMouseTo(WebDriver driver, WebElement element) {
        seleniumHandler.moveMouseToElement(element);
        if (HumanizedSeleniumHandler.isSeleniumHeadless()) {
            new Actions(driver).moveToElement(element).perform();
        }
    }

    private void scrollHorizontally(WebDriver driver, ScrollOrigin origin, int distance) {
        for (int i = 0; i < 6; i++) {
            new Actions(driver).scrollFromOrigin(origin, distance / 6, 0).perform();
            seleniumHandler.wait(100);
        }
        // The chart stores its position after a short delay
        seleniumHandler.wait(500);
    }

    /**
     * Points at the last day of the burndown, where the chart lists the remaining work of every person,
     * and verifies that only the narrator has work left.
     */
    private void showRemainingWorkOfToday(WebDriver driver, Narrator narrator) throws Exception {
        narrator.narrateAsync(NORMAL,
                "And there is more. Let's look at today, at the red line. Opal and Kristen have finished their work, they are both at zero. "
                        + "The only color left is mine. So all the work that remains is my own.");
        List<WebElement> points = driver.findElements(By.cssSelector("#chart circle.burndown-actual-point"));
        String today = points.stream()
                .map(point -> point.getAttribute("data-date"))
                .max(Comparator.naturalOrder())
                .orElseThrow(() -> new IllegalStateException("The burndown chart has no points."));
        WebElement narratorPoint = null;
        for (WebElement point : points) {
            if (!today.equals(point.getAttribute("data-date"))) {
                continue;
            }
            boolean hasWork = Double.parseDouble(point.getAttribute("data-author-seconds")) > 0;
            if (NARRATOR_NAME.equals(point.getAttribute("data-author"))) {
                assertTrue(hasWork, "The narration says that the narrator still has work to do");
                narratorPoint = point;
            } else {
                assertFalse(hasWork, "The narration says that " + point.getAttribute("data-author") + " has finished");
            }
        }
        assertNotNull(narratorPoint, "The burndown chart should show the remaining work of the narrator");
        moveMouseTo(driver, narratorPoint);
        new WebDriverWait(driver, Duration.ofSeconds(15)).until(webDriver ->
                webDriver.findElements(By.cssSelector("#chart .burndown-point-readout")).stream()
                        .anyMatch(readout -> readout.isDisplayed() && List.of(NARRATOR_NAME, "Kristen Hubbell", "Opal Hill").stream()
                                .allMatch(name -> readout.getText().contains(name))));
        awaitNarration(narrator);
        narrator.pause();
        narrator.narrate(NORMAL,
                "Why me? I was sick for many days during this sprint, and nobody took over my tasks. "
                        + "So we have two problems: estimates that were too optimistic, and my sick leave. We can see the sick leave in the Gantt chart.").pause();
    }

    private void showUserPointTooltips(WebDriver driver, Narrator narrator) throws Exception {
        WebDriverWait           wait      = new WebDriverWait(driver, Duration.ofSeconds(15));
        Map<String, WebElement> topPoints = new LinkedHashMap<>();

        // One question to the browser, because asking for each of the many points takes several seconds
        List<?> highest = (List<?>) ((JavascriptExecutor) driver).executeScript("""
                const top = {};
                for (const point of document.querySelectorAll('#chart circle.burndown-actual-point')) {
                    const author = point.dataset.author;
                    if (author && (!top[author] || point.getBoundingClientRect().top < top[author].getBoundingClientRect().top))
                        top[author] = point;
                }
                return Object.values(top);""");
        for (Object point : highest) {
            if (isInsideViewport(driver, (WebElement) point)) {
                topPoints.put(((WebElement) point).getAttribute("data-author"), (WebElement) point);
            }
        }

        if (topPoints.size() < 3) {
            throw new IllegalStateException("Expected at least three visible user burndown points, found " + topPoints.size());
        }

        int shown = 0;
        for (Map.Entry<String, WebElement> entry : topPoints.entrySet()) {
            if (shown == 3) {
                break;
            }
            String author = entry.getKey();
            narrator.narrateAsync(NORMAL, switch (shown) {
                case 0 -> "Move the mouse over a point to see the exact numbers: the date, the remaining work of the team, and the remaining work of one person. "
                        + (NARRATOR_NAME.equals(author) ? "This is me, " : "Here, this is ") + author + ".";
                case 1 -> "This is the remaining work of " + author + ".";
                default -> "And this is the remaining work of " + author + ".";
            });
            moveMouseTo(driver, entry.getValue());
            wait.until(webDriver -> webDriver.findElements(By.cssSelector("#chart .burndown-point-readout")).stream()
                    .anyMatch(readout -> readout.isDisplayed() && readout.getText().contains(author)));
            wait.until(webDriver -> webDriver.findElements(By.cssSelector("#chart circle.burndown-point-marker")).stream()
                    .anyMatch(marker -> marker.getAttribute("display") == null));
            awaitNarration(narrator);
            narrator.pause();
            shown++;
        }
    }

    private void waitForReplayDay(WebDriverWait wait, int day) {
        // The chart replaces the slider whenever it redraws, which can happen between finding it and reading its value.
        wait.ignoring(StaleElementReferenceException.class).until(webDriver -> getReplayDay(webDriver) == day);
    }

    private void waitForZoomIndicator(WebDriverWait wait, String percentage) {
        wait.until(webDriver -> webDriver.findElements(By.cssSelector("#chart .chart-zoom-indicator")).stream()
                .anyMatch(indicator -> indicator.getText().contains("Zoom: " + percentage)));
    }
}
