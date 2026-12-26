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

package de.bushnaq.abdalla.kassandra.dto;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalTime;

import static java.time.DayOfWeek.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Tests how the list of work weeks describes days and hours. */
class WorkWeekTextTest {

    private static WorkWeek create(DayOfWeek... days) {
        WorkWeek workWeek = new WorkWeek();
        for (DayOfWeek day : days) {
            WorkDaySchedule schedule = workWeek.getScheduleForDay(day);
            schedule.setWorkingDay(true);
            schedule.setWorkStart(LocalTime.of(8, 0));
            schedule.setWorkEnd(LocalTime.of(16, 30));
        }
        return workWeek;
    }

    @Test
    void days() {
        assertEquals("Monday to Friday", create(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY).describeDays());
        assertEquals("Sunday to Thursday", create(SUNDAY, MONDAY, TUESDAY, WEDNESDAY, THURSDAY).describeDays());
        assertEquals("Mon, Wed, Fri", create(MONDAY, WEDNESDAY, FRIDAY).describeDays());
        assertEquals("Mon, Tue", create(MONDAY, TUESDAY).describeDays());
        assertEquals("Every day", create(DayOfWeek.values()).describeDays());
        assertEquals("", create().describeDays());
    }

    @Test
    void hours() {
        WorkWeek workWeek = create(MONDAY, TUESDAY, WEDNESDAY);
        assertEquals("8:00 to 16:30, 8.5h a day", workWeek.describeHours());
        for (DayOfWeek day : DayOfWeek.values()) {
            workWeek.getScheduleForDay(day).setLunchStart(LocalTime.of(12, 0));
            workWeek.getScheduleForDay(day).setLunchEnd(LocalTime.of(12, 30));
        }
        assertEquals("8:00 to 16:30, 8h a day", workWeek.describeHours());
        workWeek.getWednesday().setWorkEnd(LocalTime.of(12, 0));
        assertEquals("Not the same every day", workWeek.describeHours());
        assertEquals("", create().describeHours());
    }
}
