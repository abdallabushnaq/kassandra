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

package de.bushnaq.abdalla.kassandra.ui.dialog;

import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.util.date.DateUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Checks what the dialog for logged work suggests.
 */
class WorklogDialogTest {
    private static final LocalDate MONDAY = LocalDate.of(2025, 5, 5);
    private final        User      person = new User();
    private final        Task      task   = new Task();

    @BeforeEach
    void createTask() {
        person.setId(UUID.randomUUID());
        Sprint sprint = new Sprint();
        sprint.initUserMap(List.of(person));
        task.setSprint(sprint);
        task.setResourceId(person.getId());
    }

    private void addAvailability(float part, LocalDate start) {
        Availability availability = new Availability();
        availability.setAvailability(part);
        availability.setStart(start);
        person.getAvailabilities().add(availability);
    }

    /** Six hours on Monday, eight hours on Tuesday. */
    private void addWorkWeek() {
        WorkWeek workWeek = new WorkWeek();
        workWeek.setMonday(new WorkDaySchedule(LocalTime.of(8, 0), LocalTime.of(14, 30), LocalTime.of(12, 0), LocalTime.of(12, 30)));
        workWeek.setTuesday(new WorkDaySchedule(LocalTime.of(8, 0), LocalTime.of(16, 30), LocalTime.of(12, 0), LocalTime.of(12, 30)));
        UserWorkWeek userWorkWeek = new UserWorkWeek();
        userWorkWeek.setStart(MONDAY.minusYears(1));
        userWorkWeek.setWorkWeek(workWeek);
        person.getUserWorkWeeks().add(userWorkWeek);
    }

    @Test
    void fullDayDependsOnThePerson() {
        assertEquals(Duration.ofMinutes(450), WorklogDialog.getFullDay(task, MONDAY));
        addAvailability(0.5f, MONDAY.minusDays(10));
        addAvailability(1f, MONDAY.plusDays(1));
        assertEquals(Duration.ofMinutes(225), WorklogDialog.getFullDay(task, MONDAY));
        assertEquals(Duration.ofMinutes(450), WorklogDialog.getFullDay(task, MONDAY.plusDays(1)));
        addWorkWeek();
        assertEquals(Duration.ofHours(3), WorklogDialog.getFullDay(task, MONDAY));
        assertEquals(Duration.ofHours(8), WorklogDialog.getFullDay(task, MONDAY.plusDays(1)));
        assertEquals(Duration.ofHours(6), WorklogDialog.getFullDay(task, MONDAY.plusDays(6)), "On a free day, a usual day is suggested");
    }

    @Test
    void fullDayWithoutPerson() {
        task.setResourceId(null);
        assertEquals(Duration.ofMinutes(450), WorklogDialog.getFullDay(task, MONDAY));
    }

    @Test
    void workLeftBeforeAnEntry() {
        task.setRemainingEstimate(Duration.ofHours(5));
        assertEquals(Duration.ofHours(5), WorklogDialog.calculateLeftBefore(null, task));
        Worklog worklog = new Worklog();
        worklog.setTimeSpent(Duration.ofHours(2));
        assertEquals(Duration.ofHours(5), WorklogDialog.calculateLeftBefore(worklog, task));
        worklog.setTimeRemainingEstimate(Duration.ofHours(8));
        assertEquals(Duration.ofHours(10), WorklogDialog.calculateLeftBefore(worklog, task));
    }

    @Test
    void hours() {
        assertEquals("0h", DateUtil.createHoursString(null));
        assertEquals("0h", DateUtil.createHoursString(Duration.ZERO));
        assertEquals("45m", DateUtil.createHoursString(Duration.ofMinutes(45)));
        assertEquals("36h 10m", DateUtil.createHoursString(Duration.ofMinutes(36 * 60 + 10)));
        assertEquals(Duration.ofMinutes(36 * 60 + 10), DateUtil.parseWorkDayDurationString("36h 10m"));
    }
}
