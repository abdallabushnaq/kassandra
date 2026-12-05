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
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.util;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.ToString;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Holds the randomized generation settings for one test case.
 */
@Getter
@ToString(callSuper = false)
public class RandomCase {
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("uuuu-MM-dd", Locale.ROOT);
    private static final DateTimeFormatter NOW_FORMATTER  = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH-mm", Locale.ROOT);

    private final boolean        capOverrunAtMaximum;
    private final boolean        resourceBottlenecks;
    // Unstarted tasks load with their minimum as remaining work; keep those same tasks at minimum in the separately
    // generated reference, rather than assigning them additional work simply because earlier work finished sooner.
    private final Set<String>    minimumEstimateTaskKeys;
    private final OffsetDateTime now;
    @Getter(AccessLevel.NONE)
    private final MinMaxNumber   numberOfFeatures;
    @Getter(AccessLevel.NONE)
    private final MinMaxNumber   numberOfProducts;
    @Getter(AccessLevel.NONE)
    private final MinMaxNumber   numberOfSprints;
    @Getter(AccessLevel.NONE)
    private final MinMaxNumber   numberOfStories;
    @Getter(AccessLevel.NONE)
    private final MinMaxNumber   numberOfTasks;
    @Getter(AccessLevel.NONE)
    private final MinMaxNumber   numberOfUsers;
    @Getter(AccessLevel.NONE)
    private final MinMaxNumber   numberOfUsersPerSprint;
    @Getter(AccessLevel.NONE)
    private final MinMaxNumber   numberOfVersions;
    private final long           seed;
    private final float          sickSprintProbability;
    private final float          overrunProbability;
    private final LocalDate      startDate;
    @Getter(AccessLevel.NONE)
    private final MinMaxNumber   taskDurationDays;
    private final int            testCaseIndex;

    private RandomCase(RandomCaseBuilder builder) {
        capOverrunAtMaximum    = builder.capOverrunAtMaximum;
        resourceBottlenecks     = builder.resourceBottlenecks;
        minimumEstimateTaskKeys = Set.copyOf(builder.minimumEstimateTaskKeys);
        numberOfFeatures       = builder.numberOfFeatures;
        numberOfProducts       = builder.numberOfProducts;
        numberOfSprints        = builder.numberOfSprints;
        numberOfStories        = builder.numberOfStories;
        numberOfTasks          = builder.numberOfTasks;
        numberOfUsers          = builder.numberOfUsers;
        numberOfUsersPerSprint = builder.numberOfUsersPerSprint;
        numberOfVersions       = builder.numberOfVersions;
        taskDurationDays       = builder.taskDurationPerDay;
        now                    = builder.now;
        seed                   = builder.seed;
        sickSprintProbability  = builder.sickSprintProbability;
        overrunProbability      = builder.overrunProbability;
        startDate              = builder.startDate;
        testCaseIndex          = builder.testCaseIndex;
    }

    /**
     * Creates a builder for a randomized test case.
     *
     * @return a new builder
     */
    public static RandomCaseBuilder builder() {
        return new RandomCaseBuilder();
    }

    /**
     * Returns the feature-count range.
     *
     * @return the feature-count range
     */
    public MinMaxNumber features() {
        return numberOfFeatures;
    }

    /**
     * Creates a copy of this case with selected generation settings changed.
     *
     * @param configuration updates to apply to a copy of this case's builder
     * @return the configured copy
     */
    public RandomCase withProbabilities(Consumer<RandomCaseBuilder> configuration) {
        Objects.requireNonNull(configuration, "configuration");
        RandomCaseBuilder builder = copyBuilder();
        configuration.accept(builder);
        return builder.build();
    }

    private RandomCaseBuilder copyBuilder() {
        return new RandomCaseBuilder()
                .testCaseIndex(testCaseIndex)
                .now(now)
                .startDate(startDate)
                .numberOfProducts(numberOfProducts.min(), numberOfProducts.max())
                .numberOfVersions(numberOfVersions.min(), numberOfVersions.max())
                .numberOfFeatures(numberOfFeatures.min(), numberOfFeatures.max())
                .numberOfSprints(numberOfSprints.min(), numberOfSprints.max())
                .taskDurationPerDay(taskDurationDays.min(), taskDurationDays.max())
                .numberOfStories(numberOfStories.min(), numberOfStories.max())
                .numberOfUsers(numberOfUsers.min(), numberOfUsers.max())
                .numberOfUsersPerSprint(numberOfUsersPerSprint.min(), numberOfUsersPerSprint.max())
                .numberOfTasks(numberOfTasks.min(), numberOfTasks.max())
                .seed(seed)
                .sickSprintProbability(sickSprintProbability)
                .overrunProbability(overrunProbability)
                .resourceBottlenecks(resourceBottlenecks)
                .capOverrunAtMaximum(capOverrunAtMaximum)
                .minimumEstimateTaskKeys(minimumEstimateTaskKeys);
    }

    private String formatDate(LocalDate date) {
        return date == null ? "0000-00-00" : date.format(DATE_FORMATTER);
    }

    private String formatNow(OffsetDateTime timestamp) {
        if (timestamp == null) {
            return "0000-00-00T00-00";
        }
        return timestamp.format(NOW_FORMATTER);
    }

    private String formatRange(MinMaxNumber range) {
        return "{" + String.format(Locale.ROOT, "%02d-%02d", range.min(), range.max()) + "}";
    }

    /**
     * Generates a stable filename-safe name for snapshots created from this case.
     *
     * @return the name identifying the generated data settings
     */
    public String generateName() {
        return String.join("_",
                "P" + formatRange(numberOfProducts),
                "V" + formatRange(numberOfVersions),
                "F" + formatRange(numberOfFeatures),
                "S" + formatRange(numberOfSprints),
                "St" + formatRange(numberOfStories),
                "T" + formatRange(numberOfTasks),
                "TD" + formatRange(taskDurationDays),
                "U" + formatRange(numberOfUsers),
                "UpS" + formatRange(numberOfUsersPerSprint),
                String.format(Locale.ROOT, "%%%03d", Math.round(sickSprintProbability * 100)),
                String.format(Locale.ROOT, "DLY%03d", Math.round(overrunProbability * 100))
                        + (capOverrunAtMaximum ? "CAP" : "")
                        + (resourceBottlenecks ? "BOTTLENECK" : "")
                        + (minimumEstimateTaskKeys.isEmpty() ? "" : String.format(Locale.ROOT, "MIN%08x", minimumEstimateTaskKeys.hashCode())),
                "S{" + formatDate(startDate) + "}",
                // Colons are invalid in Windows filenames; keep a fixed-width, minute-resolution time.
                "N{" + formatNow(now) + "}",
                String.format(Locale.ROOT, "s%02d", seed)) + ".snapshot";
    }

    /**
     * Returns the product-count range.
     *
     * @return the product-count range
     */
    public MinMaxNumber products() {
        return numberOfProducts;
    }

    /**
     * Returns the sprint-count range.
     *
     * @return the sprint-count range
     */
    public MinMaxNumber sprints() {
        return numberOfSprints;
    }

    /**
     * Returns the story-count range.
     *
     * @return the story-count range
     */
    public MinMaxNumber stories() {
        return numberOfStories;
    }

    /**
     * Returns the task-duration-per-day range.
     *
     * @return the task-duration-per-day range
     */
    public MinMaxNumber taskDurationDays() {
        return taskDurationDays;
    }

    /**
     * Returns the task-count range.
     *
     * @return the task-count range
     */
    public MinMaxNumber tasks() {
        return numberOfTasks;
    }

    /**
     * Returns the user-count range.
     *
     * @return the user-count range
     */
    public MinMaxNumber users() {
        return numberOfUsers;
    }

    /**
     * Returns the users-per-sprint range.
     *
     * @return the users-per-sprint range
     */
    public MinMaxNumber usersPerSprint() {
        return numberOfUsersPerSprint;
    }

    /**
     * Returns the version-count range.
     *
     * @return the version-count range
     */
    public MinMaxNumber versions() {
        return numberOfVersions;
    }

    /**
     * Builds {@link RandomCase} instances.
     */
    public static class RandomCaseBuilder {
        private boolean        capOverrunAtMaximum;
        private boolean        resourceBottlenecks;
        private Set<String>    minimumEstimateTaskKeys = Set.of();
        private OffsetDateTime now;
        private MinMaxNumber   numberOfFeatures       = new MinMaxNumber(0, 0);
        private MinMaxNumber   numberOfProducts       = new MinMaxNumber(0, 0);
        private MinMaxNumber   numberOfSprints        = new MinMaxNumber(0, 0);
        private MinMaxNumber   numberOfStories        = new MinMaxNumber(0, 0);
        private MinMaxNumber   numberOfTasks          = new MinMaxNumber(0, 0);
        private MinMaxNumber   numberOfUsers          = new MinMaxNumber(0, 0);
        private MinMaxNumber   numberOfUsersPerSprint = new MinMaxNumber(0, 0);
        private MinMaxNumber   numberOfVersions       = new MinMaxNumber(0, 0);
        private long           seed;
        private float          sickSprintProbability  = 0.5f;
        private float          overrunProbability      = 0.5f;
        private LocalDate      startDate;
        private MinMaxNumber   taskDurationPerDay     = new MinMaxNumber(0, 0);
        private int            testCaseIndex;

        /**
         * Creates a randomized test case using the configured values.
         *
         * @return the new randomized test case
         */
        public RandomCase build() {
            return new RandomCase(this);
        }

        /**
         * Caps generated overrunning tasks at their maximum estimates while retaining the random sequence.
         *
         * @param cap whether generated overruns should be capped
         * @return this builder
         */
        public RandomCaseBuilder capOverrunAtMaximum(boolean cap) {
            capOverrunAtMaximum = cap;
            return this;
        }

        /**
         * Keeps tasks that were unstarted in the observed scenario at their minimum estimates in the reference.
         * This matches the replay, which cannot infer a different remaining estimate for a task with no worklogs.
         *
         * @param taskKeys stable keys of tasks that have not started in the observed scenario
         * @return this builder
         */
        public RandomCaseBuilder minimumEstimateTaskKeys(Set<String> taskKeys) {
            minimumEstimateTaskKeys = Set.copyOf(taskKeys);
            return this;
        }

        /**
         * Sets the current timestamp.
         *
         * @param now the current timestamp
         * @return this builder
         * @throws IllegalArgumentException if the year is outside the four-digit snapshot-name format
         */
        public RandomCaseBuilder now(OffsetDateTime now) {
            if (now != null) {
                validateYear(now.getYear(), "now");
            }
            this.now = now;
            return this;
        }

        /**
         * Sets the feature-count range.
         *
         * @param min the minimum feature count
         * @param max the maximum feature count
         * @return this builder
         */
        public RandomCaseBuilder numberOfFeatures(int min, int max) {
            numberOfFeatures = new MinMaxNumber(min, max);
            return this;
        }

        /**
         * Sets the product-count range.
         *
         * @param min the minimum product count
         * @param max the maximum product count
         * @return this builder
         */
        public RandomCaseBuilder numberOfProducts(int min, int max) {
            numberOfProducts = new MinMaxNumber(min, max);
            return this;
        }

        /**
         * Sets the sprint-count range.
         *
         * @param min the minimum sprint count
         * @param max the maximum sprint count
         * @return this builder
         */
        public RandomCaseBuilder numberOfSprints(int min, int max) {
            numberOfSprints = new MinMaxNumber(min, max);
            return this;
        }

        /**
         * Sets the story-count range.
         *
         * @param min the minimum story count
         * @param max the maximum story count
         * @return this builder
         */
        public RandomCaseBuilder numberOfStories(int min, int max) {
            numberOfStories = new MinMaxNumber(min, max);
            return this;
        }

        /**
         * Sets the task-count range.
         *
         * @param min the minimum task count
         * @param max the maximum task count
         * @return this builder
         */
        public RandomCaseBuilder numberOfTasks(int min, int max) {
            numberOfTasks = new MinMaxNumber(min, max);
            return this;
        }

        /**
         * Sets the user-count range.
         *
         * @param min the minimum user count
         * @param max the maximum user count
         * @return this builder
         */
        public RandomCaseBuilder numberOfUsers(int min, int max) {
            numberOfUsers = new MinMaxNumber(min, max);
            return this;
        }

        /**
         * Sets the users-per-sprint range.
         *
         * @param min the minimum users per sprint
         * @param max the maximum users per sprint
         * @return this builder
         */
        public RandomCaseBuilder numberOfUsersPerSprint(int min, int max) {
            numberOfUsersPerSprint = new MinMaxNumber(min, max);
            return this;
        }

        /**
         * Sets the version-count range.
         *
         * @param min the minimum version count
         * @param max the maximum version count
         * @return this builder
         */
        public RandomCaseBuilder numberOfVersions(int min, int max) {
            numberOfVersions = new MinMaxNumber(min, max);
            return this;
        }

        /**
         * Sets the random seed.
         *
         * @param seed the random seed
         * @return this builder
         * @throws IllegalArgumentException if the seed is outside the range 0-99
         */
        public RandomCaseBuilder seed(long seed) {
            if (seed < 0 || seed > 99) {
                throw new IllegalArgumentException("Seed must be between 0 and 99");
            }
            this.seed = seed;
            return this;
        }

        /**
         * Sets the probability that a sprint receives a critical-path sick leave.
         *
         * @param probability probability between zero and one, inclusive
         * @return this builder
         */
        public RandomCaseBuilder sickSprintProbability(float probability) {
            if (!Float.isFinite(probability) || probability < 0f || probability > 1f) {
                throw new IllegalArgumentException("Sick sprint probability must be between 0 and 1");
            }
            sickSprintProbability = probability;
            return this;
        }

        /**
         * Sets the probability that a sprint's generated worklogs overrun task estimates.
         *
         * @param probability overrun probability between zero and one, inclusive
         * @return this builder
         */
        public RandomCaseBuilder overrunProbability(float probability) {
            if (!Float.isFinite(probability) || probability < 0f || probability > 1f) {
                throw new IllegalArgumentException("Overrun probability must be between 0 and 1");
            }
            overrunProbability = probability;
            return this;
        }

        /**
         * Enables shared user capacity across sprints during worklog generation.
         *
         * @param enabled whether to simulate cross-sprint contention
         * @return this builder
         */
        public RandomCaseBuilder resourceBottlenecks(boolean enabled) {
            resourceBottlenecks = enabled;
            return this;
        }

        /**
         * Sets the generated-data start date.
         *
         * @param startDate the start date
         * @return this builder
         * @throws IllegalArgumentException if the year is outside the four-digit snapshot-name format
         */
        public RandomCaseBuilder startDate(LocalDate startDate) {
            if (startDate != null) {
                validateYear(startDate.getYear(), "startDate");
            }
            this.startDate = startDate;
            return this;
        }

        /**
         * Sets the task-duration-per-day range.
         *
         * @param min the minimum duration in days
         * @param max the maximum duration in days
         * @return this builder
         */
        public RandomCaseBuilder taskDurationPerDay(int min, int max) {
            taskDurationPerDay = new MinMaxNumber(min, max);
            return this;
        }

        /**
         * Sets the test-case index.
         *
         * @param testCaseIndex the test-case index
         * @return this builder
         */
        public RandomCaseBuilder testCaseIndex(int testCaseIndex) {
            this.testCaseIndex = testCaseIndex;
            return this;
        }

        private void validateYear(int year, String fieldName) {
            if (year < 0 || year > 9999) {
                throw new IllegalArgumentException(fieldName + " year must be between 0000 and 9999");
            }
        }
    }
}
