/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.ui.HtmlColor;
import de.bushnaq.abdalla.util.date.DateUtil;
import de.bushnaq.abdalla.util.date.ReportUtil;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Calculates the values and status colors displayed in the Quality Board sprint details layout.
 */
public final class QualityBoardUtil {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy.MM.dd");

    private QualityBoardUtil() {
    }

    /**
     * Calculates the Quality Board sprint details for the supplied reporting timestamp.
     *
     * @param sprint sprint whose details should be calculated
     * @param now    timestamp used for current progress and delay calculations
     * @return formatted sprint details and the status colors used by the layout
     */
    public static SprintDetails calculateSprintDetails(Sprint sprint, LocalDateTime now) {
        Duration estimation                      = DateUtil.add(sprint.getWorked(), sprint.getRemaining());
        Double   delayFraction                   = ReportUtil.calculateDelayFraction(sprint.getStart(), now, sprint.getEnd(), sprint.getWorked(), estimation, sprint.isClosed(), sprint.getReleaseDate());
        String   manDelayString                  = ReportUtil.calculateEffortDelayString(sprint.getStart(), now, sprint.getEnd(), sprint.getWorked(), estimation, sprint.isClosed(), sprint.getReleaseDate());
        String   status                          = HtmlColor.calculateStatusColor(delayFraction);
        boolean  actualRelease                   = sprint.isClosed() || (sprint.getRemaining() != null && sprint.getRemaining().isZero());
        Double   extrapolatedDelayFraction       = ReportUtil.calculateExtrapolatedScheduleDelayFraction(sprint.getStart(), sprint.getEnd(), sprint.getReleaseDate(), sprint.getRemaining(), sprint.isClosed());
        String   extrapolatedStatus              = HtmlColor.calculateStatusColor(extrapolatedDelayFraction);
        String   extrapolatedScheduleDelayString = ReportUtil.calculateExtrapolatedScheduleDelayString(sprint.getStart(), sprint.getEnd(), sprint.getReleaseDate(), sprint.getRemaining(), sprint.isClosed());
        String   scheduleStatus                  = HtmlColor.calculateStatusColor(ReportUtil.calculateCurrentScheduleDelayFraction(sprint.getStart(), now, sprint.getEnd(), sprint.getWorked(), sprint.getOriginalEstimation(), estimation, sprint.getRemaining(), sprint.isClosed(), sprint.getReleaseDate()));
        Duration scheduleDelay                   = ReportUtil.calculateWorkDaysMillisecondsDelay(sprint.getStart(), now, sprint.getEnd(), sprint.getWorked(), sprint.getOriginalEstimation(), estimation, sprint.getRemaining(), sprint.isClosed(), sprint.getReleaseDate());

        return new SprintDetails(sprint.getName(), DateUtil.createDateString(sprint.getStart(), DATE_FORMAT),
                String.valueOf(DateUtil.calculateWorkingDaysIncluding(sprint.getStart().toLocalDate(), sprint.getEnd().toLocalDate())),
                String.valueOf(DateUtil.calculateWorkingDaysIncluding(now, sprint.getEnd())),
                delayFraction == null ? "NA" : String.format("%s (%.0f%%)", manDelayString, 100 * delayFraction),
                DateUtil.createDurationString(sprint.getWorked(), false, true, false), sprint.getFeature().getName(),
                DateUtil.createDateString(sprint.getEnd(), DATE_FORMAT),
                String.format("%.0f%%", 100 * ReportUtil.calculateExpectedProgress(sprint.getStart(), now, sprint.getEnd(),
                        sprint.getWorked(), sprint.getOriginalEstimation(), estimation, sprint.getRemaining())),
                String.format("%.0f%%", 100 * ReportUtil.calculateProgress(sprint.getWorked(), estimation)),
                DateUtil.createDurationString(scheduleDelay, false, true, false),
                DateUtil.createWorkDayDurationString(DateUtil.add(sprint.getWorked(), sprint.getRemaining()), false, true, false),
                sprint.getFeature().getVersion().getName(),
                actualRelease ? "Actual Sprint Release Date" : "Extrapolated Sprint Release Date",
                DateUtil.createDateString(sprint.getReleaseDate(), DATE_FORMAT),
                ReportUtil.createPersonDayEfficiencyString(ReportUtil.calculateOptimalEfficiency(sprint.getStart(),
                        sprint.getEnd(), DateUtil.add(sprint.getWorked(), sprint.getRemaining()))),
                ReportUtil.createPersonDayEfficiencyString(ReportUtil.calculateEfficiency(sprint.getStart(), now,
                        sprint.getEnd(), sprint.getWorked(), sprint.getRemaining(), sprint.isClosed(), sprint.getReleaseDate())),
                extrapolatedDelayFraction == null ? "NA"
                        : String.format("%s (%.0f%%)", extrapolatedScheduleDelayString, 100 * extrapolatedDelayFraction),
                DateUtil.createDurationString(sprint.getRemaining(), false, true, false), status, extrapolatedStatus,
                actualRelease ? scheduleStatus : extrapolatedStatus, scheduleStatus);
    }

    /**
     * Formatted field values and display colors for one Quality Board sprint details layout.
     *
     * @param sprintName                sprint name
     * @param sprintStartDate           formatted sprint start date
     * @param totalWorkDays             total planned working days
     * @param remainingWorkDays         working days remaining from the reporting timestamp
     * @param currentEffortDelay        current effort-delay value and percentage
     * @param effortSpent               formatted completed effort
     * @param featureName               feature name
     * @param sprintEndDate             formatted sprint end date
     * @param expectedProgress          expected progress percentage
     * @param progress                  actual progress percentage
     * @param currentScheduleDelay      current schedule-delay value
     * @param effortEstimate            formatted total effort estimate
     * @param versionName               version name
     * @param releaseDateLabel          actual or extrapolated release-date label
     * @param releaseDate               formatted sprint release date
     * @param optimalEfficiency         optimal efficiency value
     * @param efficiency                current efficiency value
     * @param extrapolatedScheduleDelay extrapolated schedule-delay value and percentage
     * @param remainingEffortEstimate   formatted remaining effort estimate
     * @param status                    status color for current sprint metrics
     * @param extrapolatedStatus        status color for extrapolated metrics
     * @param releaseDateStatus         status color for the release-date value
     * @param scheduleStatus            status color for the current schedule delay
     */
    public record SprintDetails(String sprintName, String sprintStartDate, String totalWorkDays,
                                String remainingWorkDays,
                                String currentEffortDelay, String effortSpent, String featureName, String sprintEndDate,
                                String expectedProgress, String progress, String currentScheduleDelay,
                                String effortEstimate,
                                String versionName, String releaseDateLabel, String releaseDate,
                                String optimalEfficiency,
                                String efficiency, String extrapolatedScheduleDelay, String remainingEffortEstimate,
                                String status, String extrapolatedStatus, String releaseDateStatus, String scheduleStatus) {
    }
}
