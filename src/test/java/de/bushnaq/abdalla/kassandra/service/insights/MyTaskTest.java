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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks the order of the own tasks and the reasons for it.
 */
@Tag("UnitTest")
class MyTaskTest {
    private static final LocalDateTime NOW    = LocalDateTime.parse("2026-03-23T10:00");
    private final        UUID          me     = UUID.randomUUID();
    private final        Sprint        sprint = new Sprint();

    @BeforeEach
    void createSprint() {
        sprint.setName("London");
    }

    private Task add(String key, UUID person, Task... predecessors) {
        Task task = new Task();
        task.setKey(key);
        task.setName(key);
        task.setSprint(sprint);
        task.setResourceId(person);
        task.setOrderId(sprint.getTasks().size());
        task.setMinEstimate(Duration.ofHours(8));
        task.setFinish(NOW.plusDays(7));
        for (Task predecessor : predecessors) {
            task.addPredecessor(predecessor, true);
        }
        sprint.addTask(task);
        return task;
    }

    private List<String> describe() {
        return MyTask.of(List.of(sprint), me, NOW).stream().map(task -> task.task().getKey() + ": " + task.reason()).toList();
    }

    @Test
    void taskWithMostFollowersIsFirst() {
        Task free   = add("T-1", me);
        Task first  = add("T-2", me);
        Task second = add("T-3", UUID.randomUUID(), first);
        add("T-4", me, first, second);
        free.setFinish(NOW.minusDays(3)); // late, but nobody waits for it
        assertEquals(List.of("T-2: Two other tasks wait for this one", "T-1: Should have ended 3 days ago", "T-4: Waits for T-2 and T-3"), describe());
        assertEquals(List.of(true, true, false), MyTask.of(List.of(sprint), me, NOW).stream().map(MyTask::urgent).toList());

        first.setTaskStatus(TaskStatus.DONE);
        second.setTaskStatus(TaskStatus.DONE);
        free.setFinish(NOW.minusDays(1));
        assertEquals(List.of("T-1: Should have ended yesterday", "T-4: Planned until March 30"), describe());
    }

    @Test
    void criticalAndStartedTasksComeEarlier() {
        add("T-1", me);
        add("T-2", me).setTaskStatus(TaskStatus.IN_PROGRESS);
        add("T-3", me).setCritical(true);
        assertEquals(List.of("T-3: The end of the sprint depends on it", "T-2: Planned until March 30", "T-1: Planned until March 30"), describe());
    }

    @Test
    void storiesAndMilestonesPassTheDependencyOn() {
        Task story = add("T-1", null);
        story.setMinEstimate(Duration.ZERO);
        Task child = add("T-2", UUID.randomUUID());
        story.addChildTask(child);
        Task milestone = add("T-3", null, story);
        milestone.setMilestone(true);
        milestone.setMinEstimate(Duration.ZERO);
        Task secondStory = add("T-4", null, milestone);
        secondStory.setMinEstimate(Duration.ZERO);
        secondStory.addChildTask(add("T-5", me));
        assertEquals(List.of("T-5: Waits for T-2"), describe());
        child.setTaskStatus(TaskStatus.DONE);
        assertEquals(List.of("T-5: Planned until March 30"), describe());
    }

    @Test
    void onlyOwnOpenWorkIsListed() {
        add("T-1", UUID.randomUUID());
        add("T-2", me).setTaskStatus(TaskStatus.DONE);
        add("T-3", me).setImpactOnCost(false); // the delivery buffer
        add("T-4", null);
        assertTrue(describe().isEmpty());
    }

    @Test
    void manyBlockersAreShortenedAndACircleEnds() {
        Task a = add("T-1", me);
        Task b = add("T-2", me, a);
        Task c = add("T-3", me, a);
        Task d = add("T-4", me, a);
        Task last = add("T-5", me, a, b, c, d);
        assertEquals("T-5: Waits for T-1, T-2 and 2 more", describe().getLast());
        a.addPredecessor(last, true);
        assertEquals(5, describe().size());
    }

    @Test
    void hoursOfTheLastDays() {
        User person = createPerson();
        List<WorkedDay> days = WorkedDay.of(person, List.of(work("2026-03-23T09:00", 1), work("2026-03-19T09:00", 2), work("2026-03-19T14:00", 1),
                work("2026-03-21T09:00", 1)), NOW);
        // Today is a Monday. Saturday only counts because of its work, and the vacation on Wednesday does not count.
        assertEquals(List.of("2026-03-23", "2026-03-21", "2026-03-20", "2026-03-19", "2026-03-17", "2026-03-16"),
                days.stream().map(day -> day.day().toString()).toList());
        assertEquals(Duration.ofHours(3), days.get(3).worked());
        assertEquals(Duration.ofMinutes(225), days.get(3).expected());
        assertEquals(Duration.ZERO, days.get(1).expected());
        assertEquals(List.of(false, false, true, false, true, true), days.stream().map(WorkedDay::missing).toList());

        person.setFirstWorkingDay(LocalDate.parse("2026-03-20"));
        assertEquals(4, WorkedDay.of(person, List.of(work("2026-03-19T09:00", 2), work("2026-03-21T09:00", 1)), NOW).size());
    }

    @Test
    void nextDaysOffJoinAnAbsenceAroundAWeekend() {
        User person = createPerson();
        assertEquals(List.of(new NextDayOff(LocalDate.parse("2026-03-26"), LocalDate.parse("2026-03-31"), OffDayType.VACATION, null)),
                NextDayOff.of(person, NOW.toLocalDate(), 4));
        assertEquals(1, NextDayOff.of(person, LocalDate.parse("2026-03-31"), 4).size());
        assertTrue(NextDayOff.of(person, LocalDate.parse("2026-04-01"), 4).isEmpty());
    }

    /** Works half of the time. Vacation on March 18, and from Thursday, March 26 to Tuesday, March 31. */
    private static User createPerson() {
        User person = new User();
        person.setId(UUID.randomUUID());
        person.setName("Developer");
        person.addAvailability(new Availability(0.5f, LocalDate.parse("2026-01-01")));
        person.addOffday(new OffDay(LocalDate.parse("2026-03-18"), LocalDate.parse("2026-03-18"), OffDayType.VACATION));
        person.addOffday(new OffDay(LocalDate.parse("2026-03-26"), LocalDate.parse("2026-03-27"), OffDayType.VACATION));
        person.addOffday(new OffDay(LocalDate.parse("2026-03-30"), LocalDate.parse("2026-03-31"), OffDayType.VACATION));
        person.initialize();
        return person;
    }

    private static Worklog work(String start, int hours) {
        Worklog worklog = new Worklog();
        worklog.setStart(LocalDateTime.parse(start));
        worklog.setTimeSpent(Duration.ofHours(hours));
        return worklog;
    }
}
