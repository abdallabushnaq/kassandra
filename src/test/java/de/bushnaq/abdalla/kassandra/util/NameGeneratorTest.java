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

package de.bushnaq.abdalla.kassandra.util;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The portrait of a generated user fits the first name.
 */
@Tag("UnitTest")
class NameGeneratorTest {
    private final NameGenerator nameGenerator = new NameGenerator();

    @Test
    void portraitsFitTheFirstName() {
        for (String name : new String[]{"James Levine", "Paul Reifsnyder", "Randy Asmus"}) {
            assertEquals("man", nameGenerator.describePerson(name), name);
        }
        assertEquals("Leo Crowe", nameGenerator.generateUserName(20));
        assertEquals("man", nameGenerator.describePerson("Leo Crowe"));
    }

    /** A new prompt gives a new picture, so the people in the videos keep theirs. */
    @Test
    void portraitsThatFitKeepTheirPrompt() {
        for (String name : new String[]{"Christopher Paul", "Grace Martin", "Kristen Hubbell", "Somebody Else"}) {
            assertEquals("person", nameGenerator.describePerson(name), name);
        }
    }
}
