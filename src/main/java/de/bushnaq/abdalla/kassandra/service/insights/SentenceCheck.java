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

import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks a sentence that the AI has written. It may only use the numbers and dates of the calculated sentence.
 */
public final class SentenceCheck {
    private static final int     MAX_LENGTH = 200;
    /** A number, together with the name of the month before it. */
    private static final Pattern NUMBER     = Pattern.compile("(?:(january|february|march|april|may|june|july|august|september|october|november|december) )?(\\d+(?:[.,:]\\d+)*)");
    /** Numbers as words cannot be compared, so they are not allowed. */
    private static final Pattern WORDS      = Pattern.compile("\\b(two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|dozen|hundred|half|twice|double|quarter|third|weeks?|months?)\\b");

    private SentenceCheck() {
    }

    /**
     * Compares the sentence of the AI with the calculated one.
     *
     * @param written    what the AI has written
     * @param calculated the calculated sentence
     * @param sprintName the sentence must name the sprint
     * @param people     names that the sentence must not contain
     * @return true if the sentence can be shown
     */
    public static boolean isCorrect(String written, String calculated, String sprintName, Collection<String> people) {
        if (written == null || written.isBlank() || written.length() > MAX_LENGTH || written.contains("\n") || !written.contains(sprintName)) {
            return false;
        }
        String text = lower(written.replace(sprintName, " "));
        String fact = lower(calculated.replace(sprintName, " "));
        return numbers(text).equals(numbers(fact)) && !WORDS.matcher(text).find()
                && people.stream().flatMap(name -> java.util.Arrays.stream(name.split(" "))).filter(part -> part.length() > 2)
                .noneMatch(part -> Pattern.compile("\\b" + Pattern.quote(lower(part)) + "\\b").matcher(text).find())
                && fact.contains("behind") == text.contains("behind") && fact.contains("ahead") == text.contains("ahead");
    }

    private static String lower(String text) {
        return text.toLowerCase(Locale.ENGLISH);
    }

    private static Set<String> numbers(String text) {
        Set<String> numbers = new HashSet<>();
        Matcher     matcher = NUMBER.matcher(text);
        while (matcher.find()) {
            numbers.add((matcher.group(1) == null ? "" : matcher.group(1) + " ") + matcher.group(2));
        }
        return numbers;
    }
}
