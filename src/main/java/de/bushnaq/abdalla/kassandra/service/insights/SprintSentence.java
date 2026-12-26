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

import de.bushnaq.abdalla.kassandra.dto.OffDay;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.ui.component.SprintMenuGroup;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * The most important fact about a sprint in one sentence, with the reasons. All of it is calculated, no AI is needed.
 *
 * <p>The sentence never names a person. Only the reasons do, so they can be hidden from users who may not see them.
 *
 * @param text    the sentence
 * @param reasons why it is so, at most three
 */
public record SprintSentence(String text, List<Reason> reasons) {
    private static final int    ABSENCE_DAYS        = 7;
    private static final int    MAX_REASONS         = 3;
    private static final double WORKING_DAY_SECONDS = 450 * 60;

    /**
     * Finds the most important fact.
     *
     * @param sprint sprint with its tasks, users and calculated times
     * @param now    current time
     * @return the sentence, or empty if the sprint has no dates
     */
    public static Optional<SprintSentence> of(Sprint sprint, LocalDateTime now) {
        if (sprint.getStart() == null || sprint.getEnd() == null) {
            return Optional.empty();
        }
        String   name      = sprint.getName();
        Duration remaining = sprint.getRemaining() == null ? Duration.ZERO : sprint.getRemaining();
        if (sprint.getStatus() == Status.CREATED || !sprint.isClosed() && now.isBefore(sprint.getStart())) {
            return Optional.of(new SprintSentence(now.isBefore(sprint.getStart())
                    ? name + " starts on " + SprintKeyNumbers.formatDay(sprint.getStart(), now) + "."
                    : name + " should have started on " + SprintKeyNumbers.formatDay(sprint.getStart(), now) + ".", List.of()));
        }
        SprintDelay delay = SprintDelay.of(sprint, now);
        long        days  = delay.schedule() == null ? 0 : Math.round(delay.schedule().toSeconds() / WORKING_DAY_SECONDS);
        if (sprint.isClosed() || remaining.isZero()) {
            String result = days == 0 ? " on time" : ", " + formatDays(Math.abs(days)) + (days > 0 ? " late" : " early");
            return Optional.of(new SprintSentence(name + (sprint.isClosed() ? " is closed. All work was done" + result + "."
                    : " is finished" + result + ". It can be closed."), List.of()).withoutFalseResult(sprint, remaining));
        }

        List<Task>   open     = findOpenTasks(sprint);
        List<Reason> reasons  = new ArrayList<>();
        Set<UUID>    people   = open.stream().map(Task::getResourceId).filter(Objects::nonNull).collect(Collectors.toSet());
        boolean      onePerson = people.size() == 1 && open.size() > 1 && open.stream().allMatch(task -> task.getResourceId() != null);
        String       text;
        boolean      late     = true;
        if (now.isAfter(sprint.getEnd())) {
            long over = ChronoUnit.DAYS.between(sprint.getEnd().toLocalDate(), now.toLocalDate());
            text = name + (over == 0 ? " should have ended today" : " should have ended " + formatDays(over) + " ago")
                    + ", and " + SprintKeyNumbers.formatHours(remaining) + " of work are open.";
        } else if (days > 0) {
            text = name + " is " + formatDays(days) + " behind its plan" + (onePerson ? ", and all the open work is with one person." : ".");
        } else {
            late = false;
            text = name + (days < 0 ? " is " + formatDays(-days) + " ahead of its plan. " : " follows its plan. ")
                    + SprintKeyNumbers.formatHours(remaining) + " of work are left until " + SprintKeyNumbers.formatDay(sprint.getEnd(), now) + ".";
        }
        if (late && !open.isEmpty()) {
            reasons.add(findPeople(sprint, open, people));
            findBlocker(open, now).ifPresent(reasons::add);
        }
        findAbsences(sprint, people, now).ifPresent(reasons::add);
        if (delay.bufferUsed() != null && delay.bufferUsed() > 1) {
            reasons.add(new Reason("The delivery buffer is used up", "More work is open today than the plan and its buffer allow."));
        }
        return Optional.of(new SprintSentence(text, reasons.stream().limit(MAX_REASONS).toList()));
    }

    /**
     * Finds the most important fact about several sprints. It uses the same rule as the side menu.
     *
     * @param sprints the sprints that the user may see
     * @param now     current time
     * @return the sentence, or empty if no sprint is running
     */
    public static Optional<SprintSentence> ofAll(List<Sprint> sprints, LocalDateTime now) {
        List<SprintAttention> late    = SprintAttention.of(sprints, now);
        long                  running = sprints.stream().filter(sprint -> SprintMenuGroup.of(sprint, now)
                .filter(group -> group != SprintMenuGroup.PLANNING).isPresent()).count();
        if (running == 0) {
            return Optional.empty();
        }
        String text;
        if (late.isEmpty()) {
            text = running == 1 ? "One sprint is running, and it does not need attention." : running + " sprints are running, and none of them needs attention.";
        } else if (late.size() == 1) {
            text = "One of " + running + " running sprints needs attention: " + late.getFirst().sprint().getName() + ".";
            if (running == 1) {
                text = "The only running sprint needs attention: " + late.getFirst().sprint().getName() + ".";
            }
        } else {
            text = late.size() + " of " + running + " running sprints need attention, first of all " + late.getFirst().sprint().getName() + ".";
        }
        // The table on the same page has the reasons
        return Optional.of(new SprintSentence(text, List.of()));
    }

    /** A sprint can be closed with open work. */
    private SprintSentence withoutFalseResult(Sprint sprint, Duration remaining) {
        return sprint.isClosed() && !remaining.isZero()
                ? new SprintSentence(sprint.getName() + " is closed. " + SprintKeyNumbers.formatHours(remaining) + " of work were not done.", List.of())
                : this;
    }

    private static List<Task> findOpenTasks(Sprint sprint) {
        return sprint.getTasks().stream()
                .filter(task -> task.isTask() && task.isImpactOnCost() && task.getTaskStatus() != TaskStatus.DONE)
                .sorted(Comparator.comparing(Task::getFinish, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Task::getOrderId, Comparator.nullsLast(Comparator.naturalOrder()))).toList();
    }

    private static Reason findPeople(Sprint sprint, List<Task> open, Set<UUID> people) {
        String title = open.size() + (open.size() == 1 ? " open task, " : " open tasks, ")
                + (people.isEmpty() ? "nobody has it" : people.size() + (people.size() == 1 ? " person" : " people"));
        if (people.isEmpty() && open.size() > 1) {
            title = open.size() + " open tasks, nobody has them";
        }
        Map<String, Duration> work = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Task task : open) {
            Duration left = task.getRemainingEstimate();
            if (task.getResourceId() != null && left != null && sprint.getUserMap().containsKey(task.getResourceId())) {
                work.merge(sprint.getUserMap().get(task.getResourceId()).getName(), left, Duration::plus);
            }
        }
        return new Reason(title, work.entrySet().stream().sorted(Map.Entry.<String, Duration>comparingByValue().reversed()).limit(3)
                .map(entry -> entry.getKey() + " has " + SprintKeyNumbers.formatHours(entry.getValue()) + " open.").collect(Collectors.joining(" ")));
    }

    /** People with open work who are away now or soon. It does not say why. */
    private static Optional<Reason> findAbsences(Sprint sprint, Set<UUID> people, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        LocalDate last  = today.plusDays(ABSENCE_DAYS).isBefore(sprint.getEnd().toLocalDate()) ? today.plusDays(ABSENCE_DAYS) : sprint.getEnd().toLocalDate();
        String text = people.stream().map(id -> sprint.getUserMap().get(id)).filter(Objects::nonNull)
                .sorted(Comparator.comparing(User::getName, String.CASE_INSENSITIVE_ORDER))
                .flatMap(user -> user.getOffDays().stream()
                        .filter(days -> !days.getLastDay().isBefore(today) && !days.getFirstDay().isAfter(last))
                        .min(Comparator.comparing(OffDay::getFirstDay)).stream()
                        .map(days -> user.getName() + " is away " + (days.getFirstDay().isAfter(today)
                                ? "from " + SprintKeyNumbers.formatDay(days.getFirstDay().atStartOfDay(), now) + " " : "")
                                + "until " + SprintKeyNumbers.formatDay(days.getLastDay().atStartOfDay(), now) + "."))
                .limit(3).collect(Collectors.joining(" "));
        return text.isEmpty() ? Optional.empty() : Optional.of(new Reason("Not everybody is here", text));
    }

    /** The open task that should have ended first. */
    private static Optional<Reason> findBlocker(List<Task> open, LocalDateTime now) {
        return open.stream().filter(task -> task.getFinish() != null && task.getFinish().isBefore(now)).findFirst()
                .map(task -> new Reason(task.getKey() + (task.isCritical() ? " holds up the end of the sprint" : " is late"),
                        task.getName() + " should have ended on " + SprintKeyNumbers.formatDay(task.getFinish(), now) + ". It is "
                                + Math.round(100 * task.getProgress().floatValue()) + "% done."));
    }

    private static String formatDays(long days) {
        return days + (days == 1 ? " day" : " days");
    }

    /**
     * One reason for the sentence.
     *
     * @param title the fact
     * @param text  more about it. It can name people
     */
    public record Reason(String title, String text) {
    }
}
