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

import de.bushnaq.abdalla.kassandra.dto.OffDay;
import de.bushnaq.abdalla.kassandra.dto.OffDayType;
import de.bushnaq.abdalla.kassandra.dto.User;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * One absence as people think of it. It is stored without the weekends and holidays in it, so it can have several parts.
 *
 * @param parts the stored parts, the earliest first
 */
public record Absence(List<OffDay> parts) {

    /**
     * Joins the stored parts of all absences of a person.
     *
     * @param person the person with a calendar
     * @return the absences, the earliest first
     */
    public static List<Absence> of(User person) {
        List<Absence> absences = new ArrayList<>();
        person.getOffDays().stream().sorted(Comparator.comparing(OffDay::getFirstDay)).forEach(offDay -> {
            Absence previous = absences.isEmpty() ? null : absences.getLast();
            if (previous != null && previous.type() == offDay.getType() && isFreeBetween(person, previous.lastDay(), offDay.getFirstDay())) {
                previous.parts().add(offDay);
            } else {
                absences.add(new Absence(new ArrayList<>(List.of(offDay))));
            }
        });
        return absences;
    }

    private static boolean isFreeBetween(User person, LocalDate last, LocalDate next) {
        return last.plusDays(1).datesUntil(next.isAfter(last) ? next : last.plusDays(1)).noneMatch(day -> person.getCalendar().isWorkingDate(day));
    }

    /**
     * Checks if a day is part of the absence. Weekends in it count, too.
     *
     * @param day the day
     * @return {@code true} from the first to the last day
     */
    public boolean contains(LocalDate day) {
        return !day.isBefore(firstDay()) && !day.isAfter(lastDay());
    }

    /**
     * Counts the working days, without weekends and holidays.
     *
     * @param year only days of this year count
     * @return number of days
     */
    public long countDays(int year) {
        return parts.stream().flatMap(part -> part.getFirstDay().datesUntil(part.getLastDay().plusDays(1))).filter(day -> day.getYear() == year).count();
    }

    public LocalDate firstDay() {
        return parts.getFirst().getFirstDay();
    }

    public LocalDate lastDay() {
        return parts.getLast().getLastDay();
    }

    public OffDayType type() {
        return parts.getFirst().getType();
    }
}
