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
import net.sf.mpxj.ProjectCalendarException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * An absence or a holiday that comes next for one person.
 *
 * @param firstDay first day
 * @param lastDay  last day, the same as the first one for a single day
 * @param type     type of the absence, or {@code null} for a holiday
 * @param holiday  name of the holiday, or {@code null} for an absence
 */
public record NextDayOff(LocalDate firstDay, LocalDate lastDay, OffDayType type, String holiday) {

    /**
     * Finds the next days off. An absence is saved without the weekends and holidays in it, here it is one entry again.
     *
     * @param person the person with a calendar
     * @param today  the current day; an absence that has already started counts, too
     * @param limit  the largest number of entries
     * @return the next days off, the earliest first
     */
    public static List<NextDayOff> of(User person, LocalDate today, int limit) {
        List<NextDayOff> absences = new ArrayList<>();
        person.getOffDays().stream().filter(offDay -> offDay.getType() != OffDayType.HOLIDAY).sorted(Comparator.comparing(OffDay::getFirstDay)).forEach(offDay -> {
            NextDayOff previous = absences.isEmpty() ? null : absences.getLast();
            if (previous != null && previous.type() == offDay.getType() && isFreeBetween(person, previous.lastDay(), offDay.getFirstDay())) {
                absences.set(absences.size() - 1, new NextDayOff(previous.firstDay(), offDay.getLastDay(), previous.type(), null));
            } else {
                absences.add(new NextDayOff(offDay.getFirstDay(), offDay.getLastDay(), offDay.getType(), null));
            }
        });
        List<NextDayOff> result = new ArrayList<>(absences);
        List<String>     types  = Arrays.stream(OffDayType.values()).map(OffDayType::name).toList();
        for (ProjectCalendarException exception : person.getCalendar().getCalendarExceptions()) {
            LocalDate day = exception.getFromDate();
            if (exception.getName() != null && !types.contains(exception.getName()) && person.isWorkingDay(day)
                    && absences.stream().noneMatch(absence -> !day.isBefore(absence.firstDay()) && !day.isAfter(absence.lastDay()))) {
                // The calendar adds the country and the region to the name
                result.add(new NextDayOff(day, day, null, exception.getName().replaceFirst(" \\([^()]*/[^()]*\\)$", "")));
            }
        }
        return result.stream().filter(dayOff -> !dayOff.lastDay().isBefore(today)).distinct()
                .sorted(Comparator.comparing(NextDayOff::firstDay)).limit(limit).toList();
    }

    private static boolean isFreeBetween(User person, LocalDate last, LocalDate next) {
        return last.plusDays(1).datesUntil(next.isAfter(last) ? next : last.plusDays(1)).noneMatch(day -> person.getCalendar().isWorkingDate(day));
    }
}
