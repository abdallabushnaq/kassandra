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
}
