/*
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0
 */

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.dto.*;
import org.junit.jupiter.api.BeforeEach;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Creates a small sprint: one person works from Monday, March 2 to Friday, March 13, 2026 with a vacation from Wednesday
 * to Friday of the first week. The plan has 7 days of work and 2 days of buffer.
 */
abstract class AbstractSmallSprintTest {
    protected static final Duration DAY = Duration.ofMinutes(450);
    protected              Sprint   sprint;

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

    protected static LocalDateTime at(String time) {
        return LocalDateTime.parse(time);
    }

    protected void setTimes(int workedDays, int remainingDays) {
        sprint.setWorked(DAY.multipliedBy(workedDays));
        sprint.setRemaining(DAY.multipliedBy(remainingDays));
    }
}
