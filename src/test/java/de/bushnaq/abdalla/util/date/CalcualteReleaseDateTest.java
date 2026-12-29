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

package de.bushnaq.abdalla.util.date;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.Version;
import de.bushnaq.abdalla.kassandra.dto.Worklog;
import de.bushnaq.abdalla.kassandra.service.insights.SprintDetailsUtil;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Tag("UnitTest")
public class CalcualteReleaseDateTest {
    static DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    //    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Test
    void releaseDelayCountsOnlyWorkingDaysAfterTheEnd() {
        LocalDateTime start = LocalDateTime.parse("2026-02-02T08:00");
        LocalDateTime end   = LocalDateTime.parse("2026-02-24T10:13:54");

        assertEquals(0.0, ReportUtil.calculateReleaseScheduleDelayFraction(start, end, end.minusDays(1)));
        assertEquals(0.0, ReportUtil.calculateReleaseScheduleDelayFraction(start, end, end.withHour(18)));
        assertEquals("0m", ReportUtil.calculateReleaseScheduleDelayString(start, end, end.withHour(18)));
        assertEquals(1.0 / 17, ReportUtil.calculateReleaseScheduleDelayFraction(start, end, end.plusDays(1)));
        assertEquals(DateUtil.createWorkDayDurationString(Duration.ofMinutes(ReportUtil.ONE_WORKING_DAY_MINUTES), false, true, false),
                ReportUtil.calculateReleaseScheduleDelayString(start, end, end.plusDays(1)));
        assertEquals(4.0 / 17, ReportUtil.calculateReleaseScheduleDelayFraction(start, end, end.plusDays(6)));
        assertEquals(19.0 / 17, ReportUtil.calculateReleaseScheduleDelayFraction(start, end, LocalDateTime.parse("2026-03-23T08:00")));
        assertNull(ReportUtil.calculateReleaseScheduleDelayFraction(start, end, null));
        assertNull(ReportUtil.calculateReleaseScheduleDelayString(start, end, null));
        assertNull(ReportUtil.calculateReleaseScheduleDelayFraction(end.plusDays(4), end.plusDays(5), end.plusDays(6)));
    }

    @Test
    void sprintDetailsUseActualOrForecastReleaseDate() {
        Sprint sprint = overviewSprint();
        sprint.setName("Berlin");
        sprint.setStart(LocalDateTime.parse("2026-02-02T08:00"));
        sprint.setEnd(LocalDateTime.parse("2026-02-24T10:13:54"));
        sprint.setWorked(Duration.ofHours(74));
        sprint.setRemaining(Duration.ZERO);
        sprint.setOriginalEstimation(Duration.ofHours(74));
        sprint.setReleaseDate(LocalDateTime.parse("2026-02-24T08:00"));

        var completed = SprintDetailsUtil.calculateSprintDetails(sprint, LocalDateTime.parse("2026-03-23T08:00"));
        assertEquals("NA", completed.extrapolatedScheduleDelay());
        assertEquals("0m", completed.currentScheduleDelay());
        assertEquals("GOOD", completed.releaseDateStatus());
        assertEquals("2026.02.24", completed.releaseDate());

        sprint.setReleaseDate(LocalDateTime.parse("2026-02-25T08:00"));
        var completedLate = SprintDetailsUtil.calculateSprintDetails(sprint, LocalDateTime.parse("2026-03-23T08:00"));
        assertEquals("NA", completedLate.extrapolatedScheduleDelay());
        assertEquals(DateUtil.createDurationString(Duration.ofMinutes(450), false, true, false), completedLate.currentScheduleDelay());
        assertEquals("2026.02.25", completedLate.releaseDate());

        sprint.setRemaining(Duration.ofHours(10));
        sprint.setReleaseDate(LocalDateTime.parse("2026-03-02T08:00"));
        var active = SprintDetailsUtil.calculateSprintDetails(sprint, LocalDateTime.parse("2026-02-20T08:00"));
        assertTrue(active.extrapolatedScheduleDelay().endsWith("(24%)"), active.extrapolatedScheduleDelay());
        assertEquals("CRITICAL", active.extrapolatedStatus());

        sprint.setReleaseDate(null);
        var unavailable = SprintDetailsUtil.calculateSprintDetails(sprint, LocalDateTime.parse("2026-02-20T08:00"));
        assertEquals("NA", unavailable.extrapolatedScheduleDelay());
    }

    @Test
    void effortDelayFractionHandlesProgressAndUnavailableInputs() {
        LocalDateTime start = LocalDateTime.parse("2026-03-02T08:00");
        LocalDateTime end = LocalDateTime.parse("2026-03-13T08:00");
        Duration day = Duration.ofHours(8);
        Duration estimated = day.multipliedBy(10);

        assertEquals(0.0, ReportUtil.calculateDelayFraction(start, start.minusDays(1), end, Duration.ZERO, estimated, false, null));
        assertEquals(0.3, ReportUtil.calculateDelayFraction(start, start.plusDays(4), end, day.multipliedBy(2), estimated, false, null), 0.00001);
        assertEquals(-0.3, ReportUtil.calculateDelayFraction(start, start.plusDays(4), end, day.multipliedBy(8), estimated, false, null), 0.00001);
        assertEquals(0.8, ReportUtil.calculateDelayFraction(start, end.plusWeeks(3), end, day.multipliedBy(2), estimated, false, null), 0.00001);
        assertEquals(0.0, ReportUtil.calculateDelayFraction(start, end.plusWeeks(3), end, estimated, estimated, false, null));
        assertEquals(-0.1, ReportUtil.calculateDelayFraction(start, start.plusDays(4), end, day.multipliedBy(11), estimated, false, null), 0.00001);
        assertNull(ReportUtil.calculateDelayFraction(start, start, end, Duration.ZERO, Duration.ZERO, false, null));
        assertNull(ReportUtil.calculateDelayFraction(start, start, end, Duration.ZERO, null, false, null));
        assertNull(ReportUtil.calculateDelayFraction(start, start, end, null, estimated, false, null));
        assertNull(ReportUtil.calculateDelayFraction(start, start, end, Duration.ZERO, Duration.ofSeconds(-1), false, null));
        assertNull(ReportUtil.calculateDelayFraction(start, start, end, Duration.ZERO, Duration.ofMillis(1), false, null));
        assertNull(ReportUtil.calculateDelayFraction(null, start, end, Duration.ZERO, estimated, false, null));
        assertNull(ReportUtil.calculateDelayFraction(start, null, end, Duration.ZERO, estimated, false, null));
        assertNull(ReportUtil.calculateDelayFraction(start, start, null, Duration.ZERO, estimated, false, null));
        assertNull(ReportUtil.calculateDelayFraction(end, start, start, Duration.ZERO, estimated, false, null));
        assertNull(ReportUtil.calculateDelayFraction(start.plusDays(5), start.plusDays(5), start.plusDays(6), Duration.ZERO, estimated, false, null));
        assertEquals(1.0, ReportUtil.calculateDelayFraction(start, start, start, Duration.ZERO, estimated, false, null));
        assertEquals(0.3, ReportUtil.calculateDelayFraction(start, end.plusWeeks(3), end, day.multipliedBy(2), estimated, true, start.plusDays(4)), 0.00001);
        assertNull(ReportUtil.calculateDelayFraction(start, end.plusWeeks(3), end, day.multipliedBy(2), estimated, true, null));
        assertNull(ReportUtil.calculateManDelay(start, end.plusWeeks(3), end, day.multipliedBy(2), estimated, true, null));
        assertEquals("NA", ReportUtil.calculateEffortDelayString(start, end.plusWeeks(3), end, day.multipliedBy(2), estimated, true, null));
    }

    @Test
    void completedScheduleDelayCountsOnlyLateWorkingDays() {
        LocalDateTime friday = LocalDateTime.parse("2026-03-06T09:00");
        Duration day = Duration.ofMinutes(450);

        assertNull(ReportUtil.calculateCompletedSprintScheduleDelay(friday, null));
        assertEquals(Duration.ZERO, ReportUtil.calculateCompletedSprintScheduleDelay(friday, friday.minusDays(1)));
        assertEquals(Duration.ZERO, ReportUtil.calculateCompletedSprintScheduleDelay(friday, friday.withHour(18)));
        assertEquals(Duration.ZERO, ReportUtil.calculateCompletedSprintScheduleDelay(friday, friday.plusDays(2)));
        assertEquals(day, ReportUtil.calculateCompletedSprintScheduleDelay(friday, friday.plusDays(3)));
        assertEquals(day.multipliedBy(6), ReportUtil.calculateCompletedSprintScheduleDelay(friday, friday.plusDays(10)));
    }

    @Test
    void overviewUsesActualDelayForClosedAndCompletedSprints() {
        Sprint sprint = overviewSprint();
        LocalDateTime now = LocalDateTime.parse("2026-03-23T08:00");
        Duration late = Duration.ofMinutes(19 * 450);
        String lateDisplay = DateUtil.createDurationString(late, false, true, false);

        sprint.setStatus(Status.CLOSED);
        sprint.setRemaining(Duration.ofHours(10));
        var closed = SprintDetailsUtil.calculateSprintDetails(sprint, now);
        assertEquals(lateDisplay, closed.currentScheduleDelay());
        assertEquals("NA", closed.extrapolatedScheduleDelay());
        assertEquals("Actual Sprint Release Date", closed.releaseDateLabel());
        assertEquals("CRITICAL", closed.scheduleStatus());
        assertEquals("CRITICAL", closed.releaseDateStatus());

        sprint.setStatus(Status.STARTED);
        sprint.setRemaining(Duration.ZERO);
        var completed = SprintDetailsUtil.calculateSprintDetails(sprint, now.plusYears(1));
        assertEquals(lateDisplay, completed.currentScheduleDelay());
        assertEquals("NA", completed.extrapolatedScheduleDelay());
        assertEquals("0m (0%)", completed.currentEffortDelay());

        sprint.setReleaseDate(sprint.getEnd().minusDays(1));
        assertEquals("0m", SprintDetailsUtil.calculateSprintDetails(sprint, now).currentScheduleDelay());
        sprint.setReleaseDate(sprint.getEnd());
        assertEquals("0m", SprintDetailsUtil.calculateSprintDetails(sprint, now).currentScheduleDelay());
        sprint.setReleaseDate(null);
        var missing = SprintDetailsUtil.calculateSprintDetails(sprint, now);
        assertEquals("NA", missing.currentScheduleDelay());
        assertEquals("NA", missing.extrapolatedScheduleDelay());
        assertEquals("NORMAL", missing.scheduleStatus());
    }

    @Test
    void overviewKeepsForecastsForOngoingSprints() {
        Sprint sprint = overviewSprint();
        sprint.setStatus(Status.STARTED);
        sprint.setRemaining(Duration.ofHours(10));
        LocalDateTime now = LocalDateTime.parse("2026-02-10T08:00");

        var details = SprintDetailsUtil.calculateSprintDetails(sprint, now);
        assertEquals("Extrapolated Sprint Release Date", details.releaseDateLabel());
        assertEquals(ReportUtil.calculateReleaseScheduleDelayString(sprint.getStart(), sprint.getEnd(), sprint.getReleaseDate())
                        + " (173%)", details.extrapolatedScheduleDelay());
        assertEquals(DateUtil.createDurationString(ReportUtil.calculateWorkDaysMillisecondsDelay(sprint.getStart(), now,
                sprint.getEnd(), sprint.getWorked(), sprint.getOriginalEstimation(), sprint.getWorked().plus(sprint.getRemaining()),
                sprint.getRemaining(), sprint.isClosed(), sprint.getReleaseDate()), false, true, false), details.currentScheduleDelay());

        sprint.setReleaseDate(null);
        assertEquals("NA", SprintDetailsUtil.calculateSprintDetails(sprint, now).extrapolatedScheduleDelay());
    }

    @Test
    void overviewShowsAccruedOverdueDaysSeparatelyFromForecast() {
        Sprint sprint = overviewSprint();
        sprint.setName("Budapest");
        sprint.setStatus(Status.STARTED);
        sprint.setStart(LocalDateTime.parse("2026-02-13T08:00"));
        sprint.setEnd(LocalDateTime.parse("2026-03-10T09:00"));
        sprint.setWorked(Duration.ofSeconds(889250));
        sprint.setRemaining(Duration.ofSeconds(64574));
        LocalDateTime now = LocalDateTime.parse("2026-03-23T08:00");

        var details = SprintDetailsUtil.calculateSprintDetails(sprint, now);
        String elapsed = DateUtil.createDurationString(Duration.ofMinutes(9 * 450), false, true, false);
        assertEquals(elapsed, details.currentScheduleDelay());
        assertEquals("CRITICAL", details.scheduleStatus());
    }

    @Test
    void forecastDelayIsUnavailableAfterCompletion() {
        LocalDateTime start = LocalDateTime.parse("2026-03-02T08:00");
        LocalDateTime end = LocalDateTime.parse("2026-03-06T08:00");
        LocalDateTime release = end.plusDays(3);
        Duration remaining = Duration.ofHours(1);

        assertEquals(0.2, ReportUtil.calculateExtrapolatedScheduleDelayFraction(start, end, release, remaining, false));
        assertEquals(DateUtil.createDurationString(Duration.ofMinutes(450), false, true, false),
                ReportUtil.calculateExtrapolatedScheduleDelayString(start, end, release, remaining, false));
        assertNull(ReportUtil.calculateExtrapolatedScheduleDelayFraction(start, end, release, Duration.ZERO, false));
        assertNull(ReportUtil.calculateExtrapolatedScheduleDelayString(start, end, release, Duration.ZERO, false));
        assertNull(ReportUtil.calculateExtrapolatedScheduleDelayFraction(start, end, release, remaining, true));
        assertNull(ReportUtil.calculateExtrapolatedScheduleDelayString(start, end, release, remaining, true));
        assertNull(ReportUtil.calculateExtrapolatedScheduleDelayFraction(start, end, null, remaining, false));
        assertNull(ReportUtil.calculateExtrapolatedScheduleDelayString(start, end, null, remaining, false));
    }

    @Test
    void recalculatingClosedSprintUsesLastWorklogEvenWithRemainingEffort() {
        Sprint sprint = overviewSprint();
        sprint.setStatus(Status.CLOSED);
        Task task = mock(Task.class);
        when(task.isImpactOnCost()).thenReturn(true);
        when(task.getTimeSpent()).thenReturn(Duration.ofHours(112));
        when(task.getMinEstimate()).thenReturn(Duration.ofHours(120));
        when(task.getRemainingEstimate()).thenReturn(Duration.ofHours(10));
        sprint.addTask(task);
        Worklog latest = new Worklog();
        latest.setStart(LocalDateTime.parse("2026-03-13T08:00"));
        Worklog earlier = new Worklog();
        earlier.setStart(LocalDateTime.parse("2026-03-06T08:00"));
        sprint.getWorklogs().add(latest);
        sprint.getWorklogs().add(earlier);
        LocalDateTime now = LocalDateTime.parse("2026-03-23T08:00");

        sprint.recalculate(now);
        assertEquals(latest.getStart(), sprint.getReleaseDate());
        sprint.recalculate(now.plusWeeks(3));
        assertEquals(latest.getStart(), sprint.getReleaseDate());

        sprint.getWorklogs().clear();
        sprint.recalculate(now);
        assertNull(sprint.getReleaseDate());
        sprint.setStatus(Status.STARTED);
        sprint.recalculate(now);
        assertNull(sprint.getReleaseDate());
        assertNotNull(sprint.getForecastProblem(), "the open task has no person");
    }

    @Test
    void overviewShowsUnavailableEffortDelayForZeroEstimate() {
        Sprint sprint = overviewSprint();
        sprint.setWorked(Duration.ZERO);
        sprint.setRemaining(Duration.ZERO);
        var details = SprintDetailsUtil.calculateSprintDetails(sprint, sprint.getEnd());
        assertEquals("NA", details.currentEffortDelay());
        assertEquals("NORMAL", details.status());
    }

    private Sprint overviewSprint() {
        Sprint sprint = new Sprint();
        sprint.setName("Berlin");
        sprint.setStart(LocalDateTime.parse("2026-02-02T08:00"));
        sprint.setEnd(LocalDateTime.parse("2026-02-16T09:00"));
        sprint.setReleaseDate(LocalDateTime.parse("2026-03-13T08:00"));
        sprint.setWorked(Duration.ofMinutes(112 * 60 + 3));
        sprint.setRemaining(Duration.ZERO);
        sprint.setOriginalEstimation(sprint.getWorked());
        Feature feature = new Feature();
        feature.setName("Feature");
        Version version = new Version();
        version.setName("Version");
        feature.setVersion(version);
        sprint.setFeature(feature);
        return sprint;
    }

}
