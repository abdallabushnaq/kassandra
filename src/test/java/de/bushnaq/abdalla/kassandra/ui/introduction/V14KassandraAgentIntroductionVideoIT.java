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

package de.bushnaq.abdalla.kassandra.ui.introduction;

import de.bushnaq.abdalla.kassandra.ai.AiModelLifecycleService;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.ai.tts.narrator.Narrator;
import de.bushnaq.abdalla.kassandra.ai.tts.narrator.NarratorAttribute;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Version;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.introduction.util.InstructionVideo;
import de.bushnaq.abdalla.kassandra.ui.util.ChartIds;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import de.bushnaq.abdalla.kassandra.ui.view.Kassandra;
import de.bushnaq.abdalla.kassandra.ui.view.QualityBoard;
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
import org.openqa.selenium.support.ui.WebDriverWait;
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

import java.time.Duration;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


@Tag("IntroductionVideo")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {
                "server.port=${test.server.port:0}",
                "kassandra.ai.provider=claude-code",// keeps the graphics memory free for narration and images
                // Disable basic authentication for these tests
                "spring.security.basic.enabled=false"
        }
)
@AutoConfigureMockMvc
@AutoConfigureTestRestTemplate
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@Slf4j
public class V14KassandraAgentIntroductionVideoIT extends AbstractIntroductionVideo {
    public static final NarratorAttribute INTENSE = new NarratorAttribute().withExaggeration(.7f).withCfgWeight(.3f).withTemperature(1f)/*.withVoice("chatterbox")*/;
    public static final NarratorAttribute NORMAL  = new NarratorAttribute().withExaggeration(.5f).withCfgWeight(.5f).withTemperature(1f)/*.withVoice("chatterbox")*/;
    private static final String   DELAYED_SPRINT_NAME = "Rome";
    @Autowired
    AboutViewTester aboutViewTester;
    @Autowired
    private AiModelLifecycleService aiModelLifecycleService;
    //    @Autowired
//    private             AvailabilityListViewTester availabilityListViewTester;
    private Feature               feature;
    @Autowired
    private FeatureListViewTester featureListViewTester;
    private String                featureName;
    //    @Autowired
//    private             LocationListViewTester     locationListViewTester;
//    @Autowired
//    private             OffDayListViewTester       offDayListViewTester;
    private Product               product;
    @Autowired
    private ProductListViewTester productListViewTester;
    private String                productName;
    private Sprint                sprint;
    //    @Autowired
//    private             SprintListViewTester       sprintListViewTester;
    private String                sprintName;
    //    @Autowired
//    private             TaskListViewTester         taskListViewTester;
//    private             String                     taskName;
//    private final       OffDayType                 typeRecord1 = OffDayType.VACATION;
    @Autowired
    private UserListViewTester    userListViewTester;
    //    private             String                     userName;
    private Version               version;
    @Autowired
    private VersionListViewTester versionListViewTester;
    private String                versionName;

    @DynamicPropertySource
    static void configureLocalProperties(DynamicPropertyRegistry registry) {
        registerLocalProperties(registry);
    }

    @BeforeAll
    static void beforeAll() {
        StableDiffusionService.setEnabled(!HumanizedSeleniumHandler.isSeleniumHeadless());
        video.setVersion(3);
        video.setTitle("14 Kassandra Agent");
        video.setDescription("Today I will be demonstrating the AI capability of the latest alpha version of the Kassandra project server to you today.");
    }

    @ParameterizedTest
    @MethodSource("de.bushnaq.abdalla.kassandra.ui.RandomCases#listRandomCases")
    @WithMockUser(username = "admin-user", roles = "ADMIN")
    public void createASprint(RandomCase randomCase, TestInfo testInfo) throws Exception {
        seleniumHandler.setWindowSize(InstructionVideo.VIDEO_WIDTH, InstructionVideo.VIDEO_HEIGHT);

        TestInfoUtil.setTestMethod(testInfo, testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(this.getClass().getName(), testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        configureStableDiffusionForIntroduction();
        // The sprints compete for the same people, so that a delay can also be caused by another sprint
        randomCase = randomCase.withProbabilities(builder -> builder.resourceContention(true));
        generateProductsIfNeeded(testInfo, randomCase);
        boolean agentEnabled = isAgentEnabled();
        HumanizedSeleniumHandler.setHumanize(true);
        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.VIDEO_SUBTITLE);
        startRecording();
        if (!agentEnabled) {
            aiModelLifecycleService.unloadAllModels();
            log.info("AI agent interactions are disabled; continuing narration-only run.");
        }
        Narrator paul = createIntroductionNarrator("tts/" + testInfo.getTestClass().get().getSimpleName());
        product     = peg.productApi.getAll().stream()
                .filter(candidate -> !DefaultEntitiesInitializer.DEFAULT_NAME.equals(candidate.getName()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No visible product is available for the introduction video."));
        productName = product.getName();
        version     = peg.versionApi.getAll(product.getId()).getFirst();
        versionName = version.getName();
        feature     = peg.featureApi.getAll(version.getId()).getFirst();
        featureName = feature.getName();
        sprint      = peg.sprintApi.getAll(feature.getId()).getFirst();
        sprintName  = sprint.getName();
//        taskName    = nameGenerator.generateSprintName(0);


        paul.narrateAsync(NORMAL, "Good morning, my name is Christopher Paul. I am the product manager of Kassandra and I will be demonstrating the Kassandra Agent, the built in AI agent of the Kassandra project server, to you today.");
        aboutViewTester.login("christopher.paul@kassandra.org", "password", "../kassandra.wiki/screenshots/login-view.png", testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo));
        seleniumHandler.setEnabled(true);
        showDelayedSprint(paul);
//        if (false) {
//        }
        if (HumanizedSeleniumHandler.isSeleniumHeadless()) {
            log.info("Skipping AI interactions in headless mode because no AI service is expected.");
            return;
        }

        explainSprintDelay(paul, agentEnabled);

        //---------------------------------------------------------------------------------------
        logHeader("Product Agent");
        //---------------------------------------------------------------------------------------
        paul.narrateAsync(NORMAL, "That was a difficult question. Now lets go to the Products page and take a look what else the agent can do.");
        productListViewTester.switchToProductListView();
        if (agentEnabled) {
            processQueryAndWaitForAnswer("Hi, give me a brief idea what you can do.");
        }

        paul.narrate(NORMAL, "Everything we can do via the user interface, we can also do with the help of the agent.").pause();

        if (agentEnabled) {
            processQueryAndWaitForAnswer("Add following new products Andromeda, Maestro and Hannibal and give the Team group access to all of them.");
        }
        paul.narrate(NORMAL, "As you can see, the agent does not have only read access. It is acting on my behalf using my security context. It is allowed to do anything I am allowed to do.").pause();
        paul.narrate(NORMAL, "The user interface is updated automatically. It will always show what the agent changed.").pause();

        if (agentEnabled && seleniumHandler.isEnabled()) {
            assertTrue(peg.productApi.getByName("Andromeda").isPresent());//test
            assertTrue(peg.productApi.getByName("Maestro").isPresent());//test
            assertTrue(peg.productApi.getByName("Hannibal").isPresent());//test
        }

        paul.narrate(NORMAL, "Good, lets see if the agent can remember what it did. Lets delete the last 3 products.").pause();
        if (agentEnabled) {
            processQueryAndWaitForAnswer("Please delete the last 3 products you just created.");
        }
        if (agentEnabled && peg.productApi.getByName("Hannibal").isPresent()) {
            //nothing was done
            approveAiPlan();//assuming the ai has a question
        }
        if (agentEnabled && seleniumHandler.isEnabled()) {
            assertTrue(peg.productApi.getByName("Andromeda").isEmpty());//test
            assertTrue(peg.productApi.getByName("Maestro").isEmpty());//test
            assertTrue(peg.productApi.getByName("Hannibal").isEmpty());//test
        }

        paul.narrate(NORMAL, "Lets ask for something a little bit more complex involving reformatting.").pause();
        String        response    = agentEnabled
                ? processQueryAndWaitForAnswer("List all products with their versions and features in a table so that every row has only one feature.")
                : "";
        List<Product> allProducts = peg.productApi.getAll();
        log.info("Total products in system: {}", allProducts.size());
        List<Version> allVersions = peg.versionApi.getAll();
        log.info("Total versions in system: {}", allVersions.size());
        List<Feature> allFeatures = peg.featureApi.getAll();
        log.info("Total features in system: {}", allFeatures.size());

        // remove Andromeda and Maestro from allProducts, as they have no versions or features, so they would not be listed in the table
        allProducts = allProducts.stream()
                .filter(product -> !product.getName().equals("Andromeda") && !product.getName().equals("Maestro"))
                .toList();

        if (agentEnabled && seleniumHandler.isEnabled()) {
            allProducts.forEach(product -> assertTrue(response.toLowerCase(Locale.ROOT).contains(product.getName().toLowerCase()), "Product name missing: " + product.getName()));
            allVersions.forEach(version -> assertTrue(response.toLowerCase(Locale.ROOT).contains(version.getName().toLowerCase()), "Version name missing: " + version.getName()));
            allFeatures.forEach(feature -> assertTrue(response.toLowerCase(Locale.ROOT).contains(feature.getName().toLowerCase()), "Feature name missing: " + feature.getName()));
        }
        paul.narrate(NORMAL, "As you can see, the agent has access to all information within the server, not just what you see on this page.").pause();


        paul.narrate(NORMAL, "Lets look into the Version page...");
        productListViewTester.selectProduct(productName);
        //---------------------------------------------------------------------------------------
        logHeader("Version AI");
        //---------------------------------------------------------------------------------------

        paul.narrateAsync(NORMAL, "The agent knows the context of where you are and therefore knows that we are currently looking at the versions of Product " + productName + ". I do not need to add that information to my question.");
        if (agentEnabled) {
            processQueryAndWaitForAnswer("Add version 2.0.0.");
        }
        if (agentEnabled && seleniumHandler.isEnabled()) {
            assertTrue(peg.versionApi.getByName(product.getId(), "2.0.0").isPresent()); //test
        }
        paul.narrate(NORMAL, "Lets go to the Features page.");
        versionListViewTester.selectVersion(versionName);
        //---------------------------------------------------------------------------------------

        //---------------------------------------------------------------------------------------
        logHeader("Feature AI");
        //---------------------------------------------------------------------------------------

        if (agentEnabled) {
            processQueryAndWaitForAnswer("please rename '" + featureName + "' to 'Game Dashboard'.");
        }
        if (agentEnabled && seleniumHandler.isEnabled()) {
            assertTrue(peg.featureApi.getByName(version.getId(), "Game Dashboard").isPresent()); //test
        }
        paul.narrate(NORMAL, "Again, the agent knows where we are.");
        paul.narrate(NORMAL, "Lets visit the Sprints page...");
        featureListViewTester.selectFeature(agentEnabled ? "Game Dashboard" : featureName);
        //---------------------------------------------------------------------------------------

        //---------------------------------------------------------------------------------------
        logHeader("Sprint AI");
        //---------------------------------------------------------------------------------------

        if (agentEnabled) {
            processQueryAndWaitForAnswer("add sprint 'Muenchen'.");
        }
        if (agentEnabled && seleniumHandler.isEnabled()) {
            assertTrue(peg.sprintApi.getByName(feature.getId(), "Muenchen").isPresent()); //test
        }

        //---------------------------------------------------------------------------------------
        logHeader("User AI");
        //---------------------------------------------------------------------------------------
        paul.narrateAsync(NORMAL, "Lets open the user menu and switch to the Users page. This menu item is only visible to administrators.");
        if (agentEnabled && seleniumHandler.isEnabled()) {
            userListViewTester.switchToUserListView(testInfo.getTestClass().get().getSimpleName(), generateTestCaseName(testInfo), "christopher.paul@kassandra.org", "password");
            processQueryAndWaitForAnswer("please add the users Ahmet Mustafa, ahmet.mustafa@kassandra.org and Elke Mueller, elke.mueller@kassandra.org and add them to the Team group.");
            assertTrue(peg.userApi.getByEmail("ahmet.mustafa@kassandra.org").isPresent(), "User ahmet.mustafa@kassandra.org should exist");
            assertEquals("Ahmet Mustafa", peg.userApi.getByEmail("ahmet.mustafa@kassandra.org").get().getName(), "User ahmet.mustafa@kassandra.org should have name = Ahmet Mustafa");
            assertTrue(peg.userApi.getByEmail("elke.mueller@kassandra.org").isPresent(), "User elke.mueller@kassandra.org should exist");
            assertEquals("Elke Mueller", peg.userApi.getByEmail("elke.mueller@kassandra.org").get().getName(), "User elke.mueller@kassandra.org should have name =Elke Mueller");
        }

        paul.narrateAsync(NORMAL, "Next we ask the agent to update a user.");
        if (agentEnabled && seleniumHandler.isEnabled()) {
            processQueryAndWaitForAnswer("please rename Elke Mueller to Elke Mustafa, her email address has also changed to elke.mustafa@kassandra.org.");
            assertTrue(peg.userApi.getByEmail("elke.mustafa@kassandra.org").isPresent(), "User elke.mustafa@kassandra.org should exist");
            assertEquals("Elke Mustafa", peg.userApi.getByEmail("elke.mustafa@kassandra.org").get().getName(), "User elke.mueller@kassandra.org should have name =Elke Mustafa");

            processQueryAndWaitForAnswer("delete Elke Mustafa she is no longer working with us.");
            assertTrue(peg.userApi.getByEmail("elke.mustafa@kassandra.org").isEmpty(), "User elke.mustafa@kassandra.org should not exist");
        }
        //---------------------------------------------------------------------------------------

        paul.narrate(NORMAL, "That's all there is to using the Kassandra Agent. Thanks for watching!");

        paul.pauseIfDisabled(5000);
        seleniumHandler.showOverlay(video.getTitle(), InstructionVideo.COPYLEFT_SUBTITLE);
        seleniumHandler.waitUntilBrowserClosed(5000);

    }

    private boolean isAgentEnabled() {
        String configured = System.getenv("KASSANDRA_INTRODUCTION_VIDEO_AGENT_ENABLED");
        if (configured == null) {
            configured = System.getProperty("kassandra.introduction-video.agent.enabled");
        }
        return configured == null || Boolean.parseBoolean(configured);
    }

    /**
     * Opens the late sprint on the Quality Board, so that the viewer sees what the question is about.
     */
    private void showDelayedSprint(Narrator paul) throws Exception {
        logHeader("Delayed sprint");
        seleniumHandler.click(QualityBoard.MENU_ITEM_ID);
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_BURNDOWN_CHART);
        paul.narrateAsync(NORMAL, "Lets start on the Quality Board, with our sprint " + DELAYED_SPRINT_NAME + ".");
        seleniumHandler.setComboBoxValue(QualityBoard.SPRINT_SELECTOR_ID, DELAYED_SPRINT_NAME);
        assertEquals(DELAYED_SPRINT_NAME, seleniumHandler.getComboBoxValue(QualityBoard.SPRINT_SELECTOR_ID),
                "The quality board should display the late sprint");
        seleniumHandler.waitForChartRendered(ChartIds.GANTT_BURNDOWN_CHART);
        paul.narrate(NORMAL, "The red numbers tell us that this sprint is late. But they do not tell us why. "
                + "To find that out, I would have to go through every task, every sick day and every other sprint of the team. Lets ask the Kassandra Agent instead.").pause();
        seleniumHandler.click(MainLayout.ID_AI_PANEL_BUTTON);
    }

    /**
     * Asks the agent for the status of a late sprint. The agent has to simulate the sprint to explain the delay.
     */
    private void explainSprintDelay(Narrator paul, boolean agentEnabled) throws Exception {
        logHeader("Sprint delay");
        paul.narrate(NORMAL, "This is a really difficult question. I do not need to tell the agent which sprint I mean, because it knows what I am looking at.").pause();
        if (!agentEnabled) {
            return;
        }
        processQuery("This sprint is late. Give me the status of the sprint and explain the reasons for the delay. "
                + "Please also show me a bar chart of how much each reason contributes to the delay.");
        paul.narrateAsync(NORMAL, "To answer this, the agent does not guess. It simulates the sprint again: once without sick leave, "
                + "once with no task taking longer than our maximum estimate, and once without the influence of other sprints.");
        String response = waitForAiAndGetResponse();
        String lowerCaseResponse = response.toLowerCase(Locale.ROOT);
        assertTrue(response.contains(DELAYED_SPRINT_NAME), "The answer should be about the selected sprint: " + response);
        assertTrue(lowerCaseResponse.contains("sick"), "The answer should mention sick leave: " + response);
        assertTrue(lowerCaseResponse.contains("overrun"), "The answer should mention the overrun: " + response);

        showInLastAnswer("h1, h2, h3, p", "");
        paul.narrate(NORMAL, "First we get the status. The sprint should be almost finished, but only about half of the work is done.").pause();
        showInLastAnswer("h1, h2, h3, h4, p", "reason");
        paul.narrate(NORMAL, "Then we get the reasons. People were sick, tasks took longer than estimated, "
                + "and other sprints may have kept the same people busy. These reasons overlap, so we cannot simply add them up.").pause();
        showInLastAnswer(".chat-diagram svg", "");
        paul.narrate(NORMAL, "And here is the same as a chart. I would need a lot of time to find this out on my own.").pause();
    }

    /**
     * Scrolls a part of the last answer to the top of the chat and waits until it exists,
     * because charts are drawn after the answer is complete.
     *
     * @param cssSelector elements to search
     * @param text        lower case text that the element has to contain, or an empty string to accept any element
     */
    private void showInLastAnswer(String cssSelector, String text) {
        new WebDriverWait(seleniumHandler.getDriver(), Duration.ofSeconds(30)).until(driver -> Boolean.TRUE.equals(seleniumHandler.executeJavaScript(
                "var answers = document.querySelectorAll('#" + Kassandra.AI_LAST_RESPONSE + "');"
                        + "if (answers.length === 0) { return false; }"
                        + "var element = Array.from(answers[answers.length - 1].querySelectorAll('" + cssSelector + "'))"
                        + ".find(function(e) { return e.textContent.toLowerCase().includes('" + text + "'); });"
                        + "if (!element) { return false; }"
                        + "element.scrollIntoView({behavior: 'smooth', block: 'start'});"
                        + "return true;")));
        seleniumHandler.wait(1000);
    }
}
