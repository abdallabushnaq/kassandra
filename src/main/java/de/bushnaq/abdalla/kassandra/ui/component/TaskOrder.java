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

package de.bushnaq.abdalla.kassandra.ui.component;

import de.bushnaq.abdalla.kassandra.dto.Task;

import java.util.*;

/**
 * Numbers the tasks of a sprint after the user has moved some of them. Tasks that a filter hides keep their place.
 */
public final class TaskOrder {

    private TaskOrder() {
    }

    private static void add(Task task, Map<Task, List<Task>> children, List<Task> result) {
        result.add(task);
        children.getOrDefault(task, List.of()).forEach(child -> add(child, children, result));
    }

    /**
     * Gives every task its new number. The tasks of a story always come directly after their story.
     *
     * @param all     all tasks of the sprint, also the hidden ones
     * @param visible the visible tasks in their new order, with the moved ones
     * @param moved   the tasks that have a new place
     * @return the tasks whose number is different now
     */
    public static Set<Task> update(Collection<Task> all, List<Task> visible, Collection<Task> moved) {
        List<Task> order = new ArrayList<>(all);
        order.removeAll(moved);
        order.sort(Comparator.comparing(Task::getOrderId, Comparator.nullsLast(Comparator.naturalOrder())));
        for (int i = 0; i < visible.size(); i++) {
            Task task = visible.get(i);
            if (moved.contains(task)) {
                if (i > 0) {
                    order.add(order.indexOf(visible.get(i - 1)) + 1, task);
                } else {
                    // Before the next task that has kept its place
                    int next = visible.stream().filter(other -> !moved.contains(other)).findFirst().map(order::indexOf).orElse(order.size());
                    order.add(next, task);
                }
            }
        }

        Set<Task>             known    = new HashSet<>(order);
        Map<Task, List<Task>> children = new HashMap<>();
        List<Task>            roots    = new ArrayList<>();
        for (Task task : order) {
            if (task.getParentTask() != null && known.contains(task.getParentTask())) {
                children.computeIfAbsent(task.getParentTask(), parent -> new ArrayList<>()).add(task);
            } else {
                roots.add(task);
            }
        }
        List<Task> result = new ArrayList<>();
        roots.forEach(root -> add(root, children, result));

        Set<Task> changed = new LinkedHashSet<>();
        for (int i = 0; i < result.size(); i++) {
            if (result.get(i).getOrderId() == null || result.get(i).getOrderId() != i) {
                result.get(i).setOrderId(i);
                changed.add(result.get(i));
            }
        }
        return changed;
    }
}
