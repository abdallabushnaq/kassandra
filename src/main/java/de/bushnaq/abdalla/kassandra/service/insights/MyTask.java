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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * An open task of one person, with the reason for its place in the list. The order and the reason use the same rules, so
 * the reason always explains the order.
 *
 * @param task    the task
 * @param reason  one short sentence without a point, may be empty
 * @param urgent  {@code true} if the reason needs attention
 * @param waiting {@code true} if the task cannot start before another one is finished
 */
public record MyTask(Task task, String reason, boolean urgent, boolean waiting) {
    private static final int          MAX_KEYS = 3;
    private static final List<String> NUMBERS  = List.of("One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten");

    /**
     * Sorts the open tasks of a person: first those that can be done now, and of these the one for which most other
     * tasks wait. Then late tasks, tasks on the critical path, started tasks and the planned end decide.
     *
     * @param sprints sprints with all their tasks; critical tasks are marked
     * @param userId  the person
     * @param now     current time
     * @return the open tasks of this person, the most urgent first
     */
    public static List<MyTask> of(Collection<Sprint> sprints, UUID userId, LocalDateTime now) {
        LocalDate    today = now.toLocalDate();
        List<Ranked> tasks = new ArrayList<>();
        for (Sprint sprint : sprints) {
            Map<UUID, Task>    byId     = sprint.getTasks().stream().collect(Collectors.toMap(Task::getId, Function.identity()));
            Map<Task, Integer> followers = countFollowers(sprint, byId);
            sprint.getTasks().stream().filter(task -> isOpenWork(task) && userId.equals(task.getResourceId()))
                    .forEach(task -> tasks.add(new Ranked(task, findBlockers(task, byId), followers.getOrDefault(task, 0),
                            task.getFinish() != null && task.getFinish().toLocalDate().isBefore(today))));
        }
        return tasks.stream().sorted(Comparator.comparing((Ranked ranked) -> !ranked.blockers().isEmpty())
                        .thenComparing(Ranked::followers, Comparator.reverseOrder())
                        .thenComparing(Ranked::late, Comparator.reverseOrder())
                        .thenComparing(ranked -> !ranked.task().isCritical())
                        .thenComparing(ranked -> ranked.task().getTaskStatus() != TaskStatus.IN_PROGRESS)
                        .thenComparing(ranked -> ranked.task().getFinish(), Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(ranked -> ranked.task().getOrderId(), Comparator.nullsLast(Comparator.naturalOrder())))
                .map(ranked -> ranked.explain(now)).toList();
    }

    private static boolean isOpenWork(Task task) {
        return task.isTask() && task.isImpactOnCost() && task.getTaskStatus() != TaskStatus.DONE;
    }

    /** Counts for each task the open tasks that wait for it, also those that wait for a waiting task. */
    private static Map<Task, Integer> countFollowers(Sprint sprint, Map<UUID, Task> byId) {
        Map<Task, Integer> followers = new HashMap<>();
        for (Task task : sprint.getTasks()) {
            if (isOpenWork(task)) {
                Set<Task>   reached = new HashSet<>(Set.of(task)); // also ends a circle
                Deque<Task> next    = new ArrayDeque<>(findBlockers(task, byId));
                while (!next.isEmpty()) {
                    Task blocker = next.pop();
                    if (reached.add(blocker)) {
                        followers.merge(blocker, 1, Integer::sum);
                        next.addAll(findBlockers(blocker, byId));
                    }
                }
            }
        }
        return followers;
    }

    /** Finds the open tasks that must be finished first. A task also waits for everything that its story waits for. */
    private static Set<Task> findBlockers(Task task, Map<UUID, Task> byId) {
        Set<Task> blockers = new TreeSet<>(Comparator.comparing(Task::getOrderId, Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(Task::getId));
        Set<Task> visited  = new HashSet<>();
        for (Task current = task; current != null && visited.add(current); current = current.getParentTask()) {
            collectBlockers(current, byId, visited, blockers);
        }
        blockers.remove(task);
        return blockers;
    }

    private static void collectBlockers(Task task, Map<UUID, Task> byId, Set<Task> visited, Set<Task> blockers) {
        for (Relation relation : task.getPredecessors()) {
            Task predecessor = relation.isVisible() ? byId.get(relation.getPredecessorId()) : null;
            if (predecessor == null || !visited.add(predecessor)) {
                continue;
            }
            if (predecessor.isMilestone()) {
                collectBlockers(predecessor, byId, visited, blockers); // a milestone is reached when the tasks before it are finished
            } else if (predecessor.isStory()) {
                predecessor.getChildTasks().stream().filter(MyTask::isOpenWork).forEach(blockers::add);
            } else if (isOpenWork(predecessor)) {
                blockers.add(predecessor);
            }
        }
    }

    /** A task with everything that decides about its place. */
    private record Ranked(Task task, Set<Task> blockers, int followers, boolean late) {
        MyTask explain(LocalDateTime now) {
            if (!blockers.isEmpty()) {
                return new MyTask(task, "Waits for " + joinKeys(blockers.stream().map(Task::getKey).toList()), false, true);
            }
            if (followers > 0) {
                String number = followers <= NUMBERS.size() ? NUMBERS.get(followers - 1) : String.valueOf(followers);
                return new MyTask(task, number + (followers == 1 ? " other task waits for this one" : " other tasks wait for this one"), true, false);
            }
            if (late) {
                long days = ChronoUnit.DAYS.between(task.getFinish().toLocalDate(), now.toLocalDate());
                return new MyTask(task, "Should have ended " + (days == 1 ? "yesterday" : days + " days ago"), true, false);
            }
            if (task.isCritical()) {
                return new MyTask(task, "The end of the sprint depends on it", true, false);
            }
            return new MyTask(task, task.getFinish() == null ? "" : "Planned until " + SprintKeyNumbers.formatDay(task.getFinish(), now), false, false);
        }

        private static String joinKeys(List<String> keys) {
            List<String> shown = keys.size() > MAX_KEYS ? new ArrayList<>(keys.subList(0, MAX_KEYS - 1)) : new ArrayList<>(keys);
            if (shown.size() < keys.size()) {
                shown.add(keys.size() - shown.size() + " more");
            }
            return shown.size() == 1 ? shown.getFirst() : String.join(", ", shown.subList(0, shown.size() - 1)) + " and " + shown.getLast();
        }
    }
}
