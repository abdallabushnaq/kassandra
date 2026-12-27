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

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.Location;
import de.bushnaq.abdalla.kassandra.dto.OffDay;
import de.bushnaq.abdalla.kassandra.dto.OffDayType;
import de.bushnaq.abdalla.kassandra.dto.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks how the stored parts of an absence are joined, and the sentence about the people who are away. */
class AbsenceTest {
    /** A Wednesday. */
    private static final LocalDate TODAY = LocalDate.of(2025, 3, 19);

    @BeforeEach
    void setNow() {
        ParameterOptions.setNow(OffsetDateTime.parse("2025-03-19T08:00:00+01:00"));
    }

    private static User createPerson(String name, OffDay... offDays) {
        User person = new User();
        person.setName(name);
        person.getLocations().add(new Location("de", "nw", LocalDate.of(2024, 1, 1)));
        person.getOffDays().addAll(List.of(offDays));
        person.initialize();
        return person;
    }

    private static OffDay createOffDay(String first, String last, OffDayType type) {
        return new OffDay(LocalDate.parse(first), LocalDate.parse(last), type);
    }

    @Test
    void joinsPartsAroundWeekendsAndHolidays() {
        // Good Friday is April 18, Easter Monday is April 21
        User person = createPerson("Ann", createOffDay("2025-04-22", "2025-04-25", OffDayType.VACATION),
                createOffDay("2025-04-14", "2025-04-17", OffDayType.VACATION));
        List<Absence> absences = Absence.of(person);
        assertEquals(1, absences.size());
        assertEquals(LocalDate.of(2025, 4, 14), absences.getFirst().firstDay());
        assertEquals(LocalDate.of(2025, 4, 25), absences.getFirst().lastDay());
        assertEquals(8, absences.getFirst().countDays(2025));
        assertEquals(0, absences.getFirst().countDays(2024));
        assertTrue(absences.getFirst().contains(LocalDate.of(2025, 4, 20)));
        assertFalse(absences.getFirst().contains(LocalDate.of(2025, 4, 26)));
    }

    @Test
    void keepsAbsencesWithAWorkingDayOrAnotherTypeBetweenThem() {
        User person = createPerson("Ann", createOffDay("2025-03-10", "2025-03-11", OffDayType.VACATION),
                createOffDay("2025-03-13", "2025-03-14", OffDayType.VACATION), createOffDay("2025-03-17", "2025-03-18", OffDayType.SICK));
        assertEquals(3, Absence.of(person).size());
    }

    @Test
    void sentenceNamesUnplannedAbsencesFirst() {
        User planned   = createPerson("Ann", createOffDay("2025-03-19", "2025-03-19", OffDayType.VACATION));
        User unplanned = createPerson("Bob", createOffDay("2025-03-18", "2025-03-21", OffDayType.AWAY_UNPLANNED));
        User next      = createPerson("Cleo", createOffDay("2025-03-31", "2025-04-04", OffDayType.AWAY));
        assertEquals("Bob is away until March 21, unplanned. Ann is away today. Next: Cleo from March 31.",
                AbsenceSentence.of(List.of(planned, unplanned, next), TODAY));
    }

    @Test
    void sentenceCountsManyPeople() {
        List<User> people = List.of(createPerson("Ann", createOffDay("2025-03-19", "2025-03-19", OffDayType.AWAY)),
                createPerson("Bob", createOffDay("2025-03-19", "2025-03-19", OffDayType.AWAY)),
                createPerson("Cleo", createOffDay("2025-03-19", "2025-03-19", OffDayType.AWAY)),
                createPerson("Dan", createOffDay("2025-03-19", "2025-03-19", OffDayType.AWAY_UNPLANNED)));
        assertEquals("4 people are away today, 1 of them unplanned.", AbsenceSentence.of(people, TODAY));
        assertEquals("Nobody is away today.", AbsenceSentence.of(List.of(), TODAY));
    }
}
