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

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.*;

/**
 * A small team, its tasks, and what really happens on each day.
 *
 * <p>The scenario plays the sprint day by day until all work is done, so the real end is known. {@link #at} returns the
 * sprint as Kassandra sees it at any moment: with the work that was logged and the absences that were known until then.
 */
final class ForecastScenario {
    static final  Duration        DAY      = Duration.ofMinutes(450);
    private static final int      MAX_DAYS = 2000;
    private final List<Absence>   absences = new ArrayList<>();
    private final List<Log>       logs     = new ArrayList<>();
    final         String          name;
    private final Map<String, Person> people = new LinkedHashMap<>();
    private       LocalDate       realEnd;
    final         LocalDate       start;
    private final List<Help>      helpers = new ArrayList<>();
    private final Map<String, Story> stories = new LinkedHashMap<>();
    private final Map<String, Work> tasks  = new LinkedHashMap<>();

    /** Time in which a person does not work. {@code knownFrom} is null if nobody ever enters it in Kassandra. */
    private record Absence(String person, LocalDate first, LocalDate last, OffDayType type, LocalDate knownFrom) {
        boolean covers(LocalDate day) {
            return !day.isBefore(first) && !day.isAfter(last);
        }
    }

    /** Work of one person on one task on one day. */
    private record Log(LocalDate day, LocalDate entered, String task, String person, Duration spent, Duration remaining) {
    }

    /** Somebody works on the task of another person. */
    private record Help(String person, String task, LocalDate first, LocalDate last) {
    }

    /** A story is ready when its predecessors are finished, and finished with its last task. */
    private record Story(List<String> tasks, List<String> predecessors) {
    }

    private static final class Person {
        final NavigableMap<LocalDate, Float> availabilities = new TreeMap<>();
        ProjectCalendar                      calendar;
        final Map<LocalDate, Duration>       extraWork      = new HashMap<>();
        final double                         focus;
        Location                             location;
        boolean                              logsOnFridays;
        final String                         name;
        WorkWeek                             workWeek;

        /** @param focus part of the available time that the person really logs for this sprint */
        Person(String name, float availability, double focus) {
            this.name  = name;
            this.focus = focus;
            availabilities.put(LocalDate.of(2000, 1, 1), availability);
        }

        Duration capacity(LocalDate day) {
            if (extraWork.containsKey(day)) {
                return extraWork.get(day);
            }
            double minutes = calendar.isWorkingDate(day) ? calendar.getWork(day, TimeUnit.MINUTES).getDuration() : 0;
            return Duration.ofMinutes(Math.round(minutes * availabilities.floorEntry(day).getValue() * focus));
        }
    }

    /** A task. The real work can be more or less than the estimate. */
    private static final class Work {
        LocalDate                        added         = LocalDate.MIN;
        LocalDate                        corrected     = LocalDate.MAX;
        final Duration                   estimate;
        LocalDate                        finished;
        LocalDate                        fixedStart;
        final NavigableMap<LocalDate, String> owners = new TreeMap<>();
        final List<String>               predecessors;
        final Duration                   real;
        Duration                         spent = Duration.ZERO;

        Work(Duration estimate, Duration real, List<String> predecessors) {
            this.estimate     = estimate;
            this.real         = real;
            this.predecessors = predecessors;
        }

        String owner(LocalDate day) {
            var entry = owners.floorEntry(day);
            return entry == null ? null : entry.getValue();
        }

        /** What a person enters: the rest of the estimate. The overrun shows when the estimate is used up or corrected. */
        Duration remaining(LocalDate day) {
            Duration left = real.minus(spent);
            if (left.isZero() || !day.isBefore(corrected)) {
                return left;
            }
            Duration expected = estimate.minus(spent);
            return expected.isPositive() ? expected : left;
        }
    }

    ForecastScenario(String name, LocalDate start) {
        this.name  = name;
        this.start = start;
    }

    /** A sick leave that is entered on its first day. */
    ForecastScenario sick(String person, int firstDay, int lastDay) {
        return sick(person, firstDay, lastDay, firstDay);
    }

    ForecastScenario sick(String person, int firstDay, int lastDay, int knownFromDay) {
        absences.add(new Absence(person, day(firstDay), day(lastDay), OffDayType.SICK, day(knownFromDay)));
        return this;
    }

    /** The person does not work for this sprint, and Kassandra does not know why. */
    ForecastScenario silent(String person, int firstDay, int lastDay) {
        absences.add(new Absence(person, day(firstDay), day(lastDay), null, null));
        return this;
    }

    ForecastScenario vacation(String person, int firstDay, int lastDay) {
        absences.add(new Absence(person, day(firstDay), day(lastDay), OffDayType.VACATION, LocalDate.MIN));
        return this;
    }

    ForecastScenario person(String name) {
        return person(name, 1f, 1);
    }

    ForecastScenario person(String name, float availability, double focus) {
        people.put(name, new Person(name, availability, focus));
        return this;
    }

    ForecastScenario task(String name, String person, double days, String... predecessors) {
        return task(name, person, days, days, predecessors);
    }

    /**
     * @param person   the person of the task, or null
     * @param estimate estimated days
     * @param real     days that the task really needs
     */
    ForecastScenario task(String name, String person, double estimate, double real, String... predecessors) {
        Work work = new Work(days(estimate), days(real), List.of(predecessors));
        work.owners.put(LocalDate.MIN, person == null ? "" : person);
        tasks.put(name, work);
        return this;
    }

    /** The part-time work of a person changes on this day. Everybody knows it from the beginning. */
    ForecastScenario availability(String person, int fromDay, float availability) {
        people.get(person).availabilities.put(day(fromDay), availability);
        return this;
    }

    /** The person lives in this place and has its public holidays. */
    ForecastScenario livesIn(String person, String country, String state) {
        people.get(person).location = new Location(country, state, start.minusYears(1));
        return this;
    }

    ForecastScenario workWeek(String person, DayOfWeek... days) {
        WorkWeek week = new WorkWeek();
        week.setId(id("week of " + person));
        week.setName(person);
        for (DayOfWeek day : days) {
            WorkDaySchedule hours = new WorkDaySchedule(LocalTime.of(8, 0), LocalTime.of(16, 30), LocalTime.of(12, 0), LocalTime.of(13, 0));
            switch (day) {
                case MONDAY -> week.setMonday(hours);
                case TUESDAY -> week.setTuesday(hours);
                case WEDNESDAY -> week.setWednesday(hours);
                case THURSDAY -> week.setThursday(hours);
                case FRIDAY -> week.setFriday(hours);
                case SATURDAY -> week.setSaturday(hours);
                case SUNDAY -> week.setSunday(hours);
            }
        }
        people.get(person).workWeek = week;
        return this;
    }

    /** The person works so many hours on this date, also on a weekend. */
    ForecastScenario works(String person, LocalDate date, int hours) {
        people.get(person).extraWork.put(date, Duration.ofHours(hours));
        return this;
    }

    /** The person enters the work of the whole week on Friday evening. */
    ForecastScenario logsOnFridays(String person) {
        people.get(person).logsOnFridays = true;
        return this;
    }

    ForecastScenario helps(String person, String task, int firstDay, int lastDay) {
        helpers.add(new Help(person, task, day(firstDay), day(lastDay)));
        return this;
    }

    /** The task is created on this day. Nobody knows it before. */
    ForecastScenario added(String task, int day) {
        tasks.get(task).added = day(day);
        return this;
    }

    /** From this day on, the person enters the work that is really left. */
    ForecastScenario corrected(String task, int day) {
        tasks.get(task).corrected = day(day);
        return this;
    }

    ForecastScenario fixedStart(String task, int day) {
        tasks.get(task).fixedStart = day(day);
        return this;
    }

    /** Puts tasks into a story. The predecessors can be tasks or stories. */
    ForecastScenario story(String name, List<String> children, String... predecessors) {
        stories.put(name, new Story(children, List.of(predecessors)));
        return this;
    }

    /** Another person takes over the task. */
    ForecastScenario handOver(String task, int day, String person) {
        tasks.get(task).owners.put(day(day), person);
        return this;
    }

    /** Working day of the sprint, the first is 1. Saturdays and Sundays do not count. */
    LocalDate day(int number) {
        LocalDate day = start;
        for (int count = isWeekday(day) ? 1 : 0; count < number; ) {
            day = day.plusDays(1);
            count += isWeekday(day) ? 1 : 0;
        }
        return day;
    }

    static boolean isWeekday(LocalDate day) {
        return day.getDayOfWeek() != DayOfWeek.SATURDAY && day.getDayOfWeek() != DayOfWeek.SUNDAY;
    }

    private static Duration days(double days) {
        return Duration.ofMinutes(Math.round(DAY.toMinutes() * days));
    }

    /** Plays the sprint until all work is done. */
    LocalDate realEnd() {
        if (realEnd != null) {
            return realEnd;
        }
        people.values().forEach(person -> person.calendar = calendar(person));
        LocalDate day = start;
        for (int i = 0; tasks.values().stream().anyMatch(work -> work.finished == null); i++, day = day.plusDays(1)) {
            if (i > MAX_DAYS) {
                throw new IllegalStateException(name + " never ends");
            }
            for (Person person : people.values()) {
                work(person, day);
            }
        }
        return realEnd;
    }

    /** The calendar with everything that is ever known about the person. */
    private ProjectCalendar calendar(Person person) {
        Sprint sprint = new Sprint();
        sprint.initialize();
        sprint.initUserMap(List.of(user(person, LocalDate.of(2999, 1, 1).atStartOfDay())));
        return sprint.getUserMap().values().iterator().next().getCalendar();
    }

    private void work(Person person, LocalDate day) {
        if (absences.stream().anyMatch(absence -> absence.person.equals(person.name) && absence.covers(day))) {
            return;
        }
        Duration capacity = person.capacity(day);
        for (var entry : tasks.entrySet()) {
            Work work = entry.getValue();
            if (capacity.isZero()) {
                return;
            }
            if (work.finished != null || work.added.isAfter(day) || !worksOn(person, entry.getKey(), day) || !isReady(entry.getKey(), person, day)) {
                continue;
            }
            Duration left  = work.real.minus(work.spent);
            Duration spent = left.compareTo(capacity) < 0 ? left : capacity;
            work.spent = work.spent.plus(spent);
            capacity   = capacity.minus(spent);
            if (work.spent.equals(work.real)) {
                work.finished = day;
                realEnd       = day;
            }
            logs.add(new Log(day, person.logsOnFridays ? nextFriday(day) : day, entry.getKey(), person.name, spent, work.remaining(day)));
        }
    }

    private static LocalDate nextFriday(LocalDate day) {
        while (day.getDayOfWeek() != DayOfWeek.FRIDAY) {
            day = day.plusDays(1);
        }
        return day;
    }

    private boolean worksOn(Person person, String task, LocalDate day) {
        return person.name.equals(tasks.get(task).owner(day)) || helpers.stream().anyMatch(help -> help.person.equals(person.name)
                && help.task.equals(task) && !day.isBefore(help.first) && !day.isAfter(help.last));
    }

    /** The result of somebody else can be used on the next day, the own result at once. */
    private boolean isReady(String task, Person person, LocalDate day) {
        Work         work   = tasks.get(task);
        List<String> before = new ArrayList<>(work.predecessors);
        stories.values().stream().filter(story -> story.tasks.contains(task)).forEach(story -> before.addAll(story.predecessors));
        return (work.fixedStart == null || !work.fixedStart.isAfter(day)) && before.stream()
                .flatMap(name -> stories.containsKey(name) ? stories.get(name).tasks.stream() : java.util.stream.Stream.of(name)).map(tasks::get)
                .allMatch(other -> other.finished != null && (other.finished.isBefore(day) || person.name.equals(other.owner(day))));
    }

    /** The first evening on which all work is done has no forecast any more. */
    boolean isDone(LocalDateTime now) {
        return !logs.isEmpty() && loggedUntil(now).stream().mapToLong(log -> log.spent.toMinutes()).sum()
                == tasks.values().stream().mapToLong(work -> work.real.toMinutes()).sum();
    }

    private List<Log> loggedUntil(LocalDateTime now) {
        realEnd();
        // Work is logged in the evening
        return logs.stream().filter(log -> log.entered.atTime(16, 30).isBefore(now)).toList();
    }

    /**
     * Creates the sprint as Kassandra sees it.
     *
     * @param now the current time; work is logged at 16:30
     */
    Sprint at(LocalDateTime now) {
        Sprint sprint = new Sprint();
        sprint.setId(id("sprint"));
        sprint.setName(name);
        sprint.setStatus(now.toLocalDate().isBefore(start) ? Status.CREATED : Status.STARTED);
        sprint.setStart(start.atTime(8, 0));
        sprint.setEnd(realEnd().atTime(16, 30));
        sprint.initialize();
        sprint.initUserMap(people.values().stream().map(person -> user(person, now)).toList());
        List<Task>    allTasks = new ArrayList<>();
        List<Worklog> allLogs  = new ArrayList<>();
        int           order    = 1;
        allTasks.add(startMilestone(sprint)); // the sprint takes its start from here
        for (var entry : stories.entrySet()) {
            Task story = new Task();
            story.setId(id(entry.getKey()));
            story.setName(entry.getKey());
            story.setSprint(sprint);
            story.setSprintId(sprint.getId());
            story.setOrderId(order++);
            entry.getValue().predecessors.forEach(before -> story.getPredecessors().add(new Relation(id(before), true)));
            allTasks.add(story);
        }
        for (var entry : tasks.entrySet()) {
            Work   work  = entry.getValue();
            String owner = work.owner(now.toLocalDate());
            if (work.added.isAfter(now.toLocalDate())) {
                continue;
            }
            Task   task  = new Task();
            task.setId(id(entry.getKey()));
            task.setName(entry.getKey());
            task.setSprint(sprint);
            task.setSprintId(sprint.getId());
            task.setOrderId(order++);
            task.setMinEstimate(work.estimate);
            task.setMaxEstimate(work.estimate);
            if (!owner.isEmpty()) {
                task.setResourceId(id(owner));
            }
            if (work.fixedStart != null) {
                task.setTaskMode(TaskMode.MANUALLY_SCHEDULED);
                task.setStart(work.fixedStart.atTime(8, 0));
            }
            stories.entrySet().stream().filter(story -> story.getValue().tasks.contains(entry.getKey()))
                    .forEach(story -> task.setParentTaskId(id(story.getKey())));
            work.predecessors.forEach(before -> task.getPredecessors().add(new Relation(id(before), true)));
            allTasks.add(task);
        }
        for (Log log : loggedUntil(now)) {
            Worklog worklog = new Worklog();
            worklog.setId(UUID.randomUUID());
            worklog.setSprintId(sprint.getId());
            worklog.setTaskId(id(log.task));
            worklog.setAuthorId(id(log.person));
            worklog.setStart(log.day.atTime(8, 0));
            worklog.setTimeSpent(log.spent);
            worklog.setTimeRemainingEstimate(log.remaining);
            allLogs.add(worklog);
        }
        sprint.initTaskMap(allTasks, allLogs);
        return sprint;
    }

    private Task startMilestone(Sprint sprint) {
        Task milestone = new Task();
        milestone.setId(id("start"));
        milestone.setName("Start");
        milestone.setSprint(sprint);
        milestone.setSprintId(sprint.getId());
        milestone.setOrderId(0);
        milestone.setMilestone(true);
        milestone.setTaskMode(TaskMode.MANUALLY_SCHEDULED);
        milestone.setStart(start.atTime(8, 0));
        milestone.setFinish(start.atTime(8, 0));
        milestone.setDuration(Duration.ZERO);
        return milestone;
    }

    private User user(Person person, LocalDateTime now) {
        User user = new User();
        user.setId(id(person.name));
        user.setName(person.name);
        person.availabilities.forEach((day, availability) -> user.addAvailability(new Availability(availability, day)));
        if (person.location != null) {
            user.addLocation(person.location);
        }
        if (person.workWeek != null) {
            user.addUserWorkWeek(new UserWorkWeek(person.workWeek, start.minusYears(1)));
        }
        absences.stream().filter(absence -> absence.person.equals(person.name))
                .filter(absence -> absence.knownFrom != null && !absence.knownFrom.isAfter(now.toLocalDate()))
                .forEach(absence -> {
                    OffDay offDay = new OffDay(absence.first, absence.last, absence.type);
                    offDay.setCreated((absence.knownFrom == LocalDate.MIN ? start.minusYears(1) : absence.knownFrom).atTime(8, 0).atOffset(ZoneOffset.UTC));
                    user.addOffday(offDay);
                });
        return user;
    }

    private UUID id(String text) {
        return UUID.nameUUIDFromBytes((name + "/" + text).getBytes(StandardCharsets.UTF_8));
    }
}
