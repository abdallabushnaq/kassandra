/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.dto;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests which prefixes are allowed and which one is suggested for a product name.
 */
@Tag("UnitTest")
class TaskPrefixTest {

    private static String suggest(String name, String... used) {
        return TaskPrefix.suggest(name, Set.of(used)::contains);
    }

    @Test
    void suggestsInitialsOrTheStartOfTheName() {
        assertEquals("KAS", suggest("Kassandra"));
        assertEquals("OD", suggest("Orion Dashboard 2"));
        assertEquals("ABCDE", suggest("a b c d e f g"));
        assertEquals("UBE", suggest("Übersicht"));
        assertEquals("AB", suggest("ab"));
    }

    @Test
    void findsAnotherPrefixIfTheFirstIsUsed() {
        assertEquals("KASS", suggest("Kassandra", "KAS"));
        assertEquals("KAA", suggest("Kassandra", "KAS", "KASS", "KASSA"));
        assertEquals("ORI", suggest("Orion Dashboard", "OD"));
    }

    @Test
    void namesWithoutLatinLettersGetAPrefixToo() {
        assertEquals("PRA", suggest("123"));
        assertEquals("PRA", suggest(null));
        assertEquals("PRB", suggest("カサンドラ", "PRA"));
    }

    @Test
    void neverRunsOutOfPrefixes() {
        Set<String> used = new HashSet<>();
        for (int i = 0; i < 2000; i++) {
            String prefix = TaskPrefix.suggest("Product " + i, used::contains);
            assertTrue(TaskPrefix.isValid(prefix), prefix);
            assertTrue(used.add(prefix), prefix);
        }
    }

    @Test
    void onlyTwoToFiveLettersAreValid() {
        assertTrue(TaskPrefix.isValid("AB"));
        assertTrue(TaskPrefix.isValid("ABCDE"));
        for (String wrong : new String[]{"A", "ABCDEF", "ab", "A1", "A-B", "ÄB", "", null}) {
            assertFalse(TaskPrefix.isValid(wrong), wrong);
        }
        assertEquals("KAS", TaskPrefix.normalize(" kas "));
        assertNull(TaskPrefix.normalize("  "));
    }
}
