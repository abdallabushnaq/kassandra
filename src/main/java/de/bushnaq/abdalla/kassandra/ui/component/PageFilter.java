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

import de.bushnaq.abdalla.kassandra.dto.SearchWords;
import lombok.Getter;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * The filters of one page: a text, a sentence for the AI and choices such as "only these people". An entry is visible
 * if it matches all of them. Knows nothing about the user interface, see {@link FilterBar}.
 *
 * @param <T> type of the entries that the page shows
 */
public class PageFilter<T> implements Predicate<T> {
    /** Name of the AI sentence in the address. */
    public static final String                 AI_PARAMETER   = "ai";
    /** Name of the text in the address. */
    public static final String                 TEXT_PARAMETER = "search";
    private             Predicate<T>           aiPredicate;
    /** The sentence that the AI has turned into a filter, or an empty text. */
    @Getter
    private             String                 aiSentence     = "";
    private final       Map<String, Choice<T>> choices        = new LinkedHashMap<>();
    @Getter
    private             Collection<T>          entries        = List.of();
    private final       String                 plural;
    private final       Function<T, String>    searchText;
    private final       String                 singular;
    /** The text that the entries must contain, or an empty text. */
    @Getter
    private             String                 text           = "";
    /** Describes all entries, or null to count them. */
    private             Supplier<String>       total;
    private             SearchWords            words          = new SearchWords("");

    /**
     * Creates a filter that shows everything.
     *
     * @param singular   what one entry is called, for example "task"
     * @param plural     what several entries are called, for example "tasks"
     * @param searchText the text of an entry in which words are searched
     */
    public PageFilter(String singular, String plural, Function<T, String> searchText) {
        this.singular   = singular;
        this.plural     = plural;
        this.searchText = searchText;
    }

    /**
     * Adds a filter with fixed values, for example the people of a task.
     *
     * @param key     its name in the address
     * @param title   its name for the user, for example "People"
     * @param valueOf finds the value of an entry, for example the identifier of the person, or null
     */
    public void addChoice(String key, String title, Function<T, String> valueOf) {
        choices.put(key, new Choice<>(key, title, valueOf));
    }

    /** Removes all filters. */
    public void clear() {
        setText("");
        clearAi();
        choices.values().forEach(choice -> choice.selected.clear());
    }

    /** Removes the filter of the AI. */
    public void clearAi() {
        aiSentence  = "";
        aiPredicate = null;
    }

    /**
     * Counts the visible entries.
     *
     * @return the number of entries that match all filters
     */
    public long count() {
        return entries.stream().filter(this).count();
    }

    /**
     * Counts the entries that would be visible with another text.
     *
     * @param otherText the text to try
     * @return for example "4 of 12 tasks"
     */
    public String describeWithText(String otherText) {
        SearchWords otherWords = new SearchWords(otherText);
        return describe(countWithText(otherWords), !otherWords.isEmpty() || isActive());
    }

    /**
     * Counts the entries that would be visible with another text.
     *
     * @param otherWords the words to try
     * @return the number of entries
     */
    public long countWithText(SearchWords otherWords) {
        return entries.stream().filter(entry -> matchesAllButText(entry) && otherWords.matches(searchText.apply(entry))).count();
    }

    /**
     * Describes how many entries are visible.
     *
     * @return for example "6 of 12 tasks", or "12 tasks" without a filter
     */
    public String describe() {
        return describe(count(), isActive());
    }

    private String describe(long visible, boolean filtered) {
        if (!filtered && total != null) {
            return total.get();
        }
        String unit = entries.size() == 1 ? singular : plural;
        return (filtered ? visible + " of " : "") + entries.size() + " " + unit;
    }

    /**
     * Gets the filters with fixed values.
     *
     * @return the choices in the order in which they were added
     */
    public Collection<Choice<T>> getChoices() {
        return Collections.unmodifiableCollection(choices.values());
    }

    public String getPlural() {
        return plural;
    }

    /**
     * Gets the chosen values of a filter.
     *
     * @param key name of the choice
     * @return the chosen identifiers, empty if everything is shown
     */
    public Set<String> getSelected(String key) {
        return Collections.unmodifiableSet(choices.get(key).selected);
    }

    /**
     * Tells if at least one filter is set.
     *
     * @return false if all entries are visible
     */
    public boolean isActive() {
        return !text.isEmpty() || !aiSentence.isEmpty() || choices.values().stream().anyMatch(choice -> !choice.selected.isEmpty());
    }

    private boolean matchesAllButText(T entry) {
        return choices.values().stream().allMatch(choice -> choice.test(entry)) && (aiPredicate == null || aiPredicate.test(entry));
    }

    /**
     * Sets the filter of the AI.
     *
     * @param sentence  the sentence of the user
     * @param predicate what the AI made of it
     */
    public void setAi(String sentence, Predicate<T> predicate) {
        aiSentence  = sentence;
        aiPredicate = predicate;
    }

    public void setEntries(Collection<T> entries) {
        this.entries = entries;
    }

    /**
     * Sets the values that the user can choose. Chosen values that do not exist any more are removed.
     *
     * @param key     name of the choice
     * @param options the values
     */
    public void setOptions(String key, List<Option> options) {
        Choice<T> choice = choices.get(key);
        choice.options = List.copyOf(options);
        setSelected(key, List.copyOf(choice.selected));
    }

    /**
     * Chooses values. Unknown values are ignored.
     *
     * @param key name of the choice
     * @param ids identifiers of the values, empty to show everything
     */
    public void setSelected(String key, Collection<String> ids) {
        Choice<T> choice = choices.get(key);
        choice.selected.clear();
        choice.options.stream().map(Option::id).filter(ids::contains).forEach(choice.selected::add);
    }

    /**
     * Sets the words that the entries must contain.
     *
     * @param newText the words, or an empty text to remove this filter
     */
    public void setText(String newText) {
        text  = newText == null ? "" : newText.trim();
        words = new SearchWords(text);
    }

    /**
     * Sets how the page describes its entries without a filter, for example "8 products, 22 sprints".
     *
     * @param total creates the text
     */
    public void setTotal(Supplier<String> total) {
        this.total = total;
    }

    @Override
    public boolean test(T entry) {
        return (words.isEmpty() || words.matches(searchText.apply(entry))) && matchesAllButText(entry);
    }

    /**
     * Describes the filters for the address of the page.
     *
     * @return the parameters, without filters that are not set
     */
    public Map<String, String> toParameters() {
        Map<String, String> parameters = new LinkedHashMap<>();
        choices.values().stream().filter(choice -> !choice.selected.isEmpty())
                .forEach(choice -> parameters.put(choice.key, String.join(",", choice.selected)));
        if (!text.isEmpty()) {
            parameters.put(TEXT_PARAMETER, text);
        }
        if (!aiSentence.isEmpty()) {
            parameters.put(AI_PARAMETER, aiSentence);
        }
        return parameters;
    }

    /**
     * Sets the text and the choices from the address. The page must have set the options before. The sentence for the
     * AI is not read here, because the answer of the AI takes some time.
     *
     * @param parameters the parameters of the address
     */
    public void readParameters(Map<String, List<String>> parameters) {
        setText(first(parameters, TEXT_PARAMETER));
        choices.keySet().forEach(key -> setSelected(key, Arrays.stream(first(parameters, key).split(","))
                .map(String::trim).collect(Collectors.toSet())));
    }

    private static String first(Map<String, List<String>> parameters, String key) {
        List<String> values = parameters.get(key);
        return values == null || values.isEmpty() || values.getFirst() == null ? "" : values.getFirst();
    }

    /**
     * One value that the user can choose.
     *
     * @param id    its identifier in the address
     * @param label its complete name in the selection, for example with its product
     * @param name  its short name on the label of the filter
     */
    public record Option(String id, String label, String name) {

        /**
         * Creates a value with only one name.
         *
         * @param id    its identifier in the address
         * @param label its name for the user
         */
        public Option(String id, String label) {
            this(id, label, label);
        }
    }

    /**
     * A filter with fixed values.
     *
     * @param <T> type of the entries
     */
    public static final class Choice<T> {
        @Getter
        private final String              key;
        @Getter
        private       List<Option>        options  = List.of();
        private final Set<String>         selected = new LinkedHashSet<>();
        @Getter
        private final String              title;
        private final Function<T, String> valueOf;

        private Choice(String key, String title, Function<T, String> valueOf) {
            this.key     = key;
            this.title   = title;
            this.valueOf = valueOf;
        }

        /**
         * Gets the chosen values with their names.
         *
         * @return the values in the order of the options
         */
        public List<Option> getSelectedOptions() {
            return options.stream().filter(option -> selected.contains(option.id())).toList();
        }

        private boolean test(T entry) {
            return selected.isEmpty() || selected.contains(valueOf.apply(entry));
        }
    }
}
