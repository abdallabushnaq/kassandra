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

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Finds the tasks of a sprint that cannot be planned well, because nobody works on them or because their estimate is
 * missing. This is only a hint, a sprint can start with such tasks.
 *
 * @param withoutPerson   number of tasks without a person
 * @param withoutEstimate number of tasks without a minimum or without a maximum
 */
public record PlanCheck(int withoutPerson, int withoutEstimate) {

    /**
     * Checks a sprint.
     *
     * @param sprint a sprint with its tasks
     * @return the numbers of tasks
     */
    public static PlanCheck of(Sprint sprint) {
        return new PlanCheck((int) sprint.getTasks().stream().filter(PlanCheck::hasNoPerson).count(),
                (int) sprint.getTasks().stream().filter(task -> hasNoMinimum(task) || hasNoMaximum(task)).count());
    }

    private static String count(int count, String text) {
        return count + (count == 1 ? " task has " : " tasks have ") + text;
    }

    /**
     * Describes what is missing.
     *
     * @return for example "1 task has no person, 2 tasks have no complete estimate."
     */
    public String describe() {
        List<String> parts = new ArrayList<>();
        if (withoutPerson > 0) {
            parts.add(count(withoutPerson, "no person"));
        }
        if (withoutEstimate > 0) {
            parts.add(count(withoutEstimate, "no complete estimate"));
        }
        return parts.isEmpty() ? "" : String.join(", ", parts) + ".";
    }

    /**
     * Tells if the user can plan work for a task. A task without an estimate looks like a story, but it belongs to one
     * and has no tasks of its own.
     *
     * @param task any task
     * @return false for stories, milestones and the delivery buffer
     */
    public static boolean isWork(Task task) {
        return !task.isMilestone() && !task.isDeliveryBufferTask()
                && (task.isTask() || task.getParentTask() != null && task.getChildTasks().isEmpty());
    }

    private static boolean isOpenWork(Task task) {
        return isWork(task) && task.getTaskStatus() != TaskStatus.DONE;
    }

    /**
     * Tells if the longest time is missing, while the shortest one is known.
     *
     * @param task any task
     * @return true if the user should add it
     */
    public static boolean hasNoMaximum(Task task) {
        return isOpenWork(task) && !hasNoMinimum(task) && isMissing(task.getMaxEstimate());
    }

    /**
     * Tells if the estimate is missing.
     *
     * @param task any task
     * @return true if the user should add it
     */
    public static boolean hasNoMinimum(Task task) {
        return isOpenWork(task) && isMissing(task.getMinEstimate());
    }

    /**
     * Tells if nobody works on an open task.
     *
     * @param task any task
     * @return true if the user should choose a person
     */
    public static boolean hasNoPerson(Task task) {
        return isOpenWork(task) && task.getResourceId() == null;
    }

    private static boolean isMissing(Duration estimate) {
        return estimate == null || estimate.isZero();
    }

    /**
     * Tells if the user should complete a task before the sprint starts.
     *
     * @param task any task
     * @return true if its person or a part of its estimate is missing
     */
    public static boolean isIncomplete(Task task) {
        return hasNoPerson(task) || hasNoMinimum(task) || hasNoMaximum(task);
    }

    /**
     * Counts what the user has to look at.
     *
     * @return 0 to 2
     */
    public int things() {
        return (withoutPerson > 0 ? 1 : 0) + (withoutEstimate > 0 ? 1 : 0);
    }
}
