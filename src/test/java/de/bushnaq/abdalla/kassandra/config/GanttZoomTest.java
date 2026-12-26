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
 *   distributed under the License is distributed on an "AS IS" BASIS,
 *   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *   See the License for the specific language governing permissions and
 *   limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.config;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.rest.dto.gantt.GanttBurndownChartDto;
import de.bushnaq.abdalla.kassandra.rest.dto.gantt.GanttChartDto;
import de.bushnaq.abdalla.kassandra.rest.dto.gantt.RelationDto;
import de.bushnaq.abdalla.kassandra.rest.dto.gantt.TaskDto;
import de.bushnaq.abdalla.kassandra.service.GanttBurndownChartService;
import de.bushnaq.abdalla.kassandra.service.GanttChartService;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.FrontendCoverageCollector;
import de.bushnaq.abdalla.kassandra.util.AbstractTestUtil;
import io.github.bonigarcia.wdm.WebDriverManager;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.interactions.Actions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies server configuration and interactive Gantt zoom rendering.
 */
@Tag("UnitTest")
@ActiveProfiles("test")
@AutoConfigureMockMvc
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "kassandra.gantt.render-task-progress-bar-at-day-width=10.5",
        "kassandra.gantt.render-task-progress-text-at-day-width=11.5",
        "kassandra.gantt.render-task-key-at-day-width=22",
        "kassandra.gantt.render-task-non-working-days-at-day-width=12.5",
        "kassandra.gantt.render-task-border-at-day-width=13.5",
        "kassandra.gantt.render-milestone-start-date-at-day-width=14.5",
        "kassandra.gantt.render-milestone-start-time-at-day-width=15.5",
        "kassandra.gantt.render-milestone-border-at-day-width=16.5",
        "kassandra.gantt.render-dependencies-at-day-width=17.5",
        "kassandra.sprint-overview.render-sprint-end-date-at-day-width=9",
        "kassandra.sprint-overview.render-sprint-progress-at-day-width=10",
        "kassandra.sprint-overview.render-sprint-start-date-at-day-width=11",
        "kassandra.sprint-overview.render-sprint-status-at-day-width=12",
        "kassandra.calendar-axes.day-of-month-min-day-width=20.5",
        "kassandra.calendar-axes.day-of-week-min-day-width=16.5",
        "kassandra.calendar-axes.month-min-day-width=2.5",
        "kassandra.calendar-axes.week-min-day-width=3.5"
})
@WithMockUser(username = "admin-user", roles = "ADMIN")
public class GanttZoomTest extends AbstractTestUtil {
    @Autowired
    private GanttBurndownChartService burndownService;
    @Autowired
    private GanttChartService         ganttService;
    @Autowired
    private JsonMapper                jsonMapper;
    @Autowired
    private KassandraProperties       properties;

    /**
     * Checks binding, both server DTOs and the rendered chart at threshold boundaries.
     *
     * @throws Exception if chart generation or browser verification fails
     */
    @Test
    public void rendersConfiguredZoomDetails() throws Exception {
        verifyCharts("verifyGanttZoom");
    }

    /**
     * Checks task inspection, predecessor highlighting and real pointer gestures in both charts.
     *
     * @throws Exception if chart generation or browser verification fails
     */
    @Test
    public void inspectsTaskPredecessors() throws Exception {
        verifyCharts("verifyGanttInspection");
    }

    /**
     * Checks actual burn-down point inspection and real mouse movement.
     *
     * @throws Exception if chart generation or browser verification fails
     */
    @Test
    public void inspectsBurndownPoints() throws Exception {
        verifyCharts("verifyBurndownPoints");
    }

    private void verifyCharts(String browserVerification) throws Exception {
        KassandraProperties.Gantt zoom = properties.getGantt();
        assertEquals(10.5, zoom.getRenderTaskProgressBarAtDayWidth(), "task progress bar zoom threshold");
        assertEquals(11.5, zoom.getRenderTaskProgressTextAtDayWidth(), "task progress text zoom threshold");
        assertEquals(22, zoom.getRenderTaskKeyAtDayWidth(), "task key zoom threshold");
        assertEquals(12.5, zoom.getRenderTaskNonWorkingDaysAtDayWidth(), "task non-working days zoom threshold");
        assertEquals(13.5, zoom.getRenderTaskBorderAtDayWidth(), "task border zoom threshold");
        assertEquals(14.5, zoom.getRenderMilestoneStartDateAtDayWidth(), "milestone start date zoom threshold");
        assertEquals(15.5, zoom.getRenderMilestoneStartTimeAtDayWidth(), "milestone start time zoom threshold");
        assertEquals(16.5, zoom.getRenderMilestoneBorderAtDayWidth(), "milestone border zoom threshold");
        assertEquals(17.5, zoom.getRenderDependenciesAtDayWidth(), "dependency zoom threshold");
        KassandraProperties.SprintOverview sprintOverviewZoom = properties.getSprintOverview();
        assertEquals(9, sprintOverviewZoom.getRenderSprintEndDateAtDayWidth(), "sprint end date zoom threshold");
        assertEquals(10, sprintOverviewZoom.getRenderSprintProgressAtDayWidth(), "sprint progress zoom threshold");
        assertEquals(11, sprintOverviewZoom.getRenderSprintStartDateAtDayWidth(), "sprint start date zoom threshold");
        assertEquals(12, sprintOverviewZoom.getRenderSprintStatusAtDayWidth(), "sprint status zoom threshold");
        KassandraProperties.CalendarAxes calendarAxesZoom = properties.getCalendarAxes();
        assertEquals(20.5, calendarAxesZoom.getDayOfMonthMinDayWidth(), "day-of-month zoom threshold");
        assertEquals(16.5, calendarAxesZoom.getDayOfWeekMinDayWidth(), "day-of-week zoom threshold");
        assertEquals(2.5, calendarAxesZoom.getMonthMinDayWidth(), "month zoom threshold");
        assertEquals(3.5, calendarAxesZoom.getWeekMinDayWidth(), "week zoom threshold");

        LocalDateTime start  = LocalDateTime.parse("2025-06-01T08:00:00");
        LocalDateTime end    = LocalDateTime.parse("2025-06-15T16:30:00");
        LocalDateTime now    = LocalDateTime.parse("2025-06-06T08:00:00");
        Sprint        sprint = mock(Sprint.class);
        when(sprint.getName()).thenReturn("Zoom test");
        when(sprint.getStart()).thenReturn(start);
        when(sprint.getEnd()).thenReturn(end);
        when(sprint.getEarliestStartDate()).thenReturn(start);
        when(sprint.getLatestFinishDate()).thenReturn(end);
        when(sprint.getStatus()).thenReturn(Status.CREATED);

        GanttChartDto         gantt    = ganttService.build(sprint, now, false);
        GanttBurndownChartDto combined = burndownService.build(sprint, now, false);
        assertEquals(zoom, gantt.meta.ganttZoom, "standalone Gantt DTO zoom settings");
        assertEquals(zoom, combined.meta.ganttZoom, "combined chart DTO zoom settings");
        assertEquals(calendarAxesZoom, gantt.meta.calendarAxesZoom, "standalone Gantt calendar-axis zoom settings");
        assertEquals(calendarAxesZoom, combined.meta.calendarAxesZoom, "combined chart calendar-axis zoom settings");
        assertEquals(Color.blue.getRGB(), gantt.meta.theme.ganttTheme.progressColor,
                "standalone Gantt theme progress color");
        assertEquals(Color.blue.getRGB(), combined.meta.theme.ganttTheme.progressColor,
                "combined chart theme progress color");
        assertEquals(Color.blue.getRGB(), ganttService.build(sprint, now, true).meta.theme.ganttTheme.progressColor,
                "standalone Gantt theme progress color with default settings");
        assertEquals(Color.blue.getRGB(), burndownService.build(sprint, now, true).meta.theme.ganttTheme.progressColor,
                "combined chart theme progress color with default settings");

        TaskDto task = task("00000000-0000-0000-0000-000000000001", "Alpha",
                "2025-06-06T08:00:00", "2025-06-09T16:30:00", 0);
        task.progress         = 0.5;
        task.critical         = true; // only critical tasks have a border
        task.borderColor      = "#b03a09";
        task.progressColor    = "#99bbddff";
        task.key              = "K-1";
        task.assignedUserName = "Alice";
        TaskDto milestone = task("00000000-0000-0000-0000-000000000002", "Milestone",
                "2025-06-10T08:00:00", "2025-06-10T08:00:00", 1);
        milestone.milestone = true;
        milestone.predecessors.add(relation(task));
        TaskDto shortTask = task("00000000-0000-0000-0000-000000000003", "Short",
                "2025-06-10T08:00:00", "2025-06-10T14:00:00", 2);
        TaskDto story = task("00000000-0000-0000-0000-000000000004", "Story",
                "2025-06-10T08:00:00", "2025-06-11T16:30:00", 3);
        story.story = true;
        story.predecessors.add(relation(milestone));
        gantt.tasks.add(task);
        gantt.tasks.add(milestone);
        gantt.tasks.add(shortTask);
        gantt.tasks.add(story);
        combined.tasks.addAll(gantt.tasks);
        combined.meta.maxWorkedSeconds         = 27000;
        combined.meta.estimatedBestWorkSeconds = 27000;
        combined.ganttGuideWithBuffer          = null;
        combined.ganttGuideWithoutBuffer       = null;

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", GanttZoomTest::serveResource);
        server.start();
        try {
            WebDriverManager.chromedriver().setup();
            ChromeOptions options = new ChromeOptions();
            options.addArguments("--headless=new", "--disable-gpu", "--window-size=2500,1200");
            ChromeDriver driver = new ChromeDriver(options);
            try {
                driver.manage().timeouts().scriptTimeout(Duration.ofSeconds(120));
                driver.get("http://127.0.0.1:" + server.getAddress().getPort() + "/");
                Object result = driver.executeAsyncScript("""
                        const [gantt, combined, verification, done] = arguments;
                        import('/gantt-zoom-check.js')
                            .then(module => module[verification](JSON.parse(gantt), JSON.parse(combined)))
                            // The size observer draws a new chart once more, which replaces its elements.
                            .then(() => new Promise(resolve => setTimeout(resolve, 300)))
                            .then(() => done('ok'))
                            .catch(error => done(String(error.stack || error)));
                        """, jsonMapper.writeValueAsString(gantt), jsonMapper.writeValueAsString(combined), browserVerification);
                assertEquals("ok", result, "browser Gantt verification result: " + result);
                if ("verifyGanttInspection".equals(browserVerification))
                    verifyPointerInspection(driver, jsonMapper.writeValueAsString(gantt), jsonMapper.writeValueAsString(combined));
                if ("verifyBurndownPoints".equals(browserVerification)) {
                    WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(10));
                    WebElement point = driver.findElement(By.cssSelector(".burndown-actual-point[data-date='2025-06-01'][data-author='Alice']"));
                    new Actions(driver).moveToElement(point).perform();
                    wait.until(ignored -> driver.findElement(By.cssSelector(".burndown-point-readout")).isDisplayed());
                    assertEquals("2025-06-01", driver.findElement(By.cssSelector(".burndown-point-readout")).getAttribute("data-date"));
                    assertTrue(driver.findElement(By.cssSelector(".burndown-point-readout")).getText().contains("Alice: 6h 30m"));
                    WebElement upper = driver.findElement(By.cssSelector(".burndown-actual-point[data-date='2025-06-01'][data-author='Bob']"));
                    new Actions(driver).moveToElement(upper).perform();
                    String upperReadout = driver.findElement(By.cssSelector(".burndown-point-readout")).getText();
                    assertTrue(upperReadout.contains("Bob: 3h 15m"));
                    assertTrue(upperReadout.contains("Carol: 0m"));
                    new Actions(driver).moveByOffset(30, 30).perform();
                    wait.until(ignored -> !driver.findElement(By.cssSelector(".burndown-point-readout")).isDisplayed());
                    By taskProgress = By.cssSelector("[data-task-id='00000000-0000-0000-0000-000000000001'] .task-progress-bar");
                    assertEquals(1, driver.findElements(taskProgress).size(), "task has progress before slider drag");
                    WebElement slider = driver.findElement(By.cssSelector("[data-replay-slider]"));
                    int selectedDay = Integer.parseInt(slider.getAttribute("aria-valuenow"));
                    WebElement knob = slider.findElement(By.cssSelector("circle"));
                    new Actions(driver).clickAndHold(knob).moveByOffset(-80, 0).release().perform();
                    wait.until(ignored -> Integer.parseInt(driver.findElement(By.cssSelector("[data-replay-slider]"))
                            .getAttribute("aria-valuenow")) < selectedDay);
                    assertTrue(driver.findElements(taskProgress).isEmpty(), "slider drag updates task progress");
                    slider = driver.findElement(By.cssSelector("[data-replay-slider]"));
                    int currentDay = Integer.parseInt(slider.getAttribute("aria-valuenow"));
                    int dayWidth = (int) Math.round(Double.parseDouble(slider.getAttribute("data-day-width")));
                    new Actions(driver).clickAndHold(slider.findElement(By.cssSelector("circle")))
                            .moveByOffset(-(currentDay + 1) * dayWidth, 0).release().perform();
                    wait.until(ignored -> "-1".equals(driver.findElement(By.cssSelector("[data-replay-slider]"))
                            .getAttribute("aria-valuenow")));
                }
            } finally {
                try {
                    FrontendCoverageCollector.collect(driver, "http://127.0.0.1:" + server.getAddress().getPort());
                } finally {
                    driver.quit();
                }
            }
        } finally {
            server.stop(0);
        }
    }

    private static void verifyPointerInspection(ChromeDriver driver, String gantt, String combined) {
        String taskId      = "00000000-0000-0000-0000-000000000001";
        String milestoneId = "00000000-0000-0000-0000-000000000002";
        String storyId     = "00000000-0000-0000-0000-000000000004";
        for (String type : new String[]{"gantt", "combined"}) {
            // Production bundles each own their window-global detachable host API.
            driver.navigate().refresh();
            Object result = driver.executeAsyncScript("""
                    const [type, gantt, combined, done] = arguments;
                    import('/gantt-zoom-check.js')
                        .then(module => module.mountGanttPointerInspection(type, JSON.parse(gantt), JSON.parse(combined)))
                        .then(() => done('ok'))
                        .catch(error => done(String(error.stack || error)));
                    """, type, gantt, combined);
            assertEquals("ok", result, type + " pointer fixture");
            WebDriverWait wait      = new WebDriverWait(driver, Duration.ofSeconds(10));
            wait.ignoring(StaleElementReferenceException.class);
            By            selected  = By.cssSelector(".gantt-task.is-selected");
            By            body      = By.cssSelector("[data-task-id='" + taskId + "'] .task-body");
            By            milestone = By.cssSelector("[data-task-id='" + milestoneId + "'] .milestone-body");
            By            viewport  = By.cssSelector(".gantt-inspection-viewport");
            try {
                WebElement svg = driver.findElement(By.cssSelector("#chart svg"));
                new Actions(driver).moveToElement(driver.findElement(body)).perform();
                assertEquals("0.5", driver.findElement(By.cssSelector("[data-task-id='" + taskId + "'] .gantt-task-outline"))
                        .getCssValue("opacity"), type + " hover feedback");
                assertEquals(svg, driver.findElement(By.cssSelector("#chart svg")), type + " hover does not rebuild SVG");
                new Actions(driver).click().perform();
                wait.until(ignored -> driver.findElement(selected).getAttribute("data-task-id").equals(taskId));
                wait.until(ignored -> driver.findElement(By.cssSelector(".gantt-task-details")).isDisplayed());
                driver.executeScript("""
                        document.querySelector('.gantt-inspection-viewport').addEventListener('pointerdown',
                            event => event.currentTarget.dataset.testPointerId = String(event.pointerId));
                        """);
                int originalX = driver.findElement(milestone).getLocation().getX();
                new Actions(driver).moveToElement(driver.findElement(milestone)).clickAndHold()
                        .moveByOffset(-80, 0).pause(Duration.ofMillis(200)).perform();
                wait.until(ignored -> driver.findElement(milestone).getLocation().getX() < originalX);
                new Actions(driver).moveByOffset(80, 0).release().pause(Duration.ofMillis(200)).perform();
                assertEquals(taskId, driver.findElement(selected).getAttribute("data-task-id"),
                        type + " drag away and back does not select");

                new Actions(driver).moveToElement(driver.findElement(milestone)).clickAndHold().perform();
                driver.executeScript("""
                        const viewport = document.querySelector('.gantt-inspection-viewport');
                        viewport.dispatchEvent(new PointerEvent('pointercancel', {
                            pointerId: Number(viewport.dataset.testPointerId), bubbles: true
                        }));
                        """);
                new Actions(driver).release().perform();
                assertEquals(taskId, driver.findElement(selected).getAttribute("data-task-id"),
                        type + " cancelled pointer does not select");
                new Actions(driver).moveToElement(driver.findElement(milestone)).click().perform();
                wait.until(ignored -> driver.findElement(selected).getAttribute("data-task-id").equals(milestoneId));
                new Actions(driver).moveToElement(driver.findElement(By.cssSelector("[data-task-id='" + storyId + "'] text"))).click().perform();
                wait.until(ignored -> driver.findElement(selected).getAttribute("data-task-id").equals(storyId));
                assertEquals(1, driver.findElements(By.cssSelector(".task-dependency.is-emphasized")).size(),
                        type + " real label selection highlights direct relation");
                WebElement selectedSvg = driver.findElement(By.cssSelector("#chart svg"));
                driver.findElement(By.cssSelector(".gantt-task-details button")).click();
                wait.until(ExpectedConditions.stalenessOf(selectedSvg));
                wait.until(ignored -> driver.findElements(selected).isEmpty());
                wait.until(ignored -> {
                    new Actions(driver).moveToElement(driver.findElement(body)).click().perform();
                    return true;
                });
                wait.until(ignored -> driver.findElement(selected).getAttribute("data-task-id").equals(taskId));
                WebElement chartViewport = driver.findElement(viewport);
                new Actions(driver).moveToElement(chartViewport, chartViewport.getSize().getWidth() / 2 - 15, 0).click().perform();
                wait.until(ignored -> driver.findElements(selected).isEmpty());
            } finally {
                driver.executeScript("window.disposeKassandraChart('chart');");
            }
            assertEquals(0, driver.findElements(By.cssSelector(".gantt-inspection-layout")).size(),
                    type + " inspector disposed");
        }
    }

    /**
     * Rejects invalid thresholds before the application starts.
     */
    @Test
    public void rejectsInvalidThresholds() {
        KassandraProperties invalid = new KassandraProperties();
        invalid.getGantt().setRenderTaskProgressBarAtDayWidth(-1);
        assertThrows(IllegalArgumentException.class, invalid::init, "negative zoom threshold must be rejected");
        invalid.getGantt().setRenderTaskProgressBarAtDayWidth(Double.NaN);
        assertThrows(IllegalArgumentException.class, invalid::init, "NaN zoom threshold must be rejected");
        invalid.getGantt().setRenderTaskProgressBarAtDayWidth(Double.POSITIVE_INFINITY);
        assertThrows(IllegalArgumentException.class, invalid::init, "infinite zoom threshold must be rejected");
        invalid.getGantt().setRenderTaskProgressBarAtDayWidth(20);
        invalid.getSprintOverview().setRenderSprintProgressAtDayWidth(-1);
        assertThrows(IllegalArgumentException.class, invalid::init, "negative sprint overview threshold must be rejected");
        invalid.getSprintOverview().setRenderSprintProgressAtDayWidth(8);
        invalid.getCalendarAxes().setDayOfWeekMinDayWidth(Double.NaN);
        assertThrows(IllegalArgumentException.class, invalid::init, "NaN calendar-axis threshold must be rejected");
    }

    private static TaskDto task(String id, String name, String start, String finish, int row) {
        TaskDto task = new TaskDto();
        task.id        = UUID.fromString(id);
        task.name      = name;
        task.start     = LocalDateTime.parse(start);
        task.finish    = LocalDateTime.parse(finish);
        task.rowIndex  = row;
        task.fillColor = "#336699ff";
        return task;
    }

    private static RelationDto relation(TaskDto predecessor) {
        RelationDto relation = new RelationDto();
        relation.predecessorId = predecessor.id;
        relation.visible       = true;
        return relation;
    }

    private static void serveResource(HttpExchange exchange) throws IOException {
        try (exchange) {
            String path = exchange.getRequestURI().getPath();
            byte[] content;
            String contentType;
            if ("/".equals(path)) {
                content     = """
                        <!doctype html><html><body>
                        <div id="chart" style="width: 2400px; height: 900px"></div>
                        </body></html>
                        """.getBytes(StandardCharsets.UTF_8);
                contentType = "text/html; charset=utf-8";
            } else {
                String resource = "/gantt-zoom-check.js".equals(path) ? "gantt-zoom-check.js"
                        : path.startsWith("/js/generated/") && !path.contains("..") ? "META-INF/resources" + path : null;
                try (InputStream stream = resource == null ? null : GanttZoomTest.class.getClassLoader().getResourceAsStream(resource)) {
                    if (stream == null) {
                        exchange.sendResponseHeaders(404, -1);
                        return;
                    }
                    content = stream.readAllBytes();
                }
                contentType = "text/javascript; charset=utf-8";
            }
            exchange.getResponseHeaders().set("Content-Type", contentType);
            exchange.sendResponseHeaders(200, content.length);
            exchange.getResponseBody().write(content);
        }
    }
}
