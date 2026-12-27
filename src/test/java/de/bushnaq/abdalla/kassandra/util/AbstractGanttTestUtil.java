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

package de.bushnaq.abdalla.kassandra.util;

import de.bushnaq.abdalla.kassandra.Context;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.report.gantt.GanttContext;
import de.bushnaq.abdalla.kassandra.report.gantt.GanttUtil;
import de.bushnaq.abdalla.kassandra.security.SecurityConfig;
import de.bushnaq.abdalla.kassandra.service.GanttBurndownChartService;
import de.bushnaq.abdalla.profiler.Profiler;
import de.bushnaq.abdalla.profiler.SampleType;
import de.bushnaq.abdalla.util.GanttErrorHandler;
import de.bushnaq.abdalla.util.date.DateUtil;
import lombok.extern.slf4j.Slf4j;
import net.sf.mpxj.ProjectCalendar;
import net.sf.mpxj.ProjectFile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.TestMethodOrder;
import org.openqa.selenium.json.JsonException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.UserDetailsManager;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static de.bushnaq.abdalla.util.AnsiColorConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.MethodName.class)
@Slf4j
public class AbstractGanttTestUtil extends AbstractTestUtil {
    /** Country and state of people who move. They have other holidays than Germany. */
    private static final String[][] NEW_PLACES = {{"gb", "eng"}, {"us", "ca"}, {"es", "ct"}};
    private static final double                    CHART_VISUAL_SCALE        = 2.0;
    private static final float                     MAX_DELAY_FACTOR          = 0.3f;
    @Autowired
    protected            Context                   context;
    @Autowired
    private              H2DatabaseStateManager    databaseStateManager;
    @Autowired
    private              PasswordEncoder           passwordEncoder;
    @Autowired
    private              UserDetailsManager        testUserDetailsManager;
    public final         DateTimeFormatter         dtfymdhmss                = DateTimeFormatter.ofPattern("yyyy.MMM.dd HH:mm:ss.SSS");
    protected final      List<Throwable>           exceptions                = new ArrayList<>();
    @Autowired
    protected            PersistingEntityGenerator peg;
    @Autowired
    private              GanttBurndownChartService service;
    protected            String                    testReferenceResultFolder = "test-reference-results";
    protected            String                    testResultFolder          = "test-results";

    protected void addOneProduct(String sprintName) {
        int       count         = 1;
        String    testUserEmail = "christopher.paul@kassandra.org";
        LocalDate firstDate     = ParameterOptions.getNow().toLocalDate().minusYears(2);
        peg.addUser("Christopher Paul", testUserEmail, "ADMIN,USER", "de", "nw", firstDate, peg.eg.generateUserColor(peg.getUserIndex()), 0.5f, null);

        for (int i = 0; i < count; i++) {
            Product product = peg.addProduct(peg.nameGenerator.generateProductName(i));
            Version version = peg.addVersion(product, peg.nameGenerator.generateVersionName(i));
            Feature feature = peg.addFeature(version, peg.nameGenerator.generateFeatureName(i));
            peg.addSprint(feature, sprintName);
        }
        peg.testProducts();
    }


    @BeforeEach
    protected void beforeEach(TestInfo testInfo) {
        super.beforeEach(testInfo);
        peg.init();
    }


    private void compareResults(TestInfo testInfo) throws IOException {
        String expectedJson = Files.readString(Paths.get(testReferenceResultFolder, TestInfoUtil.getTestMethodName(testInfo) + ".json"));
        String actualJson   = Files.readString(Paths.get(testResultFolder, TestInfoUtil.getTestMethodName(testInfo) + ".json"));

        try {
            TypeReference<Map<String, Object>> typeRef = new TypeReference<>() {
            };
            Map<String, Object> referenceMap = peg.jsonMapper.readValue(expectedJson, typeRef);
            Map<String, Object> map          = peg.jsonMapper.readValue(actualJson, typeRef);

            // Compare users
            List<User> referenceUsers = peg.jsonMapper.convertValue(referenceMap.get("users"), new TypeReference<Collection<User>>() {
            }).stream().sorted(Comparator.comparing(User::getName)).toList();
            List<User> users = peg.jsonMapper.convertValue(map.get("users"), new TypeReference<Collection<User>>() {
            }).stream().sorted(Comparator.comparing(User::getName)).toList();
            assertEquals(referenceUsers.size(), users.size(), "Number of users differs");

            for (int i = 0; i < referenceUsers.size(); i++) {
//                assertTrue(users.containsKey(key), "Missing user: " + referenceUsers.get(key).getName());
                assertUserEquals(referenceUsers.get(i), users.get(i));
            }

            // Compare sprints
            Sprint referenceSprint = peg.jsonMapper.convertValue(referenceMap.get("sprint"), Sprint.class);
            Sprint sprint          = peg.jsonMapper.convertValue(map.get("sprint"), Sprint.class);
            assertSprintEquals(referenceSprint, sprint);

            // Compare tasks
            List<Task> referenceTasks = peg.jsonMapper.convertValue(referenceMap.get("tasks"), new TypeReference<List<Task>>() {
            });
            List<Task> tasks = peg.jsonMapper.convertValue(map.get("tasks"), new TypeReference<List<Task>>() {
            });
            for (Task task : tasks)
                sprint.addTask(task);
            for (Task task : referenceTasks)
                referenceSprint.addTask(task);
            {
                GanttContext gc = new GanttContext();
                gc.allUsers   = referenceUsers;
                gc.allSprints = List.of(referenceSprint);
                gc.allTasks   = referenceTasks;
                gc.initialize();
            }
            {
                GanttContext gc = new GanttContext();
                gc.allUsers   = users;
                gc.allSprints = List.of(sprint);
                gc.allTasks   = tasks;
                gc.initialize();
            }

            logProjectTasks(testResultFolder + "/" + TestInfoUtil.getTestMethodName(testInfo) + ".json", sprint, testReferenceResultFolder + "/" + TestInfoUtil.getTestMethodName(testInfo) + ".json", referenceSprint);
            compareTasks(tasks, referenceTasks);
        } catch (JsonException e) {
            fail("Failed to parse JSON: " + e.getMessage());
        }

    }

    protected void compareResults(ProjectFile projectFile, TestInfo testInfo) throws IOException {
        compareResults(testInfo);
    }

    private static void compareTasks(List<Task> tasks, List<Task> referenceTasks) {
        assertEquals(referenceTasks.size(), tasks.size(), "Number of tasks differs");
        for (int i = 0; i < referenceTasks.size(); i++) {
            assertTaskEquals(referenceTasks.get(i), tasks.get(i));
        }
    }

    /**
     * Returns the maximum calendar-day overlap among all pairs of same-resource tasks across the two
     * sprints, or {@code 0} if no overlap exists.
     *
     * @param earlier the sprint that starts earlier
     * @param later   the sprint that starts later
     * @return the maximum overlap expressed as whole calendar days (always &ge; 1 when overlap exists)
     */
    private long computeResourceOverlapDays(Sprint earlier, Sprint later) {
        long maxDays = 0;
        for (Task taskA : earlier.getTasks()) {
            if (!taskA.isTask() || taskA.getResourceId() == null
                    || taskA.getStart() == null || taskA.getFinish() == null) {
                continue;
            }
            for (Task taskB : later.getTasks()) {
                if (!taskB.isTask() || taskB.getResourceId() == null
                        || taskB.getStart() == null || taskB.getFinish() == null) {
                    continue;
                }
                if (!Objects.equals(taskA.getResourceId(), taskB.getResourceId())) {
                    continue;
                }
                LocalDateTime overlapStart = taskA.getStart().isAfter(taskB.getStart()) ? taskA.getStart() : taskB.getStart();
                LocalDateTime overlapEnd   = taskA.getFinish().isBefore(taskB.getFinish()) ? taskA.getFinish() : taskB.getFinish();
                if (overlapEnd.isAfter(overlapStart)) {
                    // +1 so that even a partial-day overlap produces a shift of at least 1 day
                    long days = Duration.between(
                            overlapStart.toLocalDate().atStartOfDay(),
                            overlapEnd.toLocalDate().atStartOfDay()
                    ).toDays() + 1;
                    maxDays = Math.max(maxDays, days);
                }
            }
        }
        return maxDays;
    }

    protected void generateBurndownChart(TestInfo testInfo, UUID sprintId) throws Exception {
        Sprint sprint = peg.sprintApi.getById(sprintId);
        sprint.initialize();
        sprint.initUserMap(peg.userApi.getAll(sprintId));
        sprint.initTaskMap(peg.taskApi.getAll(sprintId), peg.worklogApi.getAll(sprintId));
        sprint.recalculate(ParameterOptions.getLocalNow());
        GanttGenerator generator = new GanttGenerator(service);
        generator.testTheme = context.parameters.getActiveGraphicsTheme().themeVariance;
        generator.generateGanttBurndownChart(sprint, testResultFolder, TestInfoUtil.getTestMethodName(testInfo) + "-burndown", CHART_VISUAL_SCALE);
    }

    protected void generateGanttChart(TestInfo testInfo, UUID sprintId, ProjectFile projectFile) throws Exception {
        Sprint sprint = peg.sprintApi.getById(sprintId);
        sprint.initialize();
        sprint.initUserMap(peg.userApi.getAll(sprintId));
        sprint.initTaskMap(peg.taskApi.getAll(sprintId), peg.worklogApi.getAll(sprintId));
        sprint.recalculate(ParameterOptions.getLocalNow());
        GanttGenerator generator = new GanttGenerator(service);
        generator.testTheme = context.parameters.getActiveGraphicsTheme().themeVariance;
        generator.generateGanttChart(sprint, testResultFolder, TestInfoUtil.getTestMethodName(testInfo) + "-gantt", CHART_VISUAL_SCALE);
        // Fixture generation also levels sprints, so capture the reference only at comparison time.
        if (projectFile == null) {
            storeResult(testInfo);
        }
        compareResults(projectFile, testInfo);
    }

    protected void generateOneProduct(TestInfo testInfo) throws Exception {
        ParameterOptions.setNow(OffsetDateTime.parse("2025-01-01T08:00:00+01:00"));
        addOneProduct(generateTestCaseName(testInfo));
    }

    protected void generateProductsIfNeeded(TestInfo testInfo, RandomCase randomCase) throws Exception {
        generateProductsIfNeeded(testInfo, randomCase, false);
    }

    protected void generateProductsIfNeeded(TestInfo testInfo, RandomCase randomCase, boolean forceGeneration) throws Exception {
        ParameterOptions.setNow(randomCase.getNow());
        String testCaseName = this.getClass().getName() + "-" + testInfo.getTestMethod().get().getName() + "-" + randomCase.getTestCaseIndex();
        String snapshotName = randomCase.generateName();
        // Try to find and load an existing database snapshot
        if (forceGeneration) {
            logger.info("Forcing fresh test data generation and skipping existing snapshots.");
        }
        String  latestSnapshot = forceGeneration ? null : databaseStateManager.findLatestSnapshot(snapshotName);
        boolean dataLoaded     = false;
        if (latestSnapshot != null) {
            logger.info("Found existing database snapshot: {}. Attempting to load...", latestSnapshot);
            dataLoaded = databaseStateManager.importDatabaseSnapshot(latestSnapshot);
        }
        // If no snapshot was found or loading failed, generate data the regular way
        if (!dataLoaded) {
            logger.info("Generating fresh test data (this might take a few minutes)...");
            generateProductsInternal(testInfo, randomCase, snapshotName);
            // After successful data generation, export a snapshot for future test runs
            databaseStateManager.exportDatabaseSnapshot(snapshotName);
        } else {
            logger.info("Successfully loaded test data from snapshot. Skipping data generation.");
        }
        ParameterOptions.setNow(randomCase.getNow());
        Number latestRevisionTime = (Number) entityManager.createNativeQuery("SELECT MAX(timestamp) FROM audit_revisions").getSingleResult();
        if (latestRevisionTime != null) {
            ParameterOptions.getPersistenceNow(Instant.ofEpochMilli(latestRevisionTime.longValue())
                    .atOffset(randomCase.getNow().getOffset()));
        }
    }

    private void registerGeneratedUsersForBasicAuth() {
        for (User user : peg.getUsers()) {
            if (!testUserDetailsManager.userExists(user.getEmail())) {
                UserDetails userDetails = org.springframework.security.core.userdetails.User.withUsername(user.getEmail())
                        .password(passwordEncoder.encode(SecurityConfig.TEST_PASSWORD))
                        .roles("USER")
                        .build();
                testUserDetailsManager.createUser(userDetails);
            }
        }
    }

    private void generateProductsInternal(TestInfo testInfo, RandomCase randomCase, String snapshotName) throws Exception {
        log.trace("----------------------------------------------------------------------------------------------------");
        long startTime = System.currentTimeMillis();
        peg.random.setSeed(randomCase.getSeed());
        PersistingEntityGenerator.setUser(PersistingEntityGenerator.INITIAL_ADMIN, "ROLE_ADMIN");//Christopher creates the persistent work week
        WorkWeek ww = peg.persistWorkWeek("western 5x7.5", "Monday-Friday 8:00 - 12:00, 13:00 - 16:30", LocalTime.of(8, 0), LocalTime.of(12, 0), LocalTime.of(13, 0), LocalTime.of(16, 30), false, false, true, true, true, true, true);
        peg.getUsers().clear();
        try (Profiler pc = new Profiler(SampleType.JPA)) {
            peg.addRandomUsers(randomCase.users().max(), ww);
        }
        registerGeneratedUsersForBasicAuth();
        // Some people move after the start of the sprints, so that they have the holidays of two countries
        // The order of the users depends on their random IDs, but the data must be the same each time
        List<User> people = peg.getUsers().stream().sorted(Comparator.comparing(User::getName).thenComparing(User::getEmail)).toList();
        for (int i = 2; i < people.size(); i += 4) {
            String[] place = NEW_PLACES[i / 4 % NEW_PLACES.length];
            peg.moveUser(people.get(i), place[0], place[1], randomCase.getStartDate().plusMonths(1));
        }
        // Vacations are known before the sprints are planned
        people.forEach(peg::generateRandomOffDays);

        PersistingEntityGenerator.setUser(PersistingEntityGenerator.INITIAL_ADMIN, "ROLE_ADMIN");//Christopher creates all the user groups as admin
        UserGroup group = peg.userGroupApi.create("Team", "Dev team", new HashSet<>(peg.getUsers().stream().map(User::getId).toList()));
        Profiler.log("generating users for test case " + randomCase.getTestCaseIndex());
        {
            int numberOfProducts = generateRandomValue(randomCase.products().min(), randomCase.products().max());
            try (Profiler pc = new Profiler(SampleType.JPA)) {
                for (int p = 0; p < numberOfProducts; p++) {
                    PersistingEntityGenerator.setUser(PersistingEntityGenerator.INITIAL_ADMIN, "ROLE_USER");//Christopher creates the products
                    Product product = peg.addProduct(peg.nameGenerator.generateProductName(peg.getProductIndex()));
                    peg.productAclApi.grantGroupAccess(product.getId(), group.getId());
                    int numberOfVersions = generateRandomValue(randomCase.versions().min(), randomCase.versions().max());
                    for (int v = 0; v < numberOfVersions; v++) {
                        PersistingEntityGenerator.setUser(PersistingEntityGenerator.INITIAL_ADMIN, "ROLE_USER");//Christopher creates the versions
                        Version version          = peg.addVersion(product, peg.nameGenerator.generateVersionName(v));
                        int     numberOfFeatures = generateRandomValue(randomCase.features().min(), randomCase.features().max());
                        for (int f = 0; f < numberOfFeatures; f++) {
                            PersistingEntityGenerator.setUser(PersistingEntityGenerator.INITIAL_ADMIN, "ROLE_USER");//Christopher creates the features
                            Feature feature         = peg.addFeature(version, peg.nameGenerator.generateFeatureName(peg.getFeatureIndex()));
                            int     numberOfSprints = generateRandomValue(randomCase.sprints().min(), randomCase.sprints().max());
                            for (int s = 0; s < numberOfSprints; s++) {
                                generateSprint(testInfo, randomCase, feature);
                            }
                        }
                    }
                }
                levelSprints();
//                generateDebugGanttCharts(testInfo, "references/demo");
            }
            Profiler.log("generate Products for test case -" + randomCase.getTestCaseIndex());
        }
        try (Profiler pc = new Profiler(SampleType.JPA)) {
            for (Sprint sprint : peg.getSprints()) {
                peg.taskApi.updateBatch(sprint.getTasks(), sprint.getId());
                peg.sprintApi.update(sprint);
            }
        }
        ParameterOptions.setNow(randomCase.getNow());
        // Plans have already been leveled and saved: sickness is an unplanned event and must
        // not move the original task dates. Use a separate seeded stream so these decisions
        // are reproducible without changing the random values used to generate worklogs.
        Path sickDayLog = Path.of("test-database-snapshots", snapshotName + ".log");
        SnapshotLogGenerator snapshotLogGenerator = new SnapshotLogGenerator(sickDayLog);
        snapshotLogGenerator.create();
        Random sicknessRandom = new Random(randomCase.getSeed());
        for (Sprint sprint : peg.getSprints()) {
            if (sicknessRandom.nextFloat() < randomCase.getSickSprintProbability()) {
                peg.injectSickDays(sprint, snapshotLogGenerator);
            } else {
                snapshotLogGenerator.appendEmptySickDayList(sprint.getName());
            }
        }
        // injectSickDays updates all in-memory copies of an affected user's calendar before
        // worklog generation, which skips sick days and may therefore finish after the plan.
        //TODO sprint user calendars are not initialized with user off days.
        BurnDownUtil.generateWorkLogs(peg, randomCase);
        log.trace("Generated synthetic data in " + DateUtil.createDurationString(Duration.ofMillis(System.currentTimeMillis() - startTime), true, true, false));
        log.trace("----------------------------------------------------------------------------------------------------");
    }

    private int generateRandomValue(int minNumber, int maxNumber) {
        if (minNumber == maxNumber) {
            return minNumber;
        }
        int valueCount = maxNumber - minNumber + 1;
        if (valueCount > 0) {
            return peg.random.nextInt(valueCount) + minNumber;
        }
        return (int) peg.random.nextLong(minNumber, (long) maxNumber + 1);
    }

    private float generateRandomValue(float minNumber, float maxNumber) {
        if (minNumber == maxNumber) {
            return minNumber;
        }
        return Math.min(peg.random.nextFloat(Math.nextUp(maxNumber) - minNumber) + minNumber, maxNumber);
    }

    @Transactional
    private void generateSprint(TestInfo testInfo, RandomCase randomCase, Feature project) throws Exception {
        int availableUsers = peg.getUsers().size();
        if (availableUsers == 0) {
            throw new IllegalStateException("Cannot generate a sprint without available users");
        }
        int        minUsersPerSprint = Math.max(1, Math.min(randomCase.usersPerSprint().min(), availableUsers));
        int        maxUsersPerSprint = Math.max(minUsersPerSprint, Math.min(randomCase.usersPerSprint().max(), availableUsers));
        int        numberOfUsers     = peg.random.nextInt(maxUsersPerSprint - minUsersPerSprint + 1) + minUsersPerSprint;
        List<User> shuffledUsers     = new ArrayList<>(peg.getUsers());
        shuffledUsers.sort(Comparator.comparing(User::getName).thenComparing(User::getEmail));
        Collections.shuffle(shuffledUsers, peg.random);
        List<User> sprintUsers = shuffledUsers.subList(0, numberOfUsers);
        peg.random.setSeed(peg.nameGenerator.generateSprintName(peg.getSprintIndex()).hashCode());
//        System.out.println("Number of users=" + numberOfUsers);
        try (Profiler pc1 = new Profiler(SampleType.JPA)) {
            // Capture current sprint index before creating the sprint
            int currentSprintIndex = peg.getCurrentSprintIndex();
            PersistingEntityGenerator.setUser(PersistingEntityGenerator.INITIAL_ADMIN, "ROLE_USER");//Christopher creates the story of every sprint
            Sprint generatedSprint = peg.addRandomSprint(project);
            Sprint sprint          = generatedSprint;//sprintApi.getById(generatedSprint.getId());
            sprint.initialize();
            if (randomCase.stories().max() > 0) {
                int           numberOfStories = generateRandomValue(randomCase.stories().min(), randomCase.stories().max());
                LocalDateTime startDateTime   = randomCase.getStartDate().atStartOfDay().plusHours(8);
                startDateTime = sprint.getCalendar().getNextWorkStart(startDateTime);
                PersistingEntityGenerator.setUser(PersistingEntityGenerator.INITIAL_ADMIN, "ROLE_USER");//Christopher creates the milestone of every sprint
                Task startMilestone = peg.addTask(sprint, null, "Start", startDateTime, Duration.ZERO, null, null, null, TaskMode.MANUALLY_SCHEDULED, true);

                // Get shuffled story names for this sprint to ensure variety
                List<String> sprintStoryNames = peg.nameGenerator.getShuffledStoryNames(currentSprintIndex, numberOfStories);

                for (int f = 0; f < numberOfStories; f++) {
                    String storyName = sprintStoryNames.get(f);
                    PersistingEntityGenerator.setUser(PersistingEntityGenerator.INITIAL_ADMIN, "ROLE_USER");//Christopher creates teh story of every sprint
                    Task story         = peg.addParentTask(storyName, sprint, null, startMilestone);
                    int  numberOfTasks = generateRandomValue(randomCase.tasks().min(), randomCase.tasks().max());
                    for (int t = 0; t < numberOfTasks; t++) {
                        //pic a user from the sprint users to assign the task to
                        int userIndex = peg.random.nextInt(sprintUsers.size());
//                    System.out.println("User index=" + userIndex);
                        User user = sprintUsers.get(userIndex);
                        // Convert the configured day range to its original hour interval before truncating to whole hours.
                        float  minHours         = peg.random.nextFloat(randomCase.taskDurationDays().max() * 7.5f) + 1;
                        float  maxHours         = minHours + peg.random.nextFloat() * minHours;
                        String minWork          = String.format("%dh", (int) minHours);
                        String maxWork          = String.format("%dh", (int) maxHours);
                        String workName         = NameGenerator.generateWorkName(storyName, t);
                        String notes            = peg.random.nextFloat() < 0.8f ? peg.nameGenerator.generateWorkNotes(storyName, workName) : null;
                        Task   depenedenycyTask = null;
                        if (peg.random.nextFloat(1) > 0.5f && !sprint.getTasks().isEmpty()) {
                            int tries = 8;
                            do {
                                depenedenycyTask = sprint.getTasks().get(peg.random.nextInt(sprint.getTasks().size()));
                                //make sure this task is not a parent of our parent and not a milestone
                                if (depenedenycyTask.isMilestone() || depenedenycyTask.isAncestorOf(story)) {
                                    depenedenycyTask = null;
                                    tries--;
                                }
                            }
                            while (depenedenycyTask == null && tries > 0);
                        }
                        PersistingEntityGenerator.setUser(user.getEmail(), "ROLE_USER");//Task is created by the users who own it
                        peg.addTask(workName, minWork, maxWork, notes, user, sprint, story, depenedenycyTask);
                    }
                }
            }
            peg.createDeliveryBufferTask(sprint, Duration.ZERO);
            try (Profiler pc2 = new Profiler(SampleType.CPU)) {
                sprint.initialize();
                sprint.initUserMap(peg.getSprintUser(sprint.getId()));
            }
            try (Profiler pc3 = new Profiler(SampleType.CPU)) {
                levelResourcesAndPersist(testInfo, sprint, null);
            }
        }
        Profiler.log("generateProductsIfNeeded-" + randomCase.getTestCaseIndex());
    }

    protected String generateTestCaseName(TestInfo testInfo) {
        String displayName = testInfo.getDisplayName();
        String methodName  = TestInfoUtil.getTestMethodName(testInfo);
        if (displayName.startsWith("[")) {
            //parametrized test case
            //[1] mppFileName=references\CREQ11793 Siemens OMS 2.0 Ph2 SMIME-rcp.mpp
            String bullet = displayName.substring(0, displayName.indexOf(' '));
            if (displayName.contains("mppFileName=")) {
                String mppFileName = displayName.substring(displayName.indexOf('\\') + 1, displayName.lastIndexOf("-rcp."));
                if (mppFileName.length() > 10) {
                    mppFileName = mppFileName.substring(0, 7) + "...";
                }
                return bullet + " " + methodName + " (" + mppFileName + ")";
            } else {
                return bullet + methodName;
            }
        } else {
            return methodName;
        }
    }


    private int getMaxTaskNameLength(List<Task> taskList) {
        int maxNameLength = 0;
        for (Task task : taskList) {
            if (GanttUtil.isValidTask(task)) {
                maxNameLength = Math.max(maxNameLength, task.getName().length());
            }
        }
        return maxNameLength;
    }

    protected GanttContext initializeInstances() throws Exception {
        GanttContext gc = new GanttContext();
        gc.allUsers    = peg.userApi.getAll();
        gc.allProducts = peg.productApi.getAll();
        gc.allVersions = peg.versionApi.getAll();
        gc.allFeatures = peg.featureApi.getAll();
        gc.allSprints  = peg.sprintApi.getAll();
        gc.allTasks    = peg.taskApi.getAll();
        gc.allWorklogs = peg.worklogApi.getAll();
        gc.initialize();

        return gc;
    }

    public static boolean isValidTask(net.sf.mpxj.Task task) {
        //ignore task with ID 0
        //ignore tasks that have no name
        //ignore tasks that do not have a start date or finish date
        return task.getID() != 0 && task.getUniqueID() != null && task.getName() != null && task.getStart() != null && task.getFinish() != null && (task.getID() != 1);
    }

    private void levelResources(Sprint sprint) throws Exception {
        initializeInstances();
        GanttUtil         ganttUtil = new GanttUtil();
        GanttErrorHandler eh        = new GanttErrorHandler();
        if (sprint.getStart() == null)
            sprint.setStart(ParameterOptions.getLocalNow());//new sprint always starts today
        ganttUtil.levelResources(eh, sprint, "", sprint.getStart());
    }

    protected void levelResourcesAndPersist(TestInfo testInfo, Sprint sprint, ProjectFile projectFile) throws Exception {
        levelResources(sprint);

        //save back to the database
        peg.persistTasksAndSprint(sprint);
        if (projectFile == null) {
            try (Profiler pc = new Profiler(SampleType.FILE)) {
                storeExpectedResult(testInfo, sprint);
            }
        }
    }

    /**
     * Cross-sprint resource leveling: iteratively detects task overlaps between sprints for the same
     * resource and shifts the later sprint forward until no overlap remains.
     * <p>
     * After each shift the affected sprint is re-leveled (respecting weekends and holidays) before
     * the next comparison round begins. The loop terminates when a full pass over all sprint pairs
     * produces no changes.
     * </p>
     */
    private void levelSprints() throws Exception {
        boolean anyChanged;
        do {
            anyChanged = false;
            outer:
            for (int i = 0; i < peg.getSprints().size(); i++) {
                for (int j = i + 1; j < peg.getSprints().size(); j++) {
                    Sprint earlier     = peg.getSprints().get(i);
                    Sprint later       = peg.getSprints().get(j);
                    long   overlapDays = computeResourceOverlapDays(earlier, later);
                    if (overlapDays > 0) {
                        logger.info("Resource overlap of {} days detected between sprint '{}' and '{}'; shifting '{}' forward.",
                                overlapDays, earlier.getName(), later.getName(), later.getName());
                        if (shiftSprintAndRelevel(later, overlapDays)) {
                            anyChanged = true;
                            break outer;
                        }
                    }
                }
            }
        } while (anyChanged);
    }

//    /**
//     * Loads a sprint from the database and fully initializes it with its users and tasks,
//     * making it ready for overlap detection or resource leveling.
//     *
//     * @param sprintId id of the sprint to load
//     * @return fully initialized {@link Sprint}
//     */
//    private Sprint loadSprintWithTasks(UUID sprintId) {
//        Sprint sprint = peg.sprintApi.getById(sprintId);
//        sprint.initialize();
//        sprint.initUserMap(peg.userApi.getAll(sprintId));
//        sprint.initTaskMap(peg.taskApi.getAll(sprintId), peg.worklogApi.getAll(sprintId));
//        return sprint;
//    }

    private void logProjectTasks(String fileName, Sprint sprint, String referenceFileName, Sprint referenceSprint) {
        logger.trace("----------------------------------------------------------------------");
        logger.trace("Reference File Name=" + referenceFileName);
        logTasks(referenceSprint.getTasks());
        logger.trace("----------------------------------------------------------------------");
        logger.trace("File Name=" + fileName);
        logTasks(sprint, referenceSprint);
        logger.trace("----------------------------------------------------------------------");
    }

    private void logTask(Task task, Task referenceTask, int maxNameLength) {
        String   buffer         = "";
        String   criticalString = task.isCritical() ? "Y" : "N";
        String   startString    = DateUtil.createDateString(task.getStart(), dtfymdhmss);
        String   finishString   = DateUtil.createDateString(task.getFinish(), dtfymdhmss);
        String   durationString = null;
        Duration duration       = task.getDuration();
        if (duration != null) {
            //            int minutes = (int) ((duration.getDuration() * 7.5 * 60 * 60) / 60);
            //            double seconds = (duration.getDuration() * 7.5 * 60 * 60 - minutes * 60);
            durationString = DateUtil.createDurationString(duration, true, true, true);
        }
        Duration referenceDuration = null;
        if (referenceTask != null) {
            referenceDuration = referenceTask.getDuration();
            //            int minutes = (int) ((duration.getDuration() * 7.5 * 60 * 60) / 60);
            //            double seconds = (duration.getDuration() * 7.5 * 60 * 60 - minutes * 60);
//            String referenceDurationString = DateUtil.createDurationString(referenceDuration, true, true, true);
        }
        String          criticalFlag = ANSI_GREEN;
        String          startFlag    = ANSI_GREEN;
        String          finishFlag   = ANSI_GREEN;
        String          durationFlag = ANSI_GREEN;
        ProjectCalendar calendar     = GanttUtil.getCalendar(task);
        if (referenceTask != null) {
            if (task.getChildTasks().isEmpty() && task.isCritical() != referenceTask.isCritical()) {
                criticalFlag = ANSI_RED;
            }
            if (task.getStart() == null) {
                startFlag = ANSI_RED;
            } else if (!GanttUtil.equals(calendar, task.getStart(), referenceTask.getStart())) {
                startFlag = ANSI_RED;
            } else if (!task.getStart().equals(referenceTask.getStart())) {
                startFlag = ANSI_YELLOW;
            }
            if (task.getFinish() == null) {
                finishFlag = ANSI_RED;
            } else if (!GanttUtil.equals(calendar, task.getFinish(), referenceTask.getFinish())) {
                finishFlag = ANSI_RED;

            } else if (!task.getFinish().equals(referenceTask.getFinish())) {
                finishFlag = ANSI_YELLOW;
            }
            if (task.getDuration() == null) {
                durationFlag = ANSI_RED;
            } else if (!GanttUtil.equals(task.getDuration(), referenceTask.getDuration())) {
                durationFlag = ANSI_RED;
            }

        }
        buffer += String.format("[%s] N='%-" + maxNameLength + "s' C=%s%s%s S='%s%20s%s' D='%s%-19s%s' F='%s%20s%s'", task.getKey(),//
                task.getName(),//
                criticalFlag, criticalString, ANSI_RESET,//
                startFlag, startString, ANSI_RESET,//
                durationFlag, durationString, ANSI_RESET,//
                finishFlag, finishString, ANSI_RESET);
        logger.trace(buffer);
    }

    protected void logTasks(List<Task> taskList) {
        int maxNameLength = getMaxTaskNameLength(taskList);
        for (Task task : taskList) {
            if (GanttUtil.isValidTask(task)) {
                logTask(task, null, maxNameLength);
            }
        }
    }

    protected void logTasks(Sprint sprint, Sprint referenceSprint) {
        int maxNameLength = getMaxTaskNameLength(sprint.getTasks());
        for (Task task : sprint.getTasks()) {
            if (GanttUtil.isValidTask(task)) {
                logTask(task, referenceSprint.getTaskById(task.getId()), maxNameLength);
            }
        }
    }

    protected void setTestCaseName(String testClassName, String testMethodName) {
        testResultFolder = testResultFolder + "/" + testClassName;
        new File(testResultFolder).mkdirs();
        testReferenceResultFolder = testReferenceResultFolder + "/" + testClassName;
        new File(testReferenceResultFolder).mkdirs();
    }

    /**
     * Shifts the manually-scheduled start milestone(s) of the given sprint forward by
     * {@code shiftDays} calendar days, then re-levels its resources so that weekends,
     * holidays, and intra-sprint dependencies are respected.
     *
     * @param sprint    the sprint to shift
     * @param shiftDays number of calendar days to add to the start milestone
     * @return {@code true} if at least one milestone was shifted and the sprint was re-leveled;
     * {@code false} if no manually-scheduled milestone was found (overlap cannot be resolved)
     */
    private boolean shiftSprintAndRelevel(Sprint sprint, long shiftDays) throws Exception {
        boolean shifted = false;
        for (Task task : sprint.getTasks()) {
            if (task.isMilestone() && task.getTaskMode() == TaskMode.MANUALLY_SCHEDULED && task.getStart() != null) {
                LocalDateTime shiftedStart = task.getStart().plusDays(shiftDays);
                shiftedStart = sprint.getCalendar().getNextWorkStart(shiftedStart);//adjust for weekends and holidays
                logger.debug("Shifting milestone '{}' of sprint '{}' from {} to {} (+{} days)", task.getName(), sprint.getName(), task.getStart(), shiftedStart, shiftDays);
                task.setStart(shiftedStart);
//                taskApi.update(task);
                shifted = true;
            }
        }
        if (!shifted) {
            //TODO move sprint start
            logger.warn("Sprint '{}' has no manually-scheduled milestone; cannot resolve resource overlap.", sprint.getName());
            return false;
        }
        // Reload from DB so that the leveler sees the updated milestone date
//        levelResources(loadSprintWithTasks(sprint.getId()));
        //TODO do we need to always reload the whole sprint from db for leveling?
        levelResources(sprint);
        return true;
    }

    private void store(String directory, TestInfo testInfo, Sprint sprint, boolean overwrite) throws IOException {
        Path filePath = Paths.get(directory, TestInfoUtil.getTestMethodName(testInfo) + ".json");
        if (overwrite || !Files.exists(filePath)) {
            Map<String, Object> container = new LinkedHashMap<>();
            container.put("users", sprint.getUserMap().values().stream().sorted(Comparator.comparing(User::getName)).toList());
            container.put("sprint", sprint);
            container.put("tasks", sprint.getTasks());

            String json = peg.jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(container);
            Files.writeString(filePath, json, StandardCharsets.UTF_8);
        }
    }

    private void storeExpectedResult(TestInfo testCaseInfo, Sprint sprint) throws IOException {
        store(testResultFolder, testCaseInfo, sprint, true);
    }

    private void storeResult(TestInfo testCaseInfo) throws IOException {
        String fileName      = TestInfoUtil.getTestMethodName(testCaseInfo) + ".json";
        Path   referencePath = Paths.get(testReferenceResultFolder, fileName);
        if (!Files.exists(referencePath)) {
            Files.copy(Paths.get(testResultFolder, fileName), referencePath);
        }
    }

//    @Override
//    protected void testAllAndPrintTables() {
//        //we do not want to test gantt charts same way as the other tests
//    }

}
