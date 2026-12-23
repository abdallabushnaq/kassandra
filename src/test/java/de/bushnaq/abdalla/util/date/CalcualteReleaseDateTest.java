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
import de.bushnaq.abdalla.kassandra.service.insights.QualityBoardUtil;
import de.bushnaq.abdalla.kassandra.ui.view.SprintStatistics;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Tag("UnitTest")
public class CalcualteReleaseDateTest {
    static DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    //    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Test
    public void bigDelayTest() {
        LocalDateTime start = LocalDateTime.parse("2018-03-12 08:00", formatter);
        LocalDateTime now   = LocalDateTime.parse("2018-03-16 08:00", formatter);
        //        Calendar start = new GregorianCalendar(2018, Calendar.MARCH, 12, 8, 0);
        //        Calendar now = new GregorianCalendar(2018, Calendar.MARCH, 16, 8, 0);
        //100% efficency
        Duration      worked         = Duration.ofMinutes(2 * ReportUtil.ONE_WORKING_DAY_MINUTES);
        Duration      remaining      = Duration.ofMinutes(8 * ReportUtil.ONE_WORKING_DAY_MINUTES);
        LocalDateTime release        = ReportUtil.calculateReleaseDate(start, now, worked, worked.plus(remaining));
        LocalDateTime expectedResult = LocalDateTime.parse("2018-04-13 08:00", formatter);
        //        Calendar expectedResult = new GregorianCalendar(2018, Calendar.APRIL, 13, 8, 0);
        assertEquals(expectedResult.format(formatter), release.format(formatter));
    }

    @Test
    public void ct2Test() {
        //start=2018.Aug.28 11:17 now=2018.Sep.14 08:39 end=2018.Okt.08 18:00 worked=01w 02d 05h 39m remaining=03w 01d 02h 31m
        LocalDateTime start = LocalDateTime.parse("2018-08-28 11:17", formatter);
        LocalDateTime now   = LocalDateTime.parse("2018-09-13 08:39", formatter);
        //        Calendar start = new GregorianCalendar(2018, Calendar.AUGUST, 28, 11, 17);
        //        Calendar now = new GregorianCalendar(2018, Calendar.SEPTEMBER, 13, 8, 39);
        Duration worked    = Duration.ofMinutes(7 * ReportUtil.ONE_WORKING_DAY_MINUTES + 5).plusHours(5).plusMinutes(39);
        Duration remaining = Duration.ofMinutes(16 * ReportUtil.ONE_WORKING_DAY_MINUTES).plusHours(2).plusMinutes(31);

        //        Long worked = new Long(7 * Util.ONE_WORKING_DAY_MILLIS + (5 * 60 + 39) * 60 * 1000);
        //        long remaining = 16 * Util.ONE_WORKING_DAY_MILLIS + (2 * 60 + 31) * 60 * 1000;
        LocalDateTime release = ReportUtil.calculateReleaseDate(start, now, worked, worked.plus(remaining));
        //        logger.trace(String.format("release=%s", DateUtil.createDateString(release, dateUtil.sdfymdhm)));
        LocalDateTime expectedResult = LocalDateTime.parse("2018-10-23 11:17", formatter);
        //        Calendar expectedResult = new GregorianCalendar(2018, Calendar.OCTOBER, 23, 11, 17);
        assertEquals(expectedResult.format(formatter), release.format(formatter));
    }

    @Test
    public void midwayFinishedTest() {
        LocalDateTime start = LocalDateTime.parse("2018-03-12 08:00", formatter);
        LocalDateTime now   = LocalDateTime.parse("2018-03-16 08:00", formatter);
        //        Calendar start = new GregorianCalendar(2018, Calendar.MARCH, 12, 8, 0);
        //        Calendar now = new GregorianCalendar(2018, Calendar.MARCH, 16, 8, 0);
        //100% efficency
        Duration worked    = Duration.ofMinutes(10 * ReportUtil.ONE_WORKING_DAY_MINUTES + 5);
        Duration remaining = Duration.ofMinutes(0L);
        //        Long worked = new Long(10 * Util.ONE_WORKING_DAY_MILLIS);
        //        long remaining = 0 * Util.ONE_WORKING_DAY_MILLIS;
        LocalDateTime release        = ReportUtil.calculateReleaseDate(start, now, worked, worked.plus(remaining));
        LocalDateTime expectedResult = LocalDateTime.parse("2018-03-16 08:00", formatter);
        //        Calendar expectedResult = new GregorianCalendar(2018, Calendar.MARCH, 16, 8, 0);
        assertEquals(expectedResult.format(formatter), release.format(formatter));
    }

    @Test
    public void noDelayTest() {
        LocalDateTime start = LocalDateTime.parse("2018-03-12 08:00", formatter);
        LocalDateTime now   = LocalDateTime.parse("2018-03-16 08:00", formatter);
        //        Calendar start = new GregorianCalendar(2018, Calendar.MARCH, 12, 8, 0);
        //        Calendar now = new GregorianCalendar(2018, Calendar.MARCH, 16, 8, 0);
        //100% efficency
        Duration worked    = Duration.ofMinutes(5 * ReportUtil.ONE_WORKING_DAY_MINUTES + 5);
        Duration remaining = Duration.ofMinutes(5 * ReportUtil.ONE_WORKING_DAY_MINUTES);
        //        Long worked = new Long(5 * Util.ONE_WORKING_DAY_MILLIS);
        //        long remaining = 5 * Util.ONE_WORKING_DAY_MILLIS;
        LocalDateTime release        = ReportUtil.calculateReleaseDate(start, now, worked, worked.plus(remaining));
        LocalDateTime expectedResult = LocalDateTime.parse("2018-03-23 08:00", formatter);
        //        Calendar expectedResult = new GregorianCalendar(2018, Calendar.MARCH, 23, 8, 0);
        assertEquals(expectedResult.format(formatter), release.format(formatter));
    }

    @Test
    public void smallDelayTest() {
        LocalDateTime start = LocalDateTime.parse("2018-03-12 08:00", formatter);
        LocalDateTime now   = LocalDateTime.parse("2018-03-16 08:00", formatter);
        //        Calendar start = new GregorianCalendar(2018, Calendar.MARCH, 12, 8, 0);
        //        Calendar now = new GregorianCalendar(2018, Calendar.MARCH, 16, 8, 0);
        //100% efficency
        Duration worked    = Duration.ofMinutes(4 * ReportUtil.ONE_WORKING_DAY_MINUTES + 5);
        Duration remaining = Duration.ofMinutes(6 * ReportUtil.ONE_WORKING_DAY_MINUTES);
        //        Long worked = new Long(4 * Util.ONE_WORKING_DAY_MILLIS);
        //        long remaining = 6 * Util.ONE_WORKING_DAY_MILLIS;
        LocalDateTime release        = ReportUtil.calculateReleaseDate(start, now, worked, worked.plus(remaining));
        LocalDateTime expectedResult = LocalDateTime.parse("2018-03-28 08:00", formatter);
        //        Calendar expectedResult = new GregorianCalendar(2018, Calendar.MARCH, 28, 8, 0);
        assertEquals(expectedResult.format(formatter), release.format(formatter));
    }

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
    void forecastDelayUsesTheSameWorkingDayCalculation() {
        LocalDateTime start     = LocalDateTime.parse("2018-03-12T08:00");
        LocalDateTime now       = LocalDateTime.parse("2018-03-16T08:00");
        LocalDateTime end       = LocalDateTime.parse("2018-03-23T08:00");
        Duration      worked    = Duration.ofMinutes(5 * ReportUtil.ONE_WORKING_DAY_MINUTES + 5);
        Duration      estimated = worked.plus(Duration.ofMinutes(5 * ReportUtil.ONE_WORKING_DAY_MINUTES));

        assertEquals(0.0, ReportUtil.calculateExtrapolatedScheduleDelayFraction(start, now, end, worked, estimated));
        assertEquals("0m", ReportUtil.calculateExtrapolatedScheduleDelayString(start, now, end, worked, estimated));
        assertNull(ReportUtil.calculateExtrapolatedScheduleDelayFraction(start, now, end, Duration.ZERO, estimated));
        assertNull(ReportUtil.calculateExtrapolatedScheduleDelayString(start, now, end, Duration.ZERO, estimated));
    }

    @Test
    void sprintStatisticsUseActualOrForecastReleaseDate() {
        Sprint sprint = new Sprint();
        sprint.setName("Berlin");
        sprint.setStart(LocalDateTime.parse("2026-02-02T08:00"));
        sprint.setEnd(LocalDateTime.parse("2026-02-24T10:13:54"));
        sprint.setWorked(Duration.ofHours(74));
        sprint.setRemaining(Duration.ZERO);
        sprint.setOriginalEstimation(Duration.ofHours(74));
        sprint.setReleaseDate(LocalDateTime.parse("2026-02-24T08:00"));

        SprintStatistics completed = new SprintStatistics(sprint, LocalDateTime.parse("2026-03-23T08:00"));
        assertEquals("NA", completed.getExtrapolatedScheduleDelayDisplay());
        assertEquals("0m", completed.getCurrentScheduleDelay());
        assertEquals("GOOD", completed.getReleaseDateStatus());
        assertEquals("2026.02.24", completed.getExtrapolatedReleaseDate());

        sprint.setReleaseDate(LocalDateTime.parse("2026-02-25T08:00"));
        SprintStatistics completedLate = new SprintStatistics(sprint, LocalDateTime.parse("2026-03-23T08:00"));
        assertNull(completedLate.getExtrapolatedDelayFraction());
        assertEquals(DateUtil.createDurationString(Duration.ofMinutes(450), false, true, false), completedLate.getCurrentScheduleDelay());
        assertEquals("2026.02.25", completedLate.getExtrapolatedReleaseDate());

        sprint.setRemaining(Duration.ofHours(10));
        sprint.setReleaseDate(LocalDateTime.parse("2026-03-02T08:00"));
        SprintStatistics active = new SprintStatistics(sprint, LocalDateTime.parse("2026-02-20T08:00"));
        assertEquals(4.0 / 17, active.getExtrapolatedDelayFraction());
        assertEquals("CRITICAL", active.getExtrapolatedStatus());

        sprint.setReleaseDate(null);
        SprintStatistics unavailable = new SprintStatistics(sprint, LocalDateTime.parse("2026-02-20T08:00"));
        assertEquals("NA", unavailable.getExtrapolatedScheduleDelayDisplay());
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
    void qualityBoardUsesActualDelayForClosedAndCompletedSprints() {
        Sprint sprint = qualityBoardSprint();
        LocalDateTime now = LocalDateTime.parse("2026-03-23T08:00");
        Duration late = Duration.ofMinutes(19 * 450);
        String lateDisplay = DateUtil.createDurationString(late, false, true, false);

        sprint.setStatus(Status.CLOSED);
        sprint.setRemaining(Duration.ofHours(10));
        var closed = QualityBoardUtil.calculateSprintDetails(sprint, now);
        var closedStatistics = new SprintStatistics(sprint, now);
        assertEquals(lateDisplay, closed.currentScheduleDelay());
        assertEquals(lateDisplay, closedStatistics.getCurrentScheduleDelay());
        assertEquals("NA", closed.extrapolatedScheduleDelay());
        assertEquals("NA", closedStatistics.getExtrapolatedScheduleDelayDisplay());
        assertEquals("Actual Sprint Release Date", closed.releaseDateLabel());
        assertEquals("CRITICAL", closed.scheduleStatus());
        assertEquals("CRITICAL", closed.releaseDateStatus());
        assertEquals("CRITICAL", closedStatistics.getReleaseDateStatus());

        sprint.setStatus(Status.STARTED);
        sprint.setRemaining(Duration.ZERO);
        var completed = QualityBoardUtil.calculateSprintDetails(sprint, now.plusYears(1));
        assertEquals(lateDisplay, completed.currentScheduleDelay());
        assertEquals("NA", completed.extrapolatedScheduleDelay());
        assertEquals("0m (0%)", completed.currentEffortDelay());

        sprint.setReleaseDate(sprint.getEnd().minusDays(1));
        assertEquals("0m", QualityBoardUtil.calculateSprintDetails(sprint, now).currentScheduleDelay());
        sprint.setReleaseDate(sprint.getEnd());
        assertEquals("0m", QualityBoardUtil.calculateSprintDetails(sprint, now).currentScheduleDelay());
        sprint.setReleaseDate(null);
        var missing = QualityBoardUtil.calculateSprintDetails(sprint, now);
        assertEquals("NA", missing.currentScheduleDelay());
        assertEquals("NA", missing.extrapolatedScheduleDelay());
        assertEquals("NORMAL", missing.scheduleStatus());
        assertEquals("NA", new SprintStatistics(sprint, now).getCurrentScheduleDelay());
    }

    @Test
    void qualityBoardKeepsForecastsForOngoingSprints() {
        Sprint sprint = qualityBoardSprint();
        sprint.setStatus(Status.STARTED);
        sprint.setRemaining(Duration.ofHours(10));
        LocalDateTime now = LocalDateTime.parse("2026-02-10T08:00");

        var details = QualityBoardUtil.calculateSprintDetails(sprint, now);
        var statistics = new SprintStatistics(sprint, now);
        assertEquals("Extrapolated Sprint Release Date", details.releaseDateLabel());
        assertEquals(ReportUtil.calculateReleaseScheduleDelayString(sprint.getStart(), sprint.getEnd(), sprint.getReleaseDate())
                        + " (173%)", details.extrapolatedScheduleDelay());
        assertEquals(details.extrapolatedScheduleDelay(), statistics.getExtrapolatedScheduleDelayDisplay());
        assertEquals(DateUtil.createDurationString(ReportUtil.calculateWorkDaysMillisecondsDelay(sprint.getStart(), now,
                sprint.getEnd(), sprint.getWorked(), sprint.getOriginalEstimation(), sprint.getWorked().plus(sprint.getRemaining()),
                sprint.getRemaining(), sprint.isClosed(), sprint.getReleaseDate()), false, true, false), details.currentScheduleDelay());

        sprint.setReleaseDate(null);
        assertEquals("NA", QualityBoardUtil.calculateSprintDetails(sprint, now).extrapolatedScheduleDelay());
        assertEquals("NA", new SprintStatistics(sprint, now).getExtrapolatedScheduleDelayDisplay());
    }

    @Test
    void qualityBoardShowsAccruedOverdueDaysSeparatelyFromForecast() {
        Sprint sprint = qualityBoardSprint();
        sprint.setName("Budapest");
        sprint.setStatus(Status.STARTED);
        sprint.setStart(LocalDateTime.parse("2026-02-13T08:00"));
        sprint.setEnd(LocalDateTime.parse("2026-03-10T09:00"));
        sprint.setWorked(Duration.ofSeconds(889250));
        sprint.setRemaining(Duration.ofSeconds(64574));
        LocalDateTime now = LocalDateTime.parse("2026-03-23T08:00");

        var details = QualityBoardUtil.calculateSprintDetails(sprint, now);
        var statistics = new SprintStatistics(sprint, now);
        String elapsed = DateUtil.createDurationString(Duration.ofMinutes(9 * 450), false, true, false);
        assertEquals(elapsed, details.currentScheduleDelay());
        assertEquals(elapsed, statistics.getCurrentScheduleDelay());
        assertEquals("CRITICAL", details.scheduleStatus());
        assertEquals(details.scheduleStatus(), statistics.getCurrentScheduleStatus());
        assertEquals(details.extrapolatedScheduleDelay(), statistics.getExtrapolatedScheduleDelayDisplay());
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
        Sprint sprint = qualityBoardSprint();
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
        assertNotNull(sprint.getReleaseDate());
    }

    @Test
    void qualityBoardShowsUnavailableEffortDelayForZeroEstimate() {
        Sprint sprint = qualityBoardSprint();
        sprint.setWorked(Duration.ZERO);
        sprint.setRemaining(Duration.ZERO);
        var details = QualityBoardUtil.calculateSprintDetails(sprint, sprint.getEnd());
        var statistics = new SprintStatistics(sprint, sprint.getEnd());
        assertEquals("NA", details.currentEffortDelay());
        assertEquals("NORMAL", details.status());
        assertEquals("NA", statistics.getCurrentEffortDelayDisplay());
        assertEquals("NORMAL", statistics.getStatus());
    }

    private Sprint qualityBoardSprint() {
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
