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

package de.bushnaq.abdalla.kassandra.config;

import jakarta.annotation.PostConstruct;
import lombok.Data;
import lombok.Getter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuration holder for Kassandra-related settings.
 * Provides static access to configuration values for use in DTOs.
 */
@Component
@ConfigurationProperties(prefix = "kassandra")
@Data
public class KassandraProperties {

    /**
     * Bound from {@code kassandra.mode}.
     */
    private        Mode     mode                   = Mode.PRODUCTION;
    /**
     * Bound from {@code kassandra.ai.*}.
     */
    private        Ai       ai                     = new Ai();
    /**
     * Bound from {@code kassandra.about.*}.
     */
    private        About    about                  = new About();
    /**
     * Bound from {@code kassandra.gantt.*}.
     */
    private        Gantt    gantt                  = new Gantt();
    /**
     * Bound from {@code kassandra.sprint-overview.*}.
     */
    private        SprintOverview sprintOverview   = new SprintOverview();
    /**
     * Bound from {@code kassandra.calendar-axes.*}.
     */
    private        CalendarAxes calendarAxes       = new CalendarAxes();
    /**
     * Static holder so plain DTOs (e.g. User) can access the value without injection.
     * -- GETTER --
     * Get the number of months to look ahead for holidays.
     *
     * @return the number of months to look ahead for holidays
     */
    @Getter
    private static long     holidayLookAheadMonths = 24;
    /**
     * A sprint needs attention when its delay is more than this part of its length, in percent.
     */
    @Getter
    private static int      attentionDelayPercent  = 20;
    /**
     * Bound from {@code kassandra.attention.*}.
     */
    private        Attention attention             = new Attention();
    /**
     * Bound from {@code kassandra.holidays.*}.
     */
    private        Holidays holidays               = new Holidays();
    /**
     * Bound from {@code kassandra.lm-studio.*}.
     */
    private        LmStudio lmStudio               = new LmStudio();
    /**
     * Bound from {@code kassandra.undo-redo.*}.
     */
    private        UndoRedo undoRedo               = new UndoRedo();

    /**
     * Copies the bound instance values into static fields after Spring has set them.
     */
    @PostConstruct
    void init() {
        gantt.validate();
        sprintOverview.validate();
        calendarAxes.validate();
        holidayLookAheadMonths = holidays.getLookAheadMonths();
        attentionDelayPercent  = attention.getDelayPercent();
    }

    /**
     * Updates the static holiday look-ahead value used by DTOs outside Spring injection.
     *
     * @param lookAheadMonths number of months to look ahead
     */
    public static void setHolidayLookAheadMonths(long lookAheadMonths) {
        holidayLookAheadMonths = lookAheadMonths;
    }

    /**
     * Updates the static limit used by code outside Spring injection.
     *
     * @param delayPercent delay in percent of the length of a sprint
     */
    public static void setAttentionDelayPercent(int delayPercent) {
        attentionDelayPercent = delayPercent;
    }

    @Data
    public static class Attention {
        /**
         * Bound from {@code kassandra.attention.delay-percent}.
         */
        private int delayPercent = 20;
    }

    @Data
    public static class Ai {
        /**
         * Bound from {@code kassandra.ai.filter-model}.
         */
        private String  filterModel   = "";
        /**
         * Maximum number of tokens to generate. Bound from {@code kassandra.ai.max-tokens}.
         * When null the model default is used.
         */
        private Integer maxTokens     = null;
        /**
         * Bound from {@code kassandra.ai.mcp-model}.
         */
        private String  mcpModel      = "";
        /**
         * Random seed for reproducible outputs. Bound from {@code kassandra.ai.seed}.
         * When null the model default is used.
         */
        private Integer seed          = null;
        /**
         * Sampling temperature (0.0 = deterministic). Bound from {@code kassandra.ai.temperature}.
         * When null the model default is used.
         */
        private Double  temperature   = null;
    }

    @Data
    public static class About {
        /**
         * Optional Stable Diffusion seed for the About View image. When null, a random seed is used.
         */
        private Long   imageSeed = null;
        /**
         * Optional Stable Diffusion LoRA prompt for the About View image. When null, a random LoRA is used.
         */
        private String imageLora = null;
    }

    /**
     * Minimum effective day widths, in pixels, for Gantt chart details.
     */
    @Data
    public static class Gantt {
        private double renderTaskProgressBarAtDayWidth    = 2;
        private double renderTaskProgressTextAtDayWidth   = 22;
        private double renderTaskKeyAtDayWidth            = 22;
        private double renderTaskNonWorkingDaysAtDayWidth = 20;
        private double renderTaskBorderAtDayWidth         = 20;
        private double renderMilestoneStartDateAtDayWidth = 20;
        private double renderMilestoneStartTimeAtDayWidth = 20;
        private double renderMilestoneBorderAtDayWidth    = 20;
        private double renderDependenciesAtDayWidth       = 20;

        private void validate() {
            validateThreshold("render-task-progress-bar-at-day-width", renderTaskProgressBarAtDayWidth);
            validateThreshold("render-task-progress-text-at-day-width", renderTaskProgressTextAtDayWidth);
            validateThreshold("render-task-key-at-day-width", renderTaskKeyAtDayWidth);
            validateThreshold("render-task-non-working-days-at-day-width", renderTaskNonWorkingDaysAtDayWidth);
            validateThreshold("render-task-border-at-day-width", renderTaskBorderAtDayWidth);
            validateThreshold("render-milestone-start-date-at-day-width", renderMilestoneStartDateAtDayWidth);
            validateThreshold("render-milestone-start-time-at-day-width", renderMilestoneStartTimeAtDayWidth);
            validateThreshold("render-milestone-border-at-day-width", renderMilestoneBorderAtDayWidth);
            validateThreshold("render-dependencies-at-day-width", renderDependenciesAtDayWidth);
        }

        private static void validateThreshold(String name, double value) {
            if (!Double.isFinite(value) || value < 0)
                throw new IllegalArgumentException("kassandra.gantt." + name + " must be finite and non-negative");
        }
    }

    /**
     * Minimum effective day widths, in pixels, for sprint overview details.
     */
    @Data
    public static class SprintOverview {
        private int renderSprintEndDateAtDayWidth   = 8;
        private int renderSprintProgressAtDayWidth  = 2;
        private int renderSprintStartDateAtDayWidth = 8;
        private int renderSprintStatusAtDayWidth    = 8;

        private void validate() {
            validateThreshold("render-sprint-end-date-at-day-width", renderSprintEndDateAtDayWidth);
            validateThreshold("render-sprint-progress-at-day-width", renderSprintProgressAtDayWidth);
            validateThreshold("render-sprint-start-date-at-day-width", renderSprintStartDateAtDayWidth);
            validateThreshold("render-sprint-status-at-day-width", renderSprintStatusAtDayWidth);
        }

        private static void validateThreshold(String name, int value) {
            if (value < 0)
                throw new IllegalArgumentException("kassandra.sprint-overview." + name + " must be non-negative");
        }
    }

    /**
     * Minimum effective day widths, in pixels, for calendar-axis details.
     */
    @Data
    public static class CalendarAxes {
        private double dayOfMonthMinDayWidth = 20;
        private double dayOfWeekMinDayWidth  = 16;
        private double monthMinDayWidth      = 2;
        private double weekMinDayWidth       = 8;

        private void validate() {
            validateThreshold("day-of-month-min-day-width", dayOfMonthMinDayWidth);
            validateThreshold("day-of-week-min-day-width", dayOfWeekMinDayWidth);
            validateThreshold("month-min-day-width", monthMinDayWidth);
            validateThreshold("week-min-day-width", weekMinDayWidth);
        }

        private static void validateThreshold(String name, double value) {
            if (!Double.isFinite(value) || value < 0)
                throw new IllegalArgumentException("kassandra.calendar-axes." + name + " must be finite and non-negative");
        }
    }

    @Data
    public static class Holidays {
        /**
         * Bound from {@code kassandra.holidays.look-ahead-months}.
         */
        private long lookAheadMonths = 24;
    }

    @Data
    public static class LmStudio {
        /**
         * Optional Bearer token for LM Studio authentication.
         * Leave empty to skip the Authorization header (LM Studio default has no auth).
         */
        private String  apiKey              = "";
        /**
         * Base URL of the LM Studio server (native API, not the OpenAI-compatible endpoint).
         */
        private String  apiUrl              = "http://localhost:1234";
        /**
         * Maximum context length (in tokens) to use when loading a model.
         * 0 means "use the model's default".
         */
        private int     contextLength       = 0;
        /**
         * Whether to enable Flash Attention when loading a model.
         */
        private boolean flashAttention      = true;
        /**
         * Whether to offload the KV cache to GPU memory when loading a model.
         */
        private boolean offloadKvCacheToGpu = true;
        /**
         * Timeout in seconds for API requests to LM Studio.
         */
        private int     timeoutSeconds      = 300;
    }

    @Data
    public static class UndoRedo {
        /**
         * Maximum number of operations displayed in the planning history panel.
         */
        private int historyLimit = 5;
    }

    /**
     * Supported Kassandra deployment modes.
     */
    public enum Mode {
        PRODUCTION,
        DEMO
    }
}
