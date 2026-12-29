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
import net.sf.mpxj.TimeUnit;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

/**
 * Forecasts the last day of a sprint by playing the open work day by day.
 *
 * <p>Each person works on the own open tasks, in the order of the plan, on the days on which the person is there. How much
 * a person gets done on such a day is learned from the logged work. So the forecast knows that the others cannot help
 * when only one person has open tasks, and that a sick person comes back.
 */
public final class ReleaseForecast {
    /** So many working days without logged work are an absence that nobody has entered. */
    private static final int       AWAY_DAYS     = 3;
    private static final LocalTime DAY_END       = LocalTime.of(16, 30);
    /** About 300 working days. A later date says nothing useful, so there is no forecast. */
    private static final int       MAX_DAYS      = 420;
    private static final double    MIN_PACE      = 0.1;

    private final LocalDateTime             now;
    private final List<OpenTask>            openTasks = new ArrayList<>();
    private final Map<UUID, Double>         paces     = new HashMap<>();
    private final Sprint                    sprint;
    private final Map<UUID, List<Worklog>>  worklogs  = new HashMap<>();

    /** Open work of a task. {@code minutes} counts down, {@code finished} is set when nothing is left. */
    private static final class OpenTask {
        LocalDate  finished;
        double     minutes;
        final Task task;

        OpenTask(Task task, double minutes) {
            this.task    = task;
            this.minutes = minutes;
        }
    }

    private ReleaseForecast(Sprint sprint, LocalDateTime now) {
        this.sprint = sprint;
        this.now    = now;
        for (Task task : sprint.getTasks()) {
            for (Worklog worklog : task.getWorklogs()) {
                if (task.isImpactOnCost() && worklog.getStart() != null && worklog.getTimeSpent() != null
                        && !worklog.getStart().toLocalDate().isAfter(now.toLocalDate())) {
                    UUID person = worklog.getAuthorId() == null ? task.getResourceId() : worklog.getAuthorId();
                    worklogs.computeIfAbsent(person, key -> new ArrayList<>()).add(worklog);
                }
            }
        }
        sprint.getTasks().stream().filter(ReleaseForecast::isWork)
                .sorted(Comparator.comparing(Task::getOrderId, Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(task -> openTasks.add(new OpenTask(task, minutes(task.getRemainingEstimate()))));
    }

    /**
     * Forecasts the day on which the last task is finished.
     *
     * @param sprint sprint with its users, tasks and work logs; it is not changed
     * @param now    current time
     * @return the last working day, or null if there is no open work, if a task with open work has no person,
     * or if the end is too far away
     */
    public static LocalDate lastDay(Sprint sprint, LocalDateTime now) {
        return new ReleaseForecast(sprint, now).play();
    }

    private static boolean isWork(Task task) {
        return task.isImpactOnCost() && !task.isMilestone() && !task.isDeliveryBufferTask() && task.getChildTasks().isEmpty();
    }

    private LocalDate play() {
        LocalDate today = now.toLocalDate();
        LocalDate first = sprint.getStart() == null || sprint.getStart().toLocalDate().isBefore(today) ? today : sprint.getStart().toLocalDate();
        LocalDate last  = null;
        for (int i = 0; i < MAX_DAYS && openTasks.stream().anyMatch(task -> task.minutes > 0); i++) {
            LocalDate day = first.plusDays(i);
            for (User person : sprint.getUserMap().values()) {
                double capacity = capacity(person, day);
                for (OpenTask open : openTasks) {
                    if (capacity <= 0) {
                        break;
                    }
                    if (open.minutes <= 0 || !isReady(open.task, person.getId(), day) || !person.getId().equals(open.task.getResourceId())) {
                        continue;
                    }
                    double work = Math.min(capacity, open.minutes);
                    capacity     -= work;
                    open.minutes -= work;
                    if (open.minutes < 1) { // less than a minute is only a rounding error
                        open.minutes  = 0;
                        open.finished = day;
                        last          = day;
                    }
                }
            }
        }
        return openTasks.stream().anyMatch(task -> task.minutes > 0) ? null : last;
    }

    /** What a person can do on this day. Today is over in the evening, and for everybody who has already logged work today. */
    private double capacity(User person, LocalDate day) {
        boolean isOver = day.equals(now.toLocalDate())
                && (!now.toLocalTime().isBefore(DAY_END) || workedMinutes(person.getId()).containsKey(day));
        return isOver ? 0 : availableMinutes(person, day) * pace(person);
    }

    /** All tasks before it are finished. The result of somebody else can be used on the next day. */
    private boolean isReady(Task task, UUID person, LocalDate day) {
        for (Task part = task; part != null; part = part.getParentTask()) {
            if (startsLater(part, day)) {
                return false;
            }
            for (Relation relation : part.getPredecessors()) {
                Task before = sprint.getTaskById(relation.getPredecessorId());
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
        return openTasks.stream().filter(open -> open.task == before).allMatch(open -> open.minutes <= 0
                && (open.finished == null || open.finished.isBefore(day) || person.equals(open.task.getResourceId())));
    }

    private static double availableMinutes(User person, LocalDate day) {
        ProjectCalendar calendar = person.getCalendar();
        if (!calendar.isWorkingDate(day)) {
            return 0;
        }
        return calendar.getWork(day, TimeUnit.MINUTES).getDuration() * availability(person, day);
    }

    private static double availability(User person, LocalDate day) {
        List<Availability> availabilities = person.getAvailabilities().stream().sorted(Comparator.comparing(Availability::getStart)).toList();
        return availabilities.stream().filter(availability -> !availability.getStart().isAfter(day)).reduce((earlier, later) -> later)
                .or(() -> availabilities.stream().findFirst()).map(Availability::getAvailability).orElse(1f);
    }

    private double pace(User person) {
        return paces.computeIfAbsent(person.getId(), key -> learnPace(person));
    }

    private SortedMap<LocalDate, Double> workedMinutes(UUID person) {
        SortedMap<LocalDate, Double> worked = new TreeMap<>();
        worklogs.getOrDefault(person, List.of()).forEach(worklog ->
                worked.merge(worklog.getStart().toLocalDate(), minutes(worklog.getTimeSpent()), Double::sum));
        return worked;
    }

    /**
     * Learns which part of the available time a person works for this sprint. Several days without any work do not count:
     * the person was away or had to wait, and this says nothing about the pace after that.
     */
    private double learnPace(User person) {
        SortedMap<LocalDate, Double> worked    = workedMinutes(person.getId());
        double                       available = 0;
        double                       gap       = 0;
        int                          gapDays   = 0;
        for (LocalDate day = worked.isEmpty() ? null : worked.firstKey(); day != null && !day.isAfter(worked.lastKey()); day = day.plusDays(1)) {
            double minutes = availableMinutes(person, day);
            if (worked.containsKey(day)) {
                available += minutes + (gapDays < AWAY_DAYS ? gap : 0);
                gap        = 0;
                gapDays    = 0;
            } else if (minutes > 0) {
                gap += minutes;
                gapDays++;
            }
        }
        double total = worked.values().stream().mapToDouble(Double::doubleValue).sum();
        return available == 0 ? 1 : Math.max(MIN_PACE, total / available);
    }

    private static boolean startsLater(Task task, LocalDate day) {
        return task.getTaskMode() == TaskMode.MANUALLY_SCHEDULED && task.getStart() != null && task.getStart().toLocalDate().isAfter(day);
    }

    private static double minutes(Duration duration) {
        return duration == null ? 0 : duration.toSeconds() / 60.0;
    }
}
