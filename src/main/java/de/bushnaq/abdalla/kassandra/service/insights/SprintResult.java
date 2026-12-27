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

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;
import de.bushnaq.abdalla.kassandra.dto.Worklog;
import de.bushnaq.abdalla.util.date.ReportUtil;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

/**
 * The result of a sprint: when it ended, how much was done, and how good its estimates were.
 *
 * @param ended    day of the last work. Without any work the day on which the sprint was closed, or {@code null}
 * @param lateDays working days between the planned end and the last work, 0 if the sprint was on time
 * @param worked   logged work
 * @param rest     work that was not done
 * @param minimum  sum of the minimum estimates
 * @param maximum  sum of the maximum estimates
 * @param tasks    number of tasks
 * @param added    number of tasks that were added after the start
 * @param open     tasks that were not done
 * @param stories  estimates and worked hours of each story, in the order of the plan
 */
public record SprintResult(LocalDateTime ended, long lateDays, Duration worked, Duration rest, Duration minimum, Duration maximum,
                           int tasks, int added, List<Task> open, List<StoryResult> stories) {
    /** Tasks without a story. */
    public static final  String   NO_STORY  = "Tasks without a story";
    /** Less than this is no reason to say that a story needed more time. */
    private static final Duration TOLERANCE = Duration.ofMinutes(30);

    /**
     * Calculates the result. It can be used before and after the sprint is closed.
     *
     * @param sprint sprint with its tasks, work logs and calculated times
     * @return the result
     */
    public static SprintResult of(Sprint sprint) {
        List<Task> tasks = sprint.getTasks().stream().filter(task -> task.isTask() && task.isImpactOnCost())
                .sorted(Comparator.comparing(Task::getOrderId)).toList();
        LocalDateTime lastWork = sprint.getWorklogs().stream().map(Worklog::getStart).filter(Objects::nonNull)
                .max(Comparator.naturalOrder()).orElse(null);
        Duration late = lastWork == null || sprint.getEnd() == null ? Duration.ZERO
                : ReportUtil.calculateCompletedSprintScheduleDelay(sprint.getEnd(), lastWork);
        Map<UUID, StoryResult> stories = new LinkedHashMap<>();
        StoryResult            all     = new StoryResult(sprint.getName(), Duration.ZERO, Duration.ZERO, Duration.ZERO);
        Duration               rest    = Duration.ZERO;
        for (Task task : tasks) {
            Task     story   = task.getParentTask();
            Duration minimum = orZero(task.getMinEstimate());
            Duration maximum = orZero(task.getMaxEstimate()).compareTo(minimum) < 0 ? minimum : task.getMaxEstimate();
            StoryResult result = new StoryResult(story == null ? NO_STORY : story.getName(), orZero(task.getTimeSpent()), minimum, maximum);
            stories.merge(story == null ? sprint.getId() : story.getId(), result, StoryResult::plus);
            all  = all.plus(result);
            rest = rest.plus(orZero(task.getRemainingEstimate()));
        }
        return new SprintResult(lastWork == null ? sprint.getClosedAt() : lastWork, SprintKeyNumbers.toDays(late), all.worked(), rest,
                all.minimum(), all.maximum(), tasks.size(), (int) tasks.stream().filter(Task::isAddedAfterStart).count(),
                tasks.stream().filter(task -> isOpen(sprint, task)).toList(), List.copyOf(stories.values()));
    }

    /**
     * In a closed sprint only a task that was moved was open. The others can have been closed by an old version. When a sprint
     * was opened again, the part of a moved task that stayed is done.
     */
    private static boolean isOpen(Sprint sprint, Task task) {
        if (task.getTaskStatus() == TaskStatus.DONE) {
            return false;
        }
        return sprint.isClosed() ? task.getMovedTo() != null : task.getMovedTo() == null && !orZero(task.getRemainingEstimate()).isZero();
    }

    /**
     * Describes the result. The sentence names no person.
     *
     * @param sprintName name of the sprint
     * @return one or two sentences, for example "Sydney ended 11 days late. Voice Command needed more time than planned."
     */
    public String describe(String sprintName) {
        if (worked.isZero()) {
            return sprintName + " was closed without any work.";
        }
        String text = sprintName + " ended " + (lateDays == 0 ? "on time" : lateDays + (lateDays == 1 ? " day" : " days") + " late");
        if (!open.isEmpty()) {
            text += " with " + open.size() + (open.size() == 1 ? " open task." : " open tasks.");
        } else {
            text += ".";
        }
        Optional<StoryResult> overrun = stories.stream().filter(StoryResult::isOver).max(Comparator.comparing(story -> story.worked().minus(story.maximum())));
        if (overrun.isPresent()) {
            return text + " " + overrun.get().name() + " needed more time than planned.";
        }
        return open.isEmpty() ? text + " All work was done." : text;
    }

    /**
     * The four numbers of a closed sprint.
     *
     * @param sprint the sprint
     * @param moved  tells where the open tasks are now, may be empty
     * @param now    current time
     * @return end, work, finished part and moved tasks, in this order
     */
    public List<SprintKeyNumbers.KeyNumber> numbers(Sprint sprint, String moved, LocalDateTime now) {
        Duration total   = worked.plus(rest);
        long     percent = total.isZero() ? 0 : Math.round(100.0 * worked.toSeconds() / total.toSeconds());
        return List.of(
                new SprintKeyNumbers.KeyNumber("Ended", ended == null ? "\u2013" : SprintKeyNumbers.formatDay(ended, now),
                        sprint.getEnd() == null ? "" : "Planned for " + SprintKeyNumbers.formatDay(sprint.getEnd(), now), lateDays > 0),
                new SprintKeyNumbers.KeyNumber("Worked", SprintKeyNumbers.formatHours(worked), formatPlan(minimum, maximum), false),
                new SprintKeyNumbers.KeyNumber("Done", percent + "%", (tasks - open.size()) + " of " + tasks + " tasks"
                        + (added == 0 ? "" : ", " + added + " added after the start"), false),
                new SprintKeyNumbers.KeyNumber("Moved", open.size() + (open.size() == 1 ? " task" : " tasks"), moved, false));
    }

    /** For example "52h to 70h planned". */
    private static String formatPlan(Duration minimum, Duration maximum) {
        String from = SprintKeyNumbers.formatHours(minimum);
        String to   = SprintKeyNumbers.formatHours(maximum);
        return from.equals(to) ? from + " planned" : from + " to " + to + " planned";
    }

    private static Duration orZero(Duration duration) {
        return duration == null ? Duration.ZERO : duration;
    }

    /**
     * Estimates and worked hours of one story.
     *
     * @param name    name of the story
     * @param worked  logged work
     * @param minimum sum of the minimum estimates
     * @param maximum sum of the maximum estimates
     */
    public record StoryResult(String name, Duration worked, Duration minimum, Duration maximum) {
        private StoryResult plus(StoryResult other) {
            return new StoryResult(name, worked.plus(other.worked), minimum.plus(other.minimum), maximum.plus(other.maximum));
        }

        /** Tells if the story needed more time than its maximum estimate. */
        public boolean isOver() {
            return worked.minus(maximum).compareTo(TOLERANCE) >= 0;
        }

        /** The plan as text, for example "52h to 70h planned". */
        public String plan() {
            return formatPlan(minimum, maximum);
        }
    }
}
