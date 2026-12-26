/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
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

package de.bushnaq.abdalla.kassandra.dto;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests which texts find a task in the Backlog and on the board.
 */
@Tag("UnitTest")
class TaskSearchTest {
    private final Task task = createTask();

    private static Task createTask() {
        Task task = new Task();
        task.setId(UUID.fromString("abcdef01-0000-4000-8000-000000000000"));
        task.setName("Write the manual");
        task.setNotes("Ask the London team");
        task.setOrderId(28);
        return task;
    }

    @Test
    void boardFindsNumberAndNotesButNotTheInternalId() {
        assertTrue(task.getSearchableText().contains("T-28"));
        assertTrue(task.getSearchableText().contains("London"));
        assertFalse(task.getSearchableText().contains("abcdef01"));
    }

    @Test
    void nameAndNumberFindTheTask() {
        assertTrue(task.matchesNameOrKey("t-28"));
        assertTrue(task.matchesNameOrKey("T-28"));
        assertTrue(task.matchesNameOrKey("write THE"));
        assertTrue(task.matchesNameOrKey(""));
        assertFalse(task.matchesNameOrKey("t-29"));
        assertFalse(task.matchesNameOrKey("abcdef01"));
    }

    @Test
    void taskWithoutNameIsFoundByNumber() {
        task.setName(null);
        assertTrue(task.matchesNameOrKey("t-28"));
        assertFalse(task.matchesNameOrKey("manual"));
    }
}
