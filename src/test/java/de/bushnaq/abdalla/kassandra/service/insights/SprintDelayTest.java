/*
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0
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
 * Checks the delay against the plan of a small sprint: one person works from Monday, March 2 to Friday, March 13,
 * 2026 with a vacation from Wednesday to Friday of the first week. The plan has 7 days of work and 2 days of buffer.
 */
@Tag("UnitTest")
class SprintDelayTest {
    private static final Duration DAY = Duration.ofMinutes(450);
    private              Sprint   sprint;

    @Test
    void aheadOfThePlan() {
        setTimes(4, 3);
        SprintDelay delay = SprintDelay.of(sprint, at("2026-03-10T08:00"));
        assertEquals(DAY.multipliedBy(-1), delay.effort());
        assertEquals(DAY.multipliedBy(-1), delay.schedule());
        assertEquals(0, delay.bufferUsed());
    }

    @Test
    void aDayCountsWhenItIsOver() {
        setTimes(0, 7);
        assertEquals(Duration.ZERO, SprintDelay.of(sprint, at("2026-03-02T16:00")).effort());
        assertEquals(DAY, SprintDelay.of(sprint, at("2026-03-02T16:30")).effort());
    }

    @Test
    void behindThePlan() {
        // The plan has 4 days left on Tuesday morning, but the sprint has 6 of 8 days left.
        setTimes(2, 6);
        SprintDelay delay = SprintDelay.of(sprint, at("2026-03-10T08:00"));
        assertEquals(DAY.multipliedBy(2), delay.effort());
        assertEquals(0.25, delay.effortFraction());
        assertEquals(0.5, delay.expectedProgress());
        // The plan had 6 days left on Tuesday morning one week ago. That is 5 working days ago.
        assertEquals(DAY.multipliedBy(5), delay.schedule());
        assertEquals(at("2026-03-03T00:00"), delay.planReached());
        assertEquals(1, delay.bufferUsed());
    }

    @Test
    void moreWorkThanInThePlanCountsFromTheFirstDay() {
        setTimes(2, 10);
        SprintDelay delay = SprintDelay.of(sprint, at("2026-03-10T08:00"));
        assertEquals(DAY.multipliedBy(6), delay.schedule());
        assertEquals(at("2026-03-02T00:00"), delay.planReached());
        assertEquals(3, delay.bufferUsed());
    }

    @Test
    void noDelayDuringThePlannedVacation() {
        setTimes(2, 5);
        for (String time : List.of("2026-03-04T08:00", "2026-03-06T17:00", "2026-03-08T12:00", "2026-03-09T08:00")) {
            SprintDelay delay = SprintDelay.of(sprint, at(time));
            assertEquals(Duration.ZERO, delay.effort(), time);
            assertEquals(Duration.ZERO, delay.schedule(), time);
        }
    }

    @Test
    void partOfADay() {
        setTimes(3, 4);
        sprint.setRemaining(DAY.multipliedBy(9).dividedBy(2));
        SprintDelay delay = SprintDelay.of(sprint, at("2026-03-10T08:00"));
        assertEquals(DAY.dividedBy(2), delay.effort());
        assertEquals(DAY.dividedBy(2), delay.schedule());
    }

    @Test
    void theDelayGrowsAfterThePlannedEnd() {
        setTimes(6, 1);
        Duration onLastDay = SprintDelay.of(sprint, sprint.getEnd()).schedule();
        Duration later     = SprintDelay.of(sprint, sprint.getEnd().plusDays(7)).schedule();
        assertEquals(DAY.multipliedBy(5), later.minus(onLastDay));
    }

    @Test
    void passedBufferDaysAreUsed() {
        // The work is planned until March 13, March 16 is the first day of the buffer.
        setTimes(6, 1);
        assertEquals(0.5, SprintDelay.of(sprint, at("2026-03-16T08:00")).bufferUsed());
        assertEquals(1, SprintDelay.of(sprint, at("2026-03-16T17:00")).bufferUsed());
        assertEquals(1.5, SprintDelay.of(sprint, at("2026-03-23T08:00")).bufferUsed());
    }

    @Test
    void roundingIsNoDelay() {
        setTimes(0, 7);
        sprint.setRemaining(sprint.getRemaining().plusSeconds(17));
        assertEquals(Duration.ZERO, SprintDelay.of(sprint, at("2026-03-02T08:00")).effort());
    }

    @Test
    void finishedAndClosedSprintsUseTheRelease() {
        setTimes(7, 0);
        sprint.setReleaseDate(sprint.getEnd().plusDays(7));
        SprintDelay finished = SprintDelay.of(sprint, at("2026-05-01T08:00"));
        assertEquals(Duration.ZERO, finished.effort());
        assertEquals(DAY.multipliedBy(5), finished.schedule());
        assertNull(finished.bufferUsed());

        setTimes(6, 1);
        sprint.setStatus(Status.CLOSED);
        assertEquals(DAY, SprintDelay.of(sprint, at("2026-05-01T08:00")).effort());
        sprint.setReleaseDate(null);
        assertNull(SprintDelay.of(sprint, at("2026-05-01T08:00")).effort());
        assertNull(SprintDelay.of(sprint, at("2026-05-01T08:00")).schedule());
    }

    @Test
    void thePlanIgnoresSickDaysAndChangesNothing() {
        User user = sprint.getUserMap().values().iterator().next();
        user.addOffday(new OffDay(LocalDate.parse("2026-03-09"), LocalDate.parse("2026-03-09"), OffDayType.SICK));
        sprint.initUserMap(List.of(user));
        Task          work         = sprint.getTasks().get(1);
        LocalDateTime finish       = at("2026-03-20T16:30");
        LocalDateTime sprintEnd    = sprint.getEnd();
        int           predecessors = work.getPredecessors().size();
        work.setFinish(finish);
        setTimes(3, 4);
        assertEquals(Duration.ZERO, SprintDelay.of(sprint, at("2026-03-10T08:00")).effort());
        assertEquals(finish, work.getFinish());
        assertEquals(sprintEnd, sprint.getEnd());
        assertEquals(predecessors, work.getPredecessors().size());
    }

    @BeforeEach
    void createSprint() {
        sprint = new Sprint();
        sprint.setName("Delay");
        sprint.setStatus(Status.STARTED);
        sprint.setStart(at("2026-03-02T08:00"));
        sprint.initialize();
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setName("Planner");
        user.addAvailability(new Availability(1f, LocalDate.parse("2026-01-01")));
        user.addOffday(new OffDay(LocalDate.parse("2026-03-04"), LocalDate.parse("2026-03-06"), OffDayType.VACATION));
        sprint.initUserMap(List.of(user));

        Task start = addTask("Start", null, Duration.ZERO);
        start.setMilestone(true);
        start.setTaskMode(TaskMode.MANUALLY_SCHEDULED);
        start.setStart(sprint.getStart());
        Task work = addTask("Work", user, DAY.multipliedBy(7));
        work.addPredecessor(start, true);
        Task buffer = addTask("Delivery buffer", user, DAY.multipliedBy(2));
        buffer.setImpactOnCost(false);
        buffer.addPredecessor(work, true);
        sprint.setEnd(at("2026-03-17T16:30"));
    }

    private Task addTask(String name, User user, Duration estimate) {
        Task task = new Task();
        task.setId(UUID.randomUUID());
        task.setName(name);
        task.setSprint(sprint);
        task.setResourceId(user == null ? null : user.getId());
        task.setMinEstimate(estimate);
        sprint.addTask(task);
        return task;
    }

    private static LocalDateTime at(String time) {
        return LocalDateTime.parse(time);
    }

    private void setTimes(int workedDays, int remainingDays) {
        sprint.setWorked(DAY.multipliedBy(workedDays));
        sprint.setRemaining(DAY.multipliedBy(remainingDays));
    }
}
