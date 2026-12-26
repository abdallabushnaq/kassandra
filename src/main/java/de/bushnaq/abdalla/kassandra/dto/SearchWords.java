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

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The words that a user searches for. An entry matches if it contains all of them, in any order and in upper or lower
 * case. A key such as KAS-2 only matches this key, not KAS-20.
 */
public final class SearchWords {
    private static final Pattern      TASK_KEY = Pattern.compile("([a-z]{" + TaskPrefix.MIN_LENGTH + "," + TaskPrefix.MAX_LENGTH + "})-(\\d{1,9})");
    private final        List<String> words;

    /**
     * Splits the text of a user into words.
     *
     * @param text the text, may be null
     */
    public SearchWords(String text) {
        words = text == null ? List.of()
                : Arrays.stream(text.toLowerCase(Locale.ROOT).split("\\s+")).filter(word -> !word.isEmpty()).toList();
    }

    /**
     * Gets the words in lower case.
     *
     * @return the words in the order of the user
     */
    public List<String> getWords() {
        return words;
    }

    /**
     * Reads the prefix if the text is only the key of a task.
     *
     * @return for example KAS for "kas-28"
     */
    public Optional<String> getTaskPrefix() {
        return matchKey().map(matcher -> matcher.group(1).toUpperCase(Locale.ROOT));
    }

    /**
     * Reads the number of the task if the text is only the key or the number of a task.
     *
     * @return for example 28 for "KAS-28" and for "28"
     */
    public Optional<Integer> getTaskNumber() {
        if (words.size() == 1 && words.getFirst().matches("\\d{1,9}")) {
            return Optional.of(Integer.valueOf(words.getFirst()));
        }
        return matchKey().map(matcher -> Integer.valueOf(matcher.group(2)));
    }

    private Optional<Matcher> matchKey() {
        return words.size() != 1 ? Optional.empty()
                : Optional.of(TASK_KEY.matcher(words.getFirst())).filter(Matcher::matches);
    }

    public boolean isEmpty() {
        return words.isEmpty();
    }

    /**
     * Checks if a text contains all words. Without words everything matches.
     *
     * @param text the text of an entry, may be null
     * @return true if all words are found
     */
    public boolean matches(String text) {
        String lowerCase = text == null ? "" : text.toLowerCase(Locale.ROOT);
        return words.stream().allMatch(word -> contains(lowerCase, word));
    }

    private static boolean contains(String text, String word) {
        if (!TASK_KEY.matcher(word).matches()) {
            return text.contains(word);
        }
        for (int start = text.indexOf(word); start >= 0; start = text.indexOf(word, start + 1)) {
            int     end         = start + word.length();
            boolean startsAlone = start == 0 || !Character.isLetterOrDigit(text.charAt(start - 1));
            boolean endsAlone   = end == text.length() || !Character.isLetterOrDigit(text.charAt(end));
            if (startsAlone && endsAlone) {
                return true;
            }
        }
        return false;
    }
}
