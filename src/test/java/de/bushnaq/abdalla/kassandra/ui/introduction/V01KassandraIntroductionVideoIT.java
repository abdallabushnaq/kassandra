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
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.FilterBar;
import de.bushnaq.abdalla.kassandra.ui.component.SentencePanel;
import de.bushnaq.abdalla.kassandra.ui.component.SideMenu;
import de.bushnaq.abdalla.kassandra.ui.introduction.util.InstructionVideo;
import de.bushnaq.abdalla.kassandra.ui.util.ChartIds;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.*;
import de.bushnaq.abdalla.kassandra.ui.view.util.*;
import de.bushnaq.abdalla.kassandra.util.RandomCase;
import de.bushnaq.abdalla.kassandra.util.TestInfoUtil;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Point;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Overview introduction video for Kassandra.
 * <p>
 * Follows a normal working day for viewers who do not know Kassandra yet:
 * <ul>
 *   <li>My work: the next task and logging work</li>
 *   <li>All sprints: what needs attention</li>
 *   <li>One sprint: Overview, Board and Plan</li>
 *   <li>Absences and the personal page</li>
 *   <li>Products and people, for administrators</li>
 *   <li>The Kassandra agent and the dark colors</li>
 * </ul>
 */
@Tag("IntroductionVideo")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {
                "server.port=${test.server.port:0}",
                "kassandra.ai.provider=claude-code",// keeps the graphics memory free for narration and images
                "spring.security.basic.enabled=false"
        }
)
@AutoConfigureMockMvc
@AutoConfigureTestRestTemplate
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@Slf4j
public class V01KassandraIntroductionVideoIT extends AbstractIntroductionVideo {

    /**
     * Narrator attribute for emphatic, high-energy passages.
     */
    public static final NarratorAttribute INTENSE = new NarratorAttribute().withExaggeration(.7f).withCfgWeight(.3f).withTemperature(1f);
    /**
     * Narrator attribute for calm, conversational delivery.
     */
    public static final NarratorAttribute NORMAL  = new NarratorAttribute().withExaggeration(.5f).withCfgWeight(.5f).withTemperature(1f);
    @Autowired
    AboutViewTester aboutViewTester;
    @Autowired
    private ProductsTester   productsTester;
    @Autowired
    private PeopleUsersTester      peopleUsersTester;

    /**
     * Configures the shared {@link InstructionVideo} metadata for this video before any test runs.
     */
    @DynamicPropertySource
    static void configureLocalProperties(DynamicPropertyRegistry registry) {
        registerLocalProperties(registry);
    }

    @BeforeAll
    static void beforeAll() {
        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
        video.setVersion(4);
        video.setTitle("01 Welcome to Kassandra");
        video.setDescription(
                "A tour of Kassandra, the open-source project management server that runs on your own machine. "
                        + "See a normal working day: your next task, all sprints, the overview, board and plan of a sprint, absences, and the AI agent.");
    }

    /**
     * Produces the complete Kassandra overview introduction video.
     *
     * @param randomCase supplies the deterministic random seed and data-shape parameters used to generate test data
     * @param testInfo   JUnit test metadata used to name recordings and screenshots
     * @throws Exception if any Selenium interaction or REST API call fails
     */
    @ParameterizedTest
    @MethodSource("de.bushnaq.abdalla.kassandra.ui.RandomCases#listRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void createVideo(RandomCase randomCase, TestInfo testInfo) throws Exception {
        seleniumHandler.setWindowSize(InstructionVideo.VIDEO_WIDTH, InstructionVideo.VIDEO_EXTENDED_HEIGHT);
        TestInfoUtil.setTestMethod(testInfo, testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(this.getClass().getName(), testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());

        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
        generateProductsIfNeeded(testInfo, randomCase);

        Narrator paul = createIntroductionNarrator("cache/tts/" + testInfo.getTestClass().get().getSimpleName());
        HumanizedSeleniumHandler.setHumanize(true);

        //---------------------------------------------------------------------------------------
        logHeader("Opening + OIDC login");
        //---------------------------------------------------------------------------------------
        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.VIDEO_SUBTITLE);
        startRecording();
        seleniumHandler.wait(3000);

        paul.narrateAsync(NORMAL, "Hi everyone, Christopher Paul here from kassandra.org. Welcome to Kassandra — the open-source project management server. In the next few minutes, I will show you around.");
        seleniumHandler.hideOverlay();
        aboutViewTester.login(
                "christopher.paul@kassandra.org", "password",
                null,
                testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));
        seleniumHandler.setHighlightEnabled(true);
        //---------------------------------------------------------------------------------------
        logHeader("My work");
        //---------------------------------------------------------------------------------------
        paul.narrate(NORMAL, "I signed in with the account of my organization, so Kassandra needs no password of its own.").pause();
        paul.narrate(NORMAL, "Every project has the same questions. What needs to be done? Who does it? And will we be done in time? Let us see how Kassandra answers them during a normal working day.").pause();
        paul.narrate(NORMAL, "My day starts here, on My work. At the top is the task I should do next, and the reason why. Below it are my other tasks.").pause();
        paul.narrate(NORMAL, "This is also where I log my work: how many hours I worked, and how many are left. That is all Kassandra needs to follow the progress.").pause();
        //---------------------------------------------------------------------------------------
        logHeader("All sprints");
        //---------------------------------------------------------------------------------------
        paul.narrateAsync(NORMAL, "Now I want to know how all our projects are doing. For this, I open All sprints in the menu on the left.");
        seleniumHandler.click(SideMenu.ID_SECTION_PREFIX + "sprints");
        seleniumHandler.waitUntil(driver -> driver.getCurrentUrl().contains("/ui/" + AllSprintsTimeline.ROUTE));
        paul.narrate(NORMAL, "A sprint is a piece of work with a start and an end. The timeline shows all of them: closed, running and in planning.").pause();
        narrateAlong(paul, "Orange means that a sprint needs attention. The table below tells me why, for example because the sprint should have ended days ago.",
                "const cells = [...document.querySelectorAll('#" + AllSprintsTimeline.ATTENTION_TABLE + " vaadin-grid-cell-content')].filter(e => e.offsetHeight > 0).map(e => at(e, .3));"
                        + "const left = Math.min(...cells.map(cell => cell[0]));"
                        + "return cells.filter(cell => cell[0] === left).sort((a, b) => a[1] - b[1]);");
        paul.narrate(NORMAL, "The menu on the left shows the same sprints on every page, so the sprints that need attention are always one click away.").pause();
        //---------------------------------------------------------------------------------------
        logHeader("Sprint overview");
        //---------------------------------------------------------------------------------------
        paul.narrateAsync(NORMAL, "London is one of them. Let us open it.");
        seleniumHandler.click(SideMenu.ID_SPRINT_PREFIX + "London");
        seleniumHandler.waitForElementToBeClickable(SprintOverview.HELP_BUTTON_ID);
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_BURNDOWN_CHART);
        assertEquals("London", seleniumHandler.findElement(By.cssSelector(".smart-header-title")).getText(),
                "The overview should display the London sprint");
        narrateAlong(paul, "The Overview starts with the most important fact in one sentence. Below it are four numbers: how far we are behind the plan, how much work is left, how much is done, and when we planned to end.",
                "const text = document.getElementById('" + SentencePanel.ID_PANEL + "'), numbers = [...document.getElementById('" + SprintOverview.KEY_NUMBERS_ID + "').children];"
                        + "return [at(text, .05), at(text, .25), at(text, .4), ...numbers.flatMap(e => [at(e, .15), at(e, .2)])];");
        narrateAlong(paul, "The chart shows the plan and the progress together. The upper half is the burndown chart. The line shows how much work is left, and it should stay between the best case and the worst case.",
                """
                        const days = {};
                        for (const point of document.querySelectorAll('circle.burndown-actual-point')) {
                            const [x, y] = at(point, .5);
                            if (!days[x] || y - 14 < days[x][1]) days[x] = [x, y - 14];
                        }
                        return Object.values(days).sort((a, b) => a[0] - b[0]);""");
        narrateAlong(paul, "The lower half is the Gantt chart. It shows who works on which task, and when. There is a video about this chart, if you want to know more.",
                "return [...document.querySelectorAll('[data-task-id]')].map(e => at(e, .5)).sort((a, b) => a[1] - b[1]);");
        //---------------------------------------------------------------------------------------
        logHeader("Board");
        //---------------------------------------------------------------------------------------
        paul.narrateAsync(NORMAL, "Next to the Overview is the Board.");
        seleniumHandler.click(SprintBoard.MENU_ITEM_ID);
        seleniumHandler.waitForElementToBeClickable(SprintBoard.ID_GROUPING_MODE_SELECTOR);
        paul.narrate(NORMAL, "Here the team sees all tasks of the sprint as cards: to do, in progress and done. To move a task on, drag its card to the next column.").pause();
        //---------------------------------------------------------------------------------------
        logHeader("Plan");
        //---------------------------------------------------------------------------------------
        paul.narrateAsync(NORMAL, "The third tab is the Plan.");
        seleniumHandler.click(SprintPlan.MENU_ITEM_ID);
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_CHART);
        paul.narrate(NORMAL, "This is where a sprint begins. We write down the tasks, group them into stories, and choose who does them.").pause();
        paul.narrate(NORMAL, "Every task has two estimates: the best case and the worst case. Nobody knows exactly how long a task takes, and with two numbers we can be honest about it.").pause();
        paul.narrate(NORMAL, "Kassandra calculates the dates. It knows which task has to wait for another one, and it never plans two tasks for the same person at the same time.").pause();
        //---------------------------------------------------------------------------------------
        logHeader("Absences");
        //---------------------------------------------------------------------------------------
        paul.narrateAsync(NORMAL, "But people are not always there. So the plan also has to know about vacations and holidays.");
        seleniumHandler.click(SideMenu.ID_SECTION_PREFIX + "absences");
        seleniumHandler.waitForElementToBeClickable(Absences.PAGE_TITLE_ID);
        paul.narrate(NORMAL, "Absences shows who is away in the next weeks. The gray days are weekends and holidays, and they can be different for each person, because Kassandra knows where everybody works.").pause();
        paul.narrate(NORMAL, "When somebody is away without a plan, the team sees it here too. The reason stays private: only the person and administrators can see it.").pause();
        //---------------------------------------------------------------------------------------
        logHeader("Personal page");
        //---------------------------------------------------------------------------------------
        paul.narrateAsync(NORMAL, "Everybody enters these things on their own personal page.");
        seleniumHandler.click(MainLayout.ID_USER_MENU);
        seleniumHandler.click(MainLayout.ID_USER_MENU_VIEW_PROFILE);
        seleniumHandler.waitForElementToBeClickable(PersonalPage.PAGE_TITLE_ID);
        paul.narrate(NORMAL, "Here are my absences, my work week, my location, and my availability. I only have half of my time for sprints, and Kassandra plans my tasks with that.").pause();
        //---------------------------------------------------------------------------------------
        logHeader("Products");
        //---------------------------------------------------------------------------------------
        paul.narrateAsync(NORMAL, "Where do sprints come from? They belong to a product.");
        productsTester.switchToProducts();
        paul.narrate(NORMAL, "A product is what we build, for example an app or an online service. It has versions, a version has features, and we build a feature in one or more sprints.").pause();
        paul.narrate(NORMAL, "A product also decides who has access. If a person may not see a product, they do not see its sprints either.").pause();
        //---------------------------------------------------------------------------------------
        logHeader("People");
        //---------------------------------------------------------------------------------------
        paul.narrateAsync(NORMAL, "As an administrator, I add people and groups under People in the menu on the left.");
        seleniumHandler.click(SideMenu.ID_SECTION_PREFIX + "people");
        seleniumHandler.waitForElementToBeClickable(PeopleUsers.USER_LIST_PAGE_TITLE);
        long userCount = userRepository.count();
        assertEquals(userCount + " people",
                seleniumHandler.findElement(By.id(FilterBar.ID_COUNT)).getText(),
                "The user row counter should match the number of users");
        paul.narrate(NORMAL, "When a new colleague joins, I add them to a group, and they can open all products of that group.").pause();
        //---------------------------------------------------------------------------------------
        logHeader("Kassandra Agent");
        //---------------------------------------------------------------------------------------
        paul.narrateAsync(NORMAL, "And if you do not want to click at all, you can ask.");
        seleniumHandler.click(Products.MENU_ITEM_ID);
        seleniumHandler.waitForElementToBeClickable(Products.PRODUCT_LIST_PAGE_TITLE);
        seleniumHandler.click(Products.PRODUCT_AI_PANEL_BUTTON);
        paul.narrateAsync(NORMAL, "The Kassandra agent answers questions and also does work for you, for example creating a product or a sprint. It can only see and change what you can see and change.");
        if (HumanizedSeleniumHandler.isSeleniumHeadless()) {
            log.info("Skipping the AI question in headless mode because no AI service is expected.");
        } else {
            String agentResponse = processQueryAndWaitForAnswer("Briefly summarise what you can do for me in two sentences.");
            assertTrue(agentResponse != null && !agentResponse.isBlank(), "The Kassandra Agent should return a response");
        }
        //---------------------------------------------------------------------------------------
        logHeader("Dark mode");
        //---------------------------------------------------------------------------------------
        paul.narrateAsync(NORMAL, "One last thing: if you prefer dark colors, one click is enough.");
        seleniumHandler.click(MainLayout.ID_THEME_TOGGLE);
        seleniumHandler.wait(2000);
        seleniumHandler.click(MainLayout.ID_THEME_TOGGLE);
        seleniumHandler.wait(1000);
        //---------------------------------------------------------------------------------------
        logHeader("Closing");
        //---------------------------------------------------------------------------------------
        paul.narrate(NORMAL, "That was Kassandra: you plan with honest estimates, and you see early when something goes wrong. It is open source, and it runs on your own server.").pause();
        paul.narrate(NORMAL, "The other videos of this series show each part in detail. Thanks for watching!");
        paul.pauseIfDisabled(3000);
        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.COPYLEFT_SUBTITLE);
        seleniumHandler.waitUntilBrowserClosed(5000);
    }

    /**
     * Moves the mouse along the things that are explained, for as long as the sentence takes.
     *
     * @param script returns the points in the window; at(element, x) is the point at the part x of its width
     */
    @SuppressWarnings("unchecked")
    private void narrateAlong(Narrator narrator, String text, String script) throws Exception {
        List<Point> path = ((List<List<Number>>) ((JavascriptExecutor) seleniumHandler.getDriver()).executeScript("""
                const at = (element, x) => {
                    const box = element.getBoundingClientRect();
                    return [Math.round(box.left + box.width * x), Math.round(box.top + box.height / 2)];
                };
                """ + script)).stream().map(point -> new Point(point.get(0).intValue(), point.get(1).intValue())).toList();
        assertTrue(path.size() > 3, "The page should show what is explained: " + text);
        log.info("Mouse path: {}", path);
        narrator.narrateAsync(NORMAL, text);
        seleniumHandler.moveMouseAlong(path, narrator.getLength());
        if (narrator.getPlayback() != null) {
            narrator.getPlayback().await();
        }
        narrator.pause();
    }
}
