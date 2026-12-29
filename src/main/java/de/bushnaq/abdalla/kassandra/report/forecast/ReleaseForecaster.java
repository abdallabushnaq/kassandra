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
package de.bushnaq.abdalla.kassandra.report.forecast;

import de.bushnaq.abdalla.kassandra.dto.*;
import net.sf.mpxj.ProjectCalendar;
import net.sf.mpxj.ProjectCalendarException;
import net.sf.mpxj.TimeUnit;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

/**
 * Forecasts the end of a sprint by playing the open work day by day.
 *
 * <p>Each person works on the own open tasks, in the order of the plan, on the days on which the person is there. How much
 * a person gets done on such a day is learned from the logged work. So the forecast knows that the others cannot help
 * when only one person has open tasks, and that a sick person comes back. It never gives a task to somebody else.
 *
 * <p>Only whole days count, because most people log their work at the end of the day.
 */
public final class ReleaseForecaster {
    /** So many working days without logged work are an absence that nobody has entered. */
    private static final int       AWAY_DAYS   = 3;
    private static final LocalTime DAY_END     = LocalTime.of(16, 30);
    private static final double    DAY_MINUTES = 450;
    /** About 300 working days. A later date says nothing useful, so there is no forecast. */
    private static final int       MAX_DAYS    = 420;
    private static final double    MIN_PACE    = 0.1;

    private final Map<UUID, Map<LocalDate, Double>>       available;
    private       double                                  openMinutes;
    private final Map<Task, OpenTask>                     openTasks = new LinkedHashMap<>();
    private final Map<UUID, Double>                       paces     = new HashMap<>();
    /** The last day of which everything is known, or null if everything that is entered counts. */
    private final LocalDate                               replayDay;
    private final Sprint                                  sprint;
    private final Map<UUID, Task>                         tasks     = new HashMap<>();
    private final LocalDate                               today;
    private final boolean                                 todayIsOver;
    private final Map<UUID, SortedMap<LocalDate, Double>> worked    = new HashMap<>();

    /** Open work of a task. {@code minutes} counts down, {@code finished} is set when nothing is left. */
    private static final class OpenTask {
        LocalDate finished;
        double    minutes;

        OpenTask(double minutes) {
            this.minutes = minutes;
        }
    }

    private ReleaseForecaster(Sprint sprint, LocalDate today, boolean todayIsOver, LocalDate replayDay, Map<UUID, Map<LocalDate, Double>> available) {
        this.sprint      = sprint;
        this.today       = today;
        this.todayIsOver = todayIsOver;
        this.replayDay   = replayDay;
        this.available   = available;
        for (Task task : sprint.getTasks()) {
            tasks.put(task.getId(), task);
            for (Worklog worklog : task.getWorklogs()) {
                if (task.isImpactOnCost() && worklog.getTimeSpent() != null && isKnown(worklog)) {
                    UUID person = worklog.getAuthorId() == null ? task.getResourceId() : worklog.getAuthorId();
                    worked.computeIfAbsent(person, key -> new TreeMap<>())
                            .merge(worklog.getStart().toLocalDate(), minutes(worklog.getTimeSpent()), Double::sum);
                }
            }
        }
        sprint.getTasks().stream().filter(ReleaseForecaster::isWork)
                .sorted(Comparator.comparing(Task::getOrderId, Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(task -> openTasks.put(task, new OpenTask(remainingMinutes(task))));
        openMinutes = openTasks.values().stream().mapToDouble(open -> open.minutes).sum();
    }

    /**
     * Forecasts the end of a sprint with everything that is known now.
     *
     * @param sprint sprint with its users, tasks and work logs; it is not changed
     * @param now    current time
     * @return the forecast
     */
    public static ReleaseForecast forecast(Sprint sprint, LocalDateTime now) {
        return new ReleaseForecaster(sprint, now.toLocalDate(), !now.toLocalTime().isBefore(DAY_END), null, new HashMap<>()).play();
    }

    /**
     * Forecasts the end of a sprint again for each day, as the team has seen it in the evening of that day. Work and
     * absences that were entered later are left out.
     *
     * @param sprint sprint with its users, tasks and work logs; it is not changed
     * @param first  the first day
     * @param last   the last day
     * @return one forecast for each day
     */
    public static List<ReleaseForecast> replay(Sprint sprint, LocalDate first, LocalDate last) {
        Map<UUID, Map<LocalDate, Double>> available = new HashMap<>();
        return first.datesUntil(last.plusDays(1)).map(day -> new ReleaseForecaster(sprint, day, true, day, available).play()).toList();
    }

    private static boolean isWork(Task task) {
        return task.isImpactOnCost() && !task.isMilestone() && !task.isDeliveryBufferTask() && task.getChildTasks().isEmpty();
    }

    private boolean isKnown(Worklog worklog) {
        return worklog.getStart() != null && !worklog.getStart().toLocalDate().isAfter(today);
    }

    private ReleaseForecast play() {
        if (openMinutes <= 0) {
            return ReleaseForecast.finished(worked.values().stream().map(SortedMap::lastKey).max(Comparator.naturalOrder()).orElse(null));
        }
        for (var entry : openTasks.entrySet()) {
            if (entry.getValue().minutes > 0 && !sprint.getUserMap().containsKey(entry.getKey().getResourceId())) {
                return ReleaseForecast.none("\"" + entry.getKey().getName() + "\" has no person");
            }
        }
        boolean   workedToday = worked.values().stream().anyMatch(days -> days.containsKey(today));
        LocalDate startDay    = todayIsOver || workedToday ? today : today.minusDays(1);
        LocalDate sprintStart = sprint.getStart() == null ? today : sprint.getStart().toLocalDate();
        if (startDay.isBefore(sprintStart.minusDays(1))) {
            startDay = sprintStart.minusDays(1);
        }
        if (startDay.equals(today) && !todayIsOver) {
            work(today); // the others still work today
        }
        List<Duration> remaining = new ArrayList<>();
        remaining.add(openWork());
        LocalDate day = startDay;
        while (openMinutes > 0) {
            if (remaining.size() > MAX_DAYS) {
                return ReleaseForecast.none("The end is too far away");
            }
            day = day.plusDays(1);
            work(day);
            remaining.add(openWork());
        }
        return new ReleaseForecast(day, startDay, remaining, null);
    }

    private Duration openWork() {
        return Duration.ofSeconds(Math.round(openMinutes * 60));
    }

    /** All people work on their own tasks for one day. */
    private void work(LocalDate day) {
        for (User person : sprint.getUserMap().values()) {
            double capacity = capacity(person, day);
            for (var entry : openTasks.entrySet()) {
                if (capacity <= 0) {
                    break;
                }
                OpenTask open = entry.getValue();
                if (open.minutes <= 0 || !person.getId().equals(entry.getKey().getResourceId()) || !isReady(entry.getKey(), person.getId(), day)) {
                    continue;
                }
                double work = open.minutes - capacity < 1 ? open.minutes : capacity; // less than a minute is only a rounding error
                capacity     -= work;
                open.minutes -= work;
                if (open.minutes <= 0) {
                    open.finished = day;
                }
            }
        }
        openMinutes = openTasks.values().stream().mapToDouble(open -> open.minutes).sum();
    }

    /** What a person can do on this day. Today is over in the evening, and for everybody who has already logged work today. */
    private double capacity(User person, LocalDate day) {
        boolean isOver = day.equals(today) && (todayIsOver || worked.getOrDefault(person.getId(), new TreeMap<>()).containsKey(day));
        return isOver ? 0 : availableMinutes(person, day) * paces.computeIfAbsent(person.getId(), key -> learnPace(person));
    }

    /** All tasks before it are finished. The result of somebody else can be used on the next day. */
    private boolean isReady(Task task, UUID person, LocalDate day) {
        for (Task part = task; part != null; part = part.getParentTask()) {
            if (part.getTaskMode() == TaskMode.MANUALLY_SCHEDULED && part.getStart() != null && part.getStart().toLocalDate().isAfter(day)) {
                return false;
            }
            for (Relation relation : part.getPredecessors()) {
                Task before = tasks.get(relation.getPredecessorId());
                if (before != null && !isFinished(before, person, day)) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean isFinished(Task before, UUID person, LocalDate day) {
        if (!before.getChildTasks().isEmpty()) {
            return before.getChildTasks().stream().allMatch(child -> isFinished(child, person, day));
        }
        if (before.isMilestone()) {
            return isReady(before, person, day);
        }
        OpenTask open = openTasks.get(before);
        return open == null || open.minutes <= 0
                && (open.finished == null || open.finished.isBefore(day) || person.equals(before.getResourceId()));
    }

    /**
     * Learns which part of the available time a person works for this sprint. Several days without any work do not count:
     * the person was away or had to wait, and this says nothing about the pace after that.
     */
    private double learnPace(User person) {
        SortedMap<LocalDate, Double> days          = worked.getOrDefault(person.getId(), new TreeMap<>());
        double                       availableTime = 0;
        double                       gap           = 0;
        int                          gapDays       = 0;
        for (LocalDate day = days.isEmpty() ? null : days.firstKey(); day != null && !day.isAfter(days.lastKey()); day = day.plusDays(1)) {
            double minutes = availableMinutes(person, day);
            if (days.containsKey(day)) {
                availableTime += minutes + (gapDays < AWAY_DAYS ? gap : 0);
                gap            = 0;
                gapDays        = 0;
            } else if (minutes > 0) {
                gap += minutes;
                gapDays++;
            }
        }
        double total = days.values().stream().mapToDouble(Double::doubleValue).sum();
        return availableTime == 0 ? 1 : Math.max(MIN_PACE, total / availableTime);
    }

    private double availableMinutes(User person, LocalDate day) {
        if (replayDay != null && isUnknownAbsence(person, day)) {
            return plannedMinutes(person, day) * availability(person, day);
        }
        return available.computeIfAbsent(person.getId(), key -> new HashMap<>()).computeIfAbsent(day, key -> {
            ProjectCalendar calendar = person.getCalendar();
            return calendar.isWorkingDate(day) ? calendar.getWork(day, TimeUnit.MINUTES).getDuration() * availability(person, day) : 0;
        });
    }

    /** The person is away on this day, but on the day of the replay nobody knew it. */
    private boolean isUnknownAbsence(User person, LocalDate day) {
        for (OffDay offDay : person.getOffDays()) {
            if (!day.isBefore(offDay.getFirstDay()) && !day.isAfter(offDay.getLastDay())) {
                LocalDate known = offDay.getCreated() == null ? LocalDate.MIN : offDay.getCreated().toLocalDate();
                if (offDay.getType().isUnplanned() && known.isBefore(offDay.getFirstDay())) {
                    known = offDay.getFirstDay(); // nobody knows a sick leave before it starts
                }
                ProjectCalendarException exception = person.getCalendar().getException(day);
                return known.isAfter(replayDay) && exception != null && offDay.getType().name().equals(exception.getName()); // else it is a holiday
            }
        }
        return false;
    }

    /** Working time of the work week, without any absence. */
    private static double plannedMinutes(User person, LocalDate day) {
        UserWorkWeek workWeek = person.getEffectiveUserWorkWeek(day);
        if (workWeek == null || workWeek.getWorkWeek() == null) {
            return day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY ? 0 : DAY_MINUTES;
        }
        WorkDaySchedule schedule = workWeek.getWorkWeek().getScheduleForDay(day.getDayOfWeek());
        return schedule != null && schedule.isWorkingDay() ? workWeek.getWorkWeek().computeMinutesForSchedule(schedule) : 0;
    }

    private static double availability(User person, LocalDate day) {
        List<Availability> availabilities = person.getAvailabilities().stream().sorted(Comparator.comparing(Availability::getStart)).toList();
        return availabilities.stream().filter(availability -> !availability.getStart().isAfter(day)).reduce((earlier, later) -> later)
                .or(() -> availabilities.stream().findFirst()).map(Availability::getAvailability).orElse(1f);
    }

    /** The open work of a task. For an earlier day it is what the last work log until then says. */
    private double remainingMinutes(Task task) {
        if (replayDay == null) {
            return minutes(task.getRemainingEstimate());
        }
        return task.getWorklogs().stream().filter(this::isKnown).max(Comparator.comparing(Worklog::getStart))
                .map(Worklog::getTimeRemainingEstimate).map(ReleaseForecaster::minutes).orElse(minutes(task.getMinEstimate()));
    }

    private static double minutes(Duration duration) {
        return duration == null ? 0 : duration.toSeconds() / 60.0;
    }
}
