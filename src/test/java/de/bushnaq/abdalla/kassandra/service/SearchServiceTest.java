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

package de.bushnaq.abdalla.kassandra.service;

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.ui.util.AbstractUiTestUtil;
import de.bushnaq.abdalla.kassandra.util.PersistingEntityGenerator;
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
import org.springframework.security.core.Authentication;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests that the search finds the right things, and only in products that the user may see.
 */
@Tag("UnitTest")
@ExtendWith(SpringExtension.class)
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
public class SearchServiceTest extends AbstractUiTestUtil {

    private User admin1;
    private User user1;
    private User user2;

    @Autowired
    private SearchService searchService;

    /**
     * Simple wrapper to add a task with just a sprint and name.
     * Uses default values for other parameters.
     *
     * @param sprint the sprint to add the task to
     * @param name   the name of the task
     * @return the created Task object
     */
    protected Task addTask(Sprint sprint, String name) {
        return peg.addTask(sprint, null, name, ParameterOptions.getLocalNow(), Duration.ofHours(1), Duration.ofHours(2), null, null, TaskMode.AUTO_SCHEDULED, false);
    }

    private void init(RandomCase randomCase, TestInfo testInfo) throws Exception {
        Authentication roleAdmin = PersistingEntityGenerator.setUser("admin-user", "ROLE_ADMIN");
        TestInfoUtil.setTestMethod(testInfo, testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        TestInfoUtil.setTestCaseIndex(testInfo, randomCase.getTestCaseIndex());
        setTestCaseName(this.getClass().getName(), testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex());
        generateProductsIfNeeded(testInfo, randomCase);
        admin1 = peg.userApi.getByEmail("christopher.paul@kassandra.org").get();
        user1  = peg.userApi.getByEmail("kristen.hubbell@kassandra.org").get();
        user2  = peg.userApi.getByEmail("claudine.fick@kassandra.org").get();

        PersistingEntityGenerator.setUser(roleAdmin);
    }

    private static List<RandomCase> listRandomCases() {
        RandomCase[] randomCases = new RandomCase[]{//
                RandomCase.builder()
                        .testCaseIndex(1)
                        .now(OffsetDateTime.parse("2025-08-11T08:00:00+01:00"))
                        .startDate(LocalDate.parse("2025-08-04"))
                        .numberOfProducts(0, 0)
                        .numberOfVersions(0, 0)
                        .numberOfFeatures(0, 0)
                        .numberOfSprints(0, 0)
                        .taskDurationPerDay(0, 0).numberOfStories(0, 0)
                        .numberOfUsers(1, 4).numberOfUsersPerSprint(1, 4)
                        .numberOfTasks(0, 0).seed(13)
                        .build()//
        };
        return Arrays.stream(randomCases).toList();
    }

    /**
     * Another user must not find anything of a product without access, neither by name nor by key.
     */
    @ParameterizedTest
    @MethodSource("listRandomCases")
    public void testOnlyFindsVisibleProducts(RandomCase randomCase, TestInfo testInfo) throws Exception {
        init(randomCase, testInfo);
        PersistingEntityGenerator.setUser(user1.getEmail(), "ROLE_USER");
        Product product = peg.addProduct("Zebra product");
        Version version = peg.addVersion(product, "Zebra version");
        Feature feature = peg.addFeature(version, "Zebra feature");
        Sprint  sprint  = peg.addSprint(feature, "Zebra sprint");
        Sprint  other   = peg.addSprint(feature, "Other sprint");
        Task    task    = addTask(sprint, "Paint the zebra 100%");
        Task    lion    = addTask(other, "Feed the lion");
        Product second  = peg.addProduct("Lion product");
        Sprint  lions   = peg.addSprint(peg.addFeature(peg.addVersion(second, "1"), "Savanna"), "Lion sprint");
        Task    hunt    = addTask(lions, "Hunt");

        assertEquals(List.of(SearchResult.Type.SPRINT, SearchResult.Type.FEATURE, SearchResult.Type.VERSION, SearchResult.Type.PRODUCT,
                SearchResult.Type.TASK), searchService.search("ZEBRA", null).stream().map(SearchResult::type).toList());
        assertEquals(List.of(task.getId()), searchService.search("zebra paint", null).stream().map(SearchResult::id).toList());
        assertEquals(List.of(task.getId()), searchService.search("100%", null).stream().map(SearchResult::id).toList());
        assertEquals(List.of(), searchService.search("%", null).stream().filter(result -> !result.id().equals(task.getId())).toList());
        assertEquals(List.of(), searchService.search(" ", null));

        // A key finds exactly one task, also after the task was moved to another sprint
        String key = task.getKey();
        assertEquals("ZP-1", key);
        assertEquals("ZP-2", lion.getKey());
        assertEquals("LP-1", hunt.getKey());
        assertEquals(List.of("Paint the zebra 100%"), names(searchService.search("zp-1", lions.getId())));
        assertEquals(List.of(key), searchService.search(key, null).stream().map(SearchResult::key).toList());
        lion.setSprintId(sprint.getId());
        peg.taskApi.update(lion);
        assertEquals(List.of("Feed the lion"), names(searchService.search("ZP-2", null)));
        assertEquals(List.of(), searchService.search("ZP-3", null));

        // The number alone finds a task in each product, the current product comes first
        assertEquals(List.of("Paint the zebra 100%", "Hunt"), names(searchService.search("1", other.getId())).subList(0, 2));
        assertEquals(List.of("Hunt", "Paint the zebra 100%"), names(searchService.search("1", lions.getId())).subList(0, 2));

        // After a new prefix, the old key still finds the task
        product.setTaskPrefix("zeb");
        peg.productApi.update(product);
        assertEquals("ZEB-1", peg.taskApi.getById(task.getId()).getKey());
        assertEquals(List.of("ZEB-1"), searchService.search(key, null).stream().map(SearchResult::key).toList());
        assertEquals(List.of("ZEB-1"), searchService.search("ZEB-1", null).stream().map(SearchResult::key).toList());

        PersistingEntityGenerator.setUser(user2.getEmail(), "ROLE_USER");
        assertEquals(List.of(), searchService.search("zebra", null));
        assertEquals(List.of(), searchService.search(key, sprint.getId()));

        PersistingEntityGenerator.setUser(admin1.getEmail(), "ROLE_ADMIN");
        assertEquals(5, searchService.search("zebra", null).size());
        peg.taskApi.deleteById(task.getId());
        assertEquals(4, searchService.search("zebra", null).size());
    }

    private static List<String> names(List<SearchResult> results) {
        return results.stream().map(SearchResult::name).toList();
    }
}
