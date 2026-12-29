/*
 *
 * Copyright (C) 2026 Abdalla Bushnaq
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

package de.bushnaq.abdalla.kassandra.dto;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/** Somebody who moves to another country has the holidays of the new country from the first day there. */
@Tag("UnitTest")
class UserLocationTest {

    private static User createUser(LocalDate move) {
        User user = new User();
        user.setName("Mover");
        user.addAvailability(new Availability(1f, LocalDate.parse("2024-01-01")));
        user.addLocation(new Location("de", "nw", LocalDate.parse("2024-01-01")));
        user.addLocation(new Location("gb", "eng", move));
        user.initialize();
        return user;
    }

    private static boolean isHoliday(User user, String day) {
        return user.getCalendar().getException(LocalDate.parse(day)) != null;
    }

    @Test
    void theHolidaysChangeWithTheLocation() {
        User user = createUser(LocalDate.parse("2024-06-15"));
        assertTrue(isHoliday(user, "2024-05-01"), "Labour Day in Germany");
        assertFalse(isHoliday(user, "2024-05-27"), "the spring bank holiday is only in England");
        assertTrue(isHoliday(user, "2024-08-26"), "summer bank holiday in England");
        assertFalse(isHoliday(user, "2024-10-03"), "German Unity Day is only in Germany");
    }

    @Test
    void theDayOfTheMoveBelongsToTheNewLocation() {
        assertFalse(isHoliday(createUser(LocalDate.parse("2024-10-03")), "2024-10-03"));
        assertTrue(isHoliday(createUser(LocalDate.parse("2024-08-26")), "2024-08-26"));
    }

    private static User createTraveller(LocalDate first, LocalDate last, OffDayType type) {
        User user = new User();
        user.setName("Traveller");
        user.addAvailability(new Availability(1f, LocalDate.parse("2024-01-01")));
        user.addLocation(new Location("de", "nw", LocalDate.parse("2024-01-01")));
        user.addOffday(new OffDay(first, last, type));
        user.initialize();
        return user;
    }

    /**
     * MPXJ does not find all days of an absence when a holiday is in it. Which days get lost depends on all other
     * holidays, so this tries absences in the whole year.
     */
    @Test
    void aHolidayInAnAbsenceDoesNotMakeOtherDaysWorkingDays() {
        for (LocalDate first = LocalDate.parse("2024-01-02"); first.getYear() == 2024; first = first.plusDays(3)) {
            LocalDate last = first.plusDays(11);
            User      user = createTraveller(first, last, OffDayType.VACATION);
            for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
                assertFalse(user.getCalendar().isWorkingDate(day), day + " in the vacation from " + first + " to " + last);
            }
        }
    }

    @Test
    void theDaysAroundAnAbsenceStayWorkingDays() {
        for (OffDayType type : new OffDayType[]{OffDayType.VACATION, OffDayType.SICK, OffDayType.TRIP}) {
            User user = createTraveller(LocalDate.parse("2024-12-23"), LocalDate.parse("2025-01-03"), type);
            assertTrue(user.getCalendar().isWorkingDate(LocalDate.parse("2024-12-20")), "the day before");
            assertTrue(user.getCalendar().isWorkingDate(LocalDate.parse("2025-01-06")), "the day after");
            assertEquals(type.name(), user.getCalendar().getException(LocalDate.parse("2024-12-30")).getName());
            assertTrue(user.getCalendar().getException(LocalDate.parse("2024-12-25")).getName().contains("(de/nw)"), "the holiday keeps its name");
        }
    }

    @Test
    void aVacationOnlyOnAHolidayIsAHoliday() {
        User user = createTraveller(LocalDate.parse("2024-10-03"), LocalDate.parse("2024-10-03"), OffDayType.VACATION);
        assertTrue(user.getCalendar().getException(LocalDate.parse("2024-10-03")).getName().contains("(de/nw)"));
        assertTrue(user.getCalendar().isWorkingDate(LocalDate.parse("2024-10-04")));
    }
}
