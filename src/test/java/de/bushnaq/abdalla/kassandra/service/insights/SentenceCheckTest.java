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

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks that the AI cannot change the facts of a sentence.
 */
@Tag("UnitTest")
class SentenceCheckTest {
    private static final String CALCULATED = "London is 26 days behind its plan, and all the open work is with one person.";

    private static boolean check(String written) {
        return SentenceCheck.isCorrect(written, CALCULATED, "London", List.of("Christopher Paul"));
    }

    @Test
    void otherWordsAreAllowed() {
        assertTrue(check(CALCULATED));
        assertTrue(check("With all the open work on one person, London is now 26 days behind its plan."));
    }

    @Test
    void otherFactsAreNotAllowed() {
        assertFalse(check("London is 27 days behind its plan."));
        assertFalse(check("London is behind its plan."), "the number is missing");
        assertFalse(check("London is 26 days behind its plan and needs 5 more people."));
        assertFalse(check("London is 26 days, almost four weeks, behind its plan."));
        assertFalse(check("London is 26 days ahead of its plan."));
        assertFalse(check("London is 26 days behind its plan because of Christopher."));
        assertFalse(check("Paris is 26 days behind its plan."));
        assertFalse(check("London is 26 days behind its plan.\nHere is more."));
        assertFalse(check(""));
        assertFalse(check(null));
    }

    @Test
    void aDateKeepsItsMonth() {
        String calculated = "London follows its plan. 40h of work are left until April 8.";
        assertTrue(SentenceCheck.isCorrect("London is on track: 40h of work are left until April 8.", calculated, "London", List.of()));
        assertFalse(SentenceCheck.isCorrect("London is on track: 40h of work are left until May 8.", calculated, "London", List.of()));
    }

    @Test
    void theNameOfASprintCanContainANumber() {
        assertTrue(SentenceCheck.isCorrect("Sprint 1 is now 3 days behind its plan.", "Sprint 1 is 3 days behind its plan.", "Sprint 1", List.of()));
        assertFalse(SentenceCheck.isCorrect("Sprint 1 is now 1 day behind its plan.", "Sprint 1 is 3 days behind its plan.", "Sprint 1", List.of()));
    }
}
