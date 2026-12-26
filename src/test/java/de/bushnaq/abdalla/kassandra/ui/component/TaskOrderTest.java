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
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests the order of tasks after a move, also while a filter hides some of them.
 */
@Tag("UnitTest")
public class TaskOrderTest {
    private final List<Task> all = new ArrayList<>();

    private Task add(String name, Task story) {
        Task task = new Task();
        task.setId(UUID.randomUUID());
        task.setName(name);
        task.setOrderId(all.size());
        if (story != null) {
            story.addChildTask(task);
        }
        all.add(task);
        return task;
    }

    private String order() {
        return all.stream().sorted(Comparator.comparing(Task::getOrderId)).map(Task::getName).collect(Collectors.joining(" "));
    }

    @Test
    public void hiddenTasksKeepTheirPlace() {
        Task a  = add("A", null);
        Task a1 = add("a1", a);
        add("a2", a);
        Task b = add("B", null);
        add("b1", b);
        Task b2 = add("b2", b);

        // Only a1 and b2 match the filter, and a1 is moved after b2
        a.removeChildTask(a1);
        b.addChildTask(a1);
        Set<Task> changed = TaskOrder.update(all, List.of(a, b, b2, a1), List.of(a1));
        assertEquals("A a2 B b1 b2 a1", order());
        assertEquals(5, changed.size());
    }

    @Test
    public void storyTakesItsHiddenTasksWithIt() {
        Task a = add("A", null);
        Task a1 = add("a1", a);
        add("a2", a);
        Task b = add("B", null);
        add("b1", b);
        TaskOrder.update(all, List.of(b, a, a1), List.of(b));
        assertEquals("B b1 A a1 a2", order());
    }

    @Test
    public void newTaskOfAnotherSprintIsPlacedLastInItsStory() {
        Task a = add("A", null);
        Task a1 = add("a1", a);
        Task b = add("B", null);
        Task moved = add("new", a);
        moved.setOrderId(0);
        TaskOrder.update(all, List.of(a, a1, moved, b), List.of(moved));
        assertEquals("A a1 new B", order());
        assertEquals(Set.of(), TaskOrder.update(all, List.of(a, a1, moved, b), List.of()));
    }
}
