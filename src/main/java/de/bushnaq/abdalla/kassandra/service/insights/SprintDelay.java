/*
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0
 */

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.report.dao.BurnDownGuide;
import de.bushnaq.abdalla.util.date.DateUtil;
import de.bushnaq.abdalla.util.date.ReportUtil;
import lombok.extern.slf4j.Slf4j;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * How far a sprint is behind its plan.
 *
 * <p>The plan is the lower guardrail of the burndown chart, see {@link SprintPlan}. A day of the plan counts when its
 * working time is over. A sprint without planned tasks is compared with a straight line from its start to its end.
 *
 * @param effort           work left minus the work that the plan has left; negative if the sprint is ahead. For a closed
 *                         sprint on the day of its release. {@code null} if it cannot be calculated
 * @param effortFraction   {@code effort} as a fraction of the estimated work, or {@code null}
 * @param schedule         working time since the plan had the same work left; negative if the sprint is ahead. For a closed
 *                         or finished sprint the time between the planned end and the release. {@code null} if it cannot
 *                         be calculated
 * @param scheduleFraction {@code schedule} as a fraction of the working days of the sprint, or {@code null}
 * @param expectedProgress part of the estimated work that should be done, from 0 to 1
 * @param bufferUsed       used part of the delivery buffer: 0 on the lower guardrail, 1 on the upper one, more above it.
 *                         {@code null} if the sprint is finished or has no buffer
 * @param planReached      moment on which the plan had the same work left, or {@code null}
 */
@Slf4j
public record SprintDelay(Duration effort, Double effortFraction, Duration schedule, Double scheduleFraction,
                          double expectedProgress, Double bufferUsed, LocalDateTime planReached) {
    private static final LocalTime DAY_END             = LocalTime.of(16, 30);
    private static final Duration  ROUNDING            = Duration.ofMinutes(1);
    private static final long      WORKING_DAY_SECONDS = 450 * 60;

    /**
     * Compares the sprint with its plan.
     *
     * @param sprint sprint with its tasks, users and calculated times
     * @param now    current time
     * @return the delay
     */
    public static SprintDelay of(Sprint sprint, LocalDateTime now) {
        SprintPlan plan = null;
        try {
            plan = SprintPlan.of(sprint, now);
        } catch (Exception e) {
            log.warn("Cannot plan sprint {}. Its delay is measured with a straight line.", sprint.getName(), e);
        }
        return plan == null || sprint.getWorked() == null || sprint.getRemaining() == null
                ? withoutPlan(sprint, now) : withPlan(sprint, now, plan);
    }

    private static SprintDelay withPlan(Sprint sprint, LocalDateTime now, SprintPlan plan) {
        Duration      remaining = sprint.getRemaining();
        Duration      estimate  = sprint.getWorked().plus(remaining);
        LocalDateTime release   = sprint.getReleaseDate();
        boolean       finished  = sprint.isClosed() || remaining.isZero();
        // The release is the start of the last work, so its whole day counts.
        LocalDate compared = !finished ? (now.toLocalTime().isBefore(DAY_END) ? now.toLocalDate() : now.toLocalDate().plusDays(1))
                : release == null ? null : release.toLocalDate().plusDays(1);

        int      day              = compared == null ? 0 : DateUtil.calculateDays(plan.firstDay(), compared);
        Duration expected         = compared == null ? null : workLeft(plan.lower(), day);
        // Dates and estimates are rounded, so less than a minute is no delay.
        if (expected != null && remaining.minus(expected).abs().compareTo(ROUNDING) < 0) {
            expected = remaining;
        }
        Duration effort           = expected == null ? null : remaining.isZero() ? Duration.ZERO : remaining.minus(expected);
        Double   effortFraction   = effort == null || estimate.isZero() ? null : (double) effort.toSeconds() / estimate.toSeconds();
        double   expectedProgress = expected == null || estimate.isZero() ? 0
                : Math.clamp(1 - (double) expected.toSeconds() / estimate.toSeconds(), 0, 1);

        Duration      schedule    = null;
        Double        bufferUsed  = null;
        LocalDateTime planReached = null;
        if (finished) {
            schedule = ReportUtil.calculateCompletedSprintScheduleDelay(sprint.getEnd(), release);
        } else {
            double reached = findDay(plan, remaining, expected, day);
            planReached = plan.firstDay().atStartOfDay().plusSeconds(Math.round(reached * 24 * 60 * 60));
            if (day > 0) {
                double days = reached <= day ? workingDays(plan, reached, day) : -workingDays(plan, day, reached);
                schedule = Duration.ofMinutes(Math.round(days * WORKING_DAY_SECONDS / 60));
            }
            Duration buffer = plan.upper().get(0).minus(plan.lower().get(0));
            if (buffer.isPositive()) {
                // Days of the buffer that have passed are used too, so 100% is always on the upper guardrail.
                Duration left = workLeft(plan.upper(), day).minus(remaining);
                bufferUsed = Math.max(0, 1 - (double) left.toSeconds() / buffer.toSeconds());
            }
        }
        int    plannedDays      = DateUtil.calculateWorkingDaysIncluding(sprint.getStart().toLocalDate(), sprint.getEnd().toLocalDate());
        Double scheduleFraction = schedule == null || plannedDays == 0 ? null
                : (double) schedule.toSeconds() / (plannedDays * WORKING_DAY_SECONDS);
        return new SprintDelay(effort, effortFraction, schedule, scheduleFraction, expectedProgress, bufferUsed, planReached);
    }

    private static SprintDelay withoutPlan(Sprint sprint, LocalDateTime now) {
        Duration estimate = DateUtil.add(sprint.getWorked(), sprint.getRemaining());
        Double effortFraction = ReportUtil.calculateDelayFraction(sprint.getStart(), now, sprint.getEnd(), sprint.getWorked(),
                estimate, sprint.isClosed(), sprint.getReleaseDate());
        return new SprintDelay(
                ReportUtil.calculateManDelay(sprint.getStart(), now, sprint.getEnd(), sprint.getWorked(), estimate,
                        sprint.isClosed(), sprint.getReleaseDate()),
                effortFraction,
                ReportUtil.calculateWorkDaysMillisecondsDelay(sprint.getStart(), now, sprint.getEnd(), sprint.getWorked(),
                        sprint.getOriginalEstimation(), estimate, sprint.getRemaining(), sprint.isClosed(), sprint.getReleaseDate()),
                ReportUtil.calculateCurrentScheduleDelayFraction(sprint.getStart(), now, sprint.getEnd(), sprint.getWorked(),
                        sprint.getOriginalEstimation(), estimate, sprint.getRemaining(), sprint.isClosed(), sprint.getReleaseDate()),
                ReportUtil.calculateExpectedProgress(sprint.getStart(), now, sprint.getEnd(), sprint.getWorked(),
                        sprint.getOriginalEstimation(), estimate, sprint.getRemaining()),
                null, null);
    }

    /** Work that a guardrail has left at the start of a day. */
    private static Duration workLeft(BurnDownGuide guide, int day) {
        return guide.get(Math.clamp(day, 0, guide.getSize() - 1));
    }

    /**
     * Finds the day on which the plan had the {@code remaining} work left. {@code planned} is what it has left today. On days without planned work the plan has the same work
     * left several times. Then the moment next to {@code today} is taken.
     *
     * @return days since the first day of the plan, with the part of the day
     */
    private static double findDay(SprintPlan plan, Duration remaining, Duration planned, int today) {
        if (remaining.equals(planned)) {
            return today;
        }
        int last = plan.lower().getSize() - 1;
        if (remaining.compareTo(planned) > 0) {
            // Behind the plan. More work than in the whole plan counts from its first working day.
            Duration work = remaining.compareTo(plan.lower().get(0)) > 0 ? plan.lower().get(0) : remaining;
            int      day  = last;
            while (plan.lower().get(day).compareTo(work) < 0) {
                day--;
            }
            return day + part(plan, day, work);
        }
        int day = 0;
        while (plan.lower().get(day).compareTo(remaining) > 0) {
            day++;
        }
        return day - 1 + part(plan, day - 1, remaining);
    }

    /** Part of the work of a day that has to be done until the given work is left. */
    private static double part(SprintPlan plan, int day, Duration work) {
        Duration atStart = workLeft(plan.lower(), day);
        Duration ofDay   = atStart.minus(workLeft(plan.lower(), day + 1));
        return ofDay.isZero() ? 0 : (double) atStart.minus(work).toSeconds() / ofDay.toSeconds();
    }

    /** Counts the days from Monday to Friday between two moments of the plan. */
    private static double workingDays(SprintPlan plan, double from, double to) {
        double days = 0;
        for (int day = (int) Math.floor(from); day < to; day++) {
            DayOfWeek weekday = plan.firstDay().plusDays(day).getDayOfWeek();
            if (weekday != DayOfWeek.SATURDAY && weekday != DayOfWeek.SUNDAY) {
                days += Math.min(to, day + 1) - Math.max(from, day);
            }
        }
        return days;
    }
}
