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

import java.text.Normalizer;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The first part of the key of a task, for example KAS in KAS-128. Every product has its own prefix.
 */
public final class TaskPrefix {
    public static final  int     MAX_LENGTH = 5;
    public static final  int     MIN_LENGTH = 2;
    private static final String  FALLBACK   = "PRO";
    private static final Pattern VALID      = Pattern.compile("[A-Z]{" + MIN_LENGTH + "," + MAX_LENGTH + "}");

    private TaskPrefix() {
    }

    /**
     * Converts the text of a user to the stored form.
     *
     * @param text the text, may be null
     * @return the text in upper case without spaces around it, or null if it is empty
     */
    public static String normalize(String text) {
        return text == null || text.isBlank() ? null : text.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * Checks a normalized prefix.
     *
     * @param prefix the prefix, may be null
     * @return true for 2 to 5 letters from A to Z
     */
    public static boolean isValid(String prefix) {
        return prefix != null && VALID.matcher(prefix).matches();
    }

    /**
     * Finds a free prefix for the name of a product: the first letters of its words, or the start of a single word.
     *
     * @param productName the name, may be null
     * @param used        tells if another product has the prefix
     * @return a valid prefix that is not used
     */
    public static String suggest(String productName, Predicate<String> used) {
        String[] words = Arrays.stream(Normalizer.normalize(productName == null ? "" : productName, Normalizer.Form.NFD)
                        .replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT).split("[^A-Z]+"))
                .filter(word -> !word.isEmpty()).toArray(String[]::new);
        String      letters    = String.join("", words);
        String      initials   = Arrays.stream(words).map(word -> word.substring(0, 1)).collect(Collectors.joining());
        Set<String> candidates = new LinkedHashSet<>();
        candidates.add(cut(initials, MAX_LENGTH));
        for (int length = 3; length <= MAX_LENGTH; length++) {
            candidates.add(cut(letters, length));
        }
        for (String candidate : candidates) {
            if (isValid(candidate) && !used.test(candidate)) {
                return candidate;
            }
        }
        // All natural prefixes are used: keep the start and count with letters, for example KAA, KAB
        String start = isValid(cut(letters, 2)) ? cut(letters, 2) : cut(FALLBACK, 2);
        for (int length = 1; length <= MAX_LENGTH - 2; length++) {
            for (int number = 0; number < Math.pow(26, length); number++) {
                StringBuilder end = new StringBuilder();
                for (int rest = number, i = 0; i < length; i++, rest /= 26) {
                    end.insert(0, (char) ('A' + rest % 26));
                }
                if (!used.test(start + end)) {
                    return start + end;
                }
            }
        }
        throw new IllegalStateException("No free task prefix for product " + productName);
    }

    private static String cut(String text, int length) {
        return text.substring(0, Math.min(length, text.length()));
    }
}
