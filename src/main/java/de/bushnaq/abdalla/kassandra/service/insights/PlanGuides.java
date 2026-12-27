/*
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0
 */

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.report.dao.BurnDownGuide;
import de.bushnaq.abdalla.util.GanttErrorHandler;
import de.bushnaq.abdalla.kassandra.report.gantt.GanttUtil;
import de.bushnaq.abdalla.util.date.DateUtil;
import net.sf.mpxj.ProjectCalendar;
import net.sf.mpxj.ProjectCalendarException;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The work that should be left on each day of a sprint, taken from its Gantt chart.
 *
 * <p>Both values are the guardrails of the burndown chart. The lower one is the plan with the minimum estimates, the
 * upper one adds the delivery buffer. Vacations, holidays, part-time work and dependencies are part of the plan, sick
 * days are not.
 *
 * @param firstDay the first day of the plan, day 0 of both guardrails
 * @param lower    work left at the start of each day, without the delivery buffer
 * @param upper    work left at the start of each day, with the delivery buffer
 */
public record PlanGuides(LocalDate firstDay, BurnDownGuide lower, BurnDownGuide upper) {
    private static final LocalTime DAY_START   = LocalTime.of(8, 0);
    private static final LocalTime DAY_END     = LocalTime.of(16, 30);
    private static final LocalTime LUNCH_END   = LocalTime.of(13, 0);
    private static final LocalTime LUNCH_START = LocalTime.of(12, 0);
    private static final Duration  WORKING_DAY = Duration.ofMinutes(450);

    /**
     * Plans the sprint without sick days, like the charts do. The dates of the sprint and its tasks stay as they are.
     *
     * @param sprint sprint with its tasks and users
     * @param now    start for tasks that have no other start
     * @return the plan, or {@code null} if the sprint has no planned work
     * @throws Exception if the tasks cannot be planned
     */
    public static PlanGuides of(Sprint sprint, LocalDateTime now) throws Exception {
        if (sprint.getStart() == null || sprint.getEnd() == null || sprint.getTasks().stream().noneMatch(PlanGuides::isPlannedWork)) {
            return null;
        }
        LocalDateTime   start = sprint.getStart();
        LocalDateTime   end   = sprint.getEnd();
        List<TaskDates> dates = sprint.getTasks().stream().map(TaskDates::new).toList();
        try {
            new GanttUtil().levelResources(new GanttErrorHandler(), sprint, "", now, false);
            LocalDate     firstDay = sprint.getEarliestStartDate().toLocalDate();
            int           lastDay  = DateUtil.calculateDays(firstDay, sprint.getLatestFinishDate().toLocalDate());
            BurnDownGuide lower    = new BurnDownGuide(firstDay.atStartOfDay(), lastDay);
            BurnDownGuide upper    = new BurnDownGuide(firstDay.atStartOfDay(), lastDay);
            for (Task task : sprint.getTasks()) {
                addWork(sprint, task, firstDay, upper);
                if (task.isImpactOnCost()) {
                    addWork(sprint, task, firstDay, lower);
                }
            }
            lower.convertToAccumulatedValues();
            upper.convertToAccumulatedValues();
            return lower.get(0).isZero() ? null : new PlanGuides(firstDay, lower, upper);
        } finally {
            dates.forEach(TaskDates::restore);
            sprint.setStart(start);
            sprint.setEnd(end);
        }
    }

    /**
     * Marks the tasks on the critical path. The dates of the sprint and its tasks stay as they are.
     *
     * @param sprint sprint with its tasks and users
     * @param now    start for tasks that have no other start
     * @throws Exception if the tasks cannot be planned
     */
    public static void markCriticalTasks(Sprint sprint, LocalDateTime now) throws Exception {
        if (sprint.getStart() == null || sprint.getEnd() == null || sprint.getTasks().stream().noneMatch(PlanGuides::isPlannedWork)) {
            return;
        }
        LocalDateTime   start    = sprint.getStart();
        LocalDateTime   end      = sprint.getEnd();
        List<TaskDates> dates    = sprint.getTasks().stream().map(TaskDates::new).toList();
        List<Task>      critical = List.of();
        try {
            new GanttUtil().levelResources(new GanttErrorHandler(), sprint, "", now, false);
            critical = sprint.getTasks().stream().filter(Task::isCritical).toList();
        } finally {
            dates.forEach(TaskDates::restore);
            sprint.setStart(start);
            sprint.setEnd(end);
        }
        for (Task task : sprint.getTasks()) {
            task.setCritical(critical.contains(task));
        }
    }

    /**
     * Adds the work of one task to the days on which it is planned.
     *
     * @param sprint   sprint of the task
     * @param task     task with planned dates; milestones and stories have no work of their own
     * @param firstDay day 0 of the guide
     * @param guide    guide that receives the work
     */
    public static void addWork(Sprint sprint, Task task, LocalDate firstDay, BurnDownGuide guide) {
        //TODO must use user calendar for start/end times
        if (!isPlannedWork(task) || task.getStart() == null || task.getFinish() == null || !task.getFinish().isAfter(task.getStart())) {
            return;
        }
        float     availability = task.getAvailability();
        LocalDate start        = task.getStart().toLocalDate();
        LocalDate finish       = task.getFinish().toLocalDate();
        for (LocalDate day = start; !day.isAfter(finish); day = day.plusDays(1)) {
            Duration work = Duration.ZERO;
            if (day.equals(start) || day.equals(finish)) {
                work = withoutLunch(day.equals(start) ? task.getStart().toLocalTime() : DAY_START,
                        day.equals(finish) ? task.getFinish().toLocalTime() : DAY_END);
            } else if (isPlannedWorkingDay(sprint, task, day)) {
                work = WORKING_DAY;
            }
            guide.add(DateUtil.calculateDays(firstDay, day), Duration.ofSeconds((long) (work.toSeconds() * (double) availability)));
        }
    }

    private static boolean isPlannedWork(Task task) {
        return !task.isMilestone() && task.getChildTasks().isEmpty();
    }

    private static boolean isPlannedWorkingDay(Sprint sprint, Task task, LocalDate day) {
        if (task.getEffectiveCalendar().isWorkingDate(day))
            return true;
        return isSicknessOnlyWorkingDay(sprint, task.getAssignedUser(), day);
    }

    private static boolean isSicknessOnlyWorkingDay(Sprint sprint, User user, LocalDate day) {
        ProjectCalendar sprintCalendar = sprint.getCalendar();
        // An owned sprint uses its owner's calendar; check its parent so the owner's sickness is not treated as a sprint-wide holiday.
        if (sprint.getUserId() != null && sprintCalendar.getParent() != null)
            sprintCalendar = sprintCalendar.getParent();
        if (user == null || !user.isWorkingDay(day) || !sprintCalendar.isWorkingDate(day))
            return false;
        // The optimum follows the sickness-free schedule: count a sick-only exception, but never a vacation or holiday.
        boolean sick = false;
        for (ProjectCalendarException exception : user.getCalendar().getCalendarExceptions()) {
            LocalDate end = exception.getToDate() == null ? exception.getFromDate() : exception.getToDate();
            if (!day.isBefore(exception.getFromDate()) && !day.isAfter(end)) {
                if (!OffDayType.SICK.name().equals(exception.getName()) && !OffDayType.AWAY_UNPLANNED.name().equals(exception.getName()))
                    return false;
                sick = true;
            }
        }
        return sick;
    }

    private static Duration withoutLunch(LocalTime from, LocalTime to) {
        if (!to.isAfter(from)) {
            return Duration.ZERO;
        }
        LocalTime lunchFrom = from.isAfter(LUNCH_START) ? from : LUNCH_START;
        LocalTime lunchTo   = to.isBefore(LUNCH_END) ? to : LUNCH_END;
        Duration  work      = Duration.between(from, to);
        return lunchTo.isAfter(lunchFrom) ? work.minus(Duration.between(lunchFrom, lunchTo)) : work;
    }

    /** Everything that planning changes in a task. */
    private record TaskDates(Task task, LocalDateTime start, LocalDateTime finish, Duration duration, boolean critical,
                             List<Relation> predecessors) {
        TaskDates(Task task) {
            this(task, task.getStart(), task.getFinish(), task.getDuration(), task.isCritical(), new ArrayList<>(task.getPredecessors()));
        }

        void restore() {
            task.setStart(start);
            task.setFinish(finish);
            task.setDuration(duration);
            task.setCritical(critical);
            task.getPredecessors().clear();
            task.getPredecessors().addAll(predecessors);
        }
    }
}
