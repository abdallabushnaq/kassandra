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

package de.bushnaq.abdalla.kassandra.dto;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests how the words of a search are compared.
 */
@Tag("UnitTest")
class SearchWordsTest {

    @Test
    void allWordsMustBeFoundInAnyOrder() {
        SearchWords words = new SearchWords("  schema SECURITY ");
        assertTrue(words.matches("Security Audit - Database Schema"));
        assertFalse(words.matches("Security Audit - Technical Design"));
        assertFalse(words.matches(null));
    }

    @Test
    void keyOnlyMatchesTheWholeKey() {
        SearchWords words = new SearchWords("kas-2");
        assertTrue(words.matches("KAS-2 Design"));
        assertTrue(words.matches("Design (KAS-2)"));
        assertTrue(words.matches("KAS-20 follows KAS-2"));
        assertFalse(words.matches("KAS-28 Design"));
        assertFalse(words.matches("SPRINT-2"));
    }

    @Test
    void numberIsOnlyReadFromASingleKey() {
        assertEquals(Optional.of(28), new SearchWords("KAS-28").getTaskNumber());
        assertEquals(Optional.of("KAS"), new SearchWords("kas-28").getTaskPrefix());
        assertEquals(Optional.of(28), new SearchWords("28").getTaskNumber());
        assertEquals(Optional.empty(), new SearchWords("28").getTaskPrefix());
        assertEquals(Optional.empty(), new SearchWords("sprint-28").getTaskNumber());
        assertEquals(Optional.empty(), new SearchWords("KAS-28 design").getTaskNumber());
        assertEquals(Optional.empty(), new SearchWords("KAS-").getTaskNumber());
        assertEquals(Optional.empty(), new SearchWords("KAS-99999999999").getTaskNumber());
        assertEquals(Optional.empty(), new SearchWords("").getTaskNumber());
    }

    @Test
    void withoutWordsEverythingMatches() {
        assertTrue(new SearchWords(null).isEmpty());
        assertTrue(new SearchWords(" ").matches("anything"));
    }
}
