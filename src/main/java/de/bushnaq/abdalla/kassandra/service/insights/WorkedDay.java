/*
 *
 * Copyright (C) 2026-2026 Abdalla Bushnaq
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

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.dto.*;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * The work of one person on one day.
 *
 * @param day      the day
 * @param worked   the logged work
 * @param expected a full day of this person, zero on a free day
 * @param missing  {@code true} if nothing was logged on a past working day
 */
public record WorkedDay(LocalDate day, Duration worked, Duration expected, boolean missing) {
    /** The number of days before today that are searched for working days. */
    public static final  int LOOK_BACK_DAYS = 14;
    private static final int PAST_DAYS      = 5;

    /**
     * Collects today and the last working days. A free day only counts if work was logged on it.
     *
     * @param person   the person with a calendar
     * @param worklogs work logs of this person
     * @param now      current time
     * @return today first, then up to five days before it
     */
    public static List<WorkedDay> of(User person, List<Worklog> worklogs, LocalDateTime now) {
        LocalDate       today = now.toLocalDate();
        List<WorkedDay> days  = new ArrayList<>();
        days.add(create(person, worklogs, today, today));
        for (int i = 1; i <= LOOK_BACK_DAYS && days.size() <= PAST_DAYS; i++) {
            WorkedDay day = create(person, worklogs, today.minusDays(i), today);
            if (!day.expected().isZero() || !day.worked().isZero()) {
                days.add(day);
            }
        }
        return days;
    }

    private static WorkedDay create(User person, List<Worklog> worklogs, LocalDate day, LocalDate today) {
        Duration worked = worklogs.stream().filter(worklog -> worklog.getStart() != null && worklog.getStart().toLocalDate().equals(day))
                .map(Worklog::getTimeSpent).filter(Objects::nonNull).reduce(Duration.ZERO, Duration::plus);
        boolean employed = (person.getFirstWorkingDay() == null || !day.isBefore(person.getFirstWorkingDay()))
                && (person.getLastWorkingDay() == null || !day.isAfter(person.getLastWorkingDay()));
        Duration expected = employed && person.getCalendar().isWorkingDate(day) ? getFullDay(person, day) : Duration.ZERO;
        return new WorkedDay(day, worked, expected, day.isBefore(today) && worked.isZero() && !expected.isZero());
    }

    /**
     * Calculates how long a person works on a day. Someone who works half of the time has a shorter full day.
     *
     * @param person the person, or {@code null} for a usual day
     * @param day    the day; a free day counts like a usual one
     * @return the working time
     */
    public static Duration getFullDay(User person, LocalDate day) {
        UserWorkWeek workWeek = person == null ? null : person.getEffectiveUserWorkWeek(day);
        double       minutes  = 450;
        if (workWeek != null && workWeek.getWorkWeek() != null) {
            WorkDaySchedule schedule = workWeek.getWorkWeek().getScheduleForDay(day.getDayOfWeek());
            minutes = schedule != null && schedule.isWorkingDay() ? workWeek.getWorkWeek().computeMinutesForSchedule(schedule)
                    : workWeek.getWorkWeek().computeMinutesPerDay();
        }
        long total = Math.round(minutes * getAvailability(person, day));
        return Duration.ofMinutes(total > 0 ? total : Math.round(minutes));
    }

    /**
     * Finds the part of the working time that a person has on a day.
     *
     * @param person the person, or {@code null}
     * @param day    the day
     * @return for example 0.5 for half of the time
     */
    public static double getAvailability(User person, LocalDate day) {
        return person == null ? 1 : person.getAvailabilities().stream().filter(availability -> !availability.getStart().isAfter(day))
                .max(Comparator.comparing(Availability::getStart)).map(availability -> (double) availability.getAvailability()).orElse(1.0);
    }
}
