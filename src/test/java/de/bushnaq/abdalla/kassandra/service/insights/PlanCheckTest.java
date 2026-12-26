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

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.dto.*;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests what the page of the plan tells before the start of a sprint.
 */
@Tag("UnitTest")
public class PlanCheckTest {
    /** A Monday. */
    private static final LocalDateTime START = LocalDateTime.of(2025, 5, 5, 8, 0);

    private static Task add(Sprint sprint, Task story, UUID person, int minimum, int maximum) {
        Task task = new Task();
        task.setId(UUID.randomUUID());
        task.setName("Task");
        task.setSprintId(sprint.getId());
        task.setResourceId(person);
        task.setMinEstimate(Duration.ofHours(minimum));
        task.setMaxEstimate(Duration.ofHours(maximum));
        task.setRemainingEstimate(Duration.ofHours(minimum));
        if (story != null) {
            story.addChildTask(task);
        }
        sprint.getTasks().add(task);
        return task;
    }

    private static Sprint sprint(String name, Status status, User... users) {
        Sprint sprint = new Sprint();
        sprint.setName(name);
        sprint.setStatus(status);
        sprint.setStart(START);
        sprint.setEnd(START.plusDays(4).withHour(16).withMinute(30));
        sprint.initialize();
        sprint.initUserMap(List.of(users));
        return sprint;
    }

    private static User user(String name, float availability) {
        User user = new User();
        user.setName(name);
        user.addAvailability(new Availability(availability, LocalDate.of(2025, 1, 1)));
        return user;
    }

    @Test
    public void findsTasksWithoutPersonOrEstimate() {
        Sprint sprint = sprint("Vienna", Status.CREATED);
        UUID   person = UUID.randomUUID();
        Task   story  = add(sprint, null, null, 0, 0);
        add(sprint, story, person, 4, 6);
        assertEquals(0, PlanCheck.of(sprint).things());
        assertEquals("", PlanCheck.of(sprint).describe());

        Task noPerson  = add(sprint, story, null, 4, 6);
        Task noMaximum = add(sprint, story, person, 4, 0);
        Task nothing   = add(sprint, story, null, 0, 0);
        add(sprint, null, null, 0, 0); // a story that is still empty
        assertEquals("2 tasks have no person, 2 tasks have no complete estimate.", PlanCheck.of(sprint).describe());
        assertEquals(2, PlanCheck.of(sprint).things());
        assertTrue(PlanCheck.hasNoMaximum(noMaximum));
        assertTrue(PlanCheck.hasNoMinimum(nothing));
        assertFalse(PlanCheck.hasNoMaximum(nothing));

        noPerson.setTaskStatus(TaskStatus.DONE);
        assertEquals("1 task has no person, 2 tasks have no complete estimate.", PlanCheck.of(sprint).describe());
    }

    @Test
    public void hoursSubtractAbsencesAndShowOtherSprints() {
        User anna = user("Anna", 1f);
        User ben  = user("Ben", 0.5f);
        anna.addOffday(new OffDay(LocalDate.of(2025, 5, 6), LocalDate.of(2025, 5, 7), OffDayType.VACATION));
        Sprint sprint = sprint("Vienna", Status.CREATED, anna, ben);
        add(sprint, null, anna.getId(), 10, 12);
        add(sprint, null, ben.getId(), 30, 40);
        Sprint london = sprint("London", Status.STARTED);
        Sprint paris  = sprint("Paris", Status.STARTED);
        Sprint closed = sprint("Rome", Status.CLOSED);
        Sprint later  = sprint("Oslo", Status.CREATED);
        later.setStart(START.plusDays(30));
        add(london, null, anna.getId(), 20, 30);
        add(paris, null, anna.getId(), 5, 6);
        add(closed, null, ben.getId(), 50, 60);
        add(later, null, ben.getId(), 50, 60);
        List<Task> all = List.of(london, paris, closed, later).stream().flatMap(other -> other.getTasks().stream()).toList();

        List<PersonHours> hours = PersonHours.of(sprint, List.of(sprint, london, paris, closed, later), all, null, START.minusDays(3));
        assertEquals(List.of("Anna", "Ben"), hours.stream().map(entry -> entry.user().getName()).toList());
        assertEquals(Duration.ofMinutes(3 * 450), hours.getFirst().available());
        assertEquals("Still has 25h open in London and 1 other sprint", hours.getFirst().describe());
        assertTrue(hours.getFirst().isTooMuch());
        assertEquals(Duration.ofMinutes(5 * 225), hours.getLast().available());
        assertEquals("11h too much", hours.getLast().describe());

        // The first two days are over
        hours = PersonHours.of(sprint, List.of(), List.of(), null, START.plusDays(2));
        assertEquals(Duration.ofMinutes(2 * 450), hours.getFirst().available());
        assertEquals("5h free", hours.getFirst().describe());
        assertFalse(hours.getFirst().isTooMuch());
    }
}
