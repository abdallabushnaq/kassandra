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

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import de.bushnaq.abdalla.kassandra.dto.SearchResult;
import de.bushnaq.abdalla.kassandra.dto.SearchWords;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The search field of Kassandra. For each text it offers to go to something, to filter the current page and to ask the
 * agent. The arrow keys move the mark, Enter chooses the marked row.
 */
@Slf4j
public class SearchDialog extends Dialog {
    /** Everything inside the window. */
    public static final String ID_CONTENT    = "search-dialog-content";
    /** The whole window. */
    public static final String ID_DIALOG     = "search-dialog";
    /** The field for the text. */
    public static final String ID_FIELD      = "search-dialog-field";
    /** Prefix of a row, followed by its position. */
    public static final String ID_ROW_PREFIX = "search-dialog-row-";
    /** Row that lets the AI filter the page. */
    public static final String ID_ROW_AI     = "search-dialog-ai";
    /** Row that asks the agent. */
    public static final String ID_ROW_ASK    = "search-dialog-ask";
    /** Row that filters the page by the text. */
    public static final String ID_ROW_FILTER = "search-dialog-filter";

    private final Consumer<String>                      ask;
    private final FilterBar<?>                          filterBar;
    private final TextField                             field   = new TextField();
    private final Function<String, List<SearchResult>>  finder;
    private       int                                   marked;
    private final Consumer<SearchResult>                open;
    private final Div                                   results = new Div();
    private final List<Row>                             rows    = new ArrayList<>();
    private       String                                shownText;

    /**
     * Creates the window.
     *
     * @param finder    finds what the user can go to
     * @param open      goes to a result
     * @param filterBar the filters of the current page, or null if it has none
     * @param ask       sends a text to the agent
     */
    public SearchDialog(Function<String, List<SearchResult>> finder, Consumer<SearchResult> open, FilterBar<?> filterBar, Consumer<String> ask) {
        this.finder    = finder;
        this.open      = open;
        this.filterBar = filterBar;
        this.ask       = ask;
        setId(ID_DIALOG);
        addClassName("search-dialog");
        setAriaLabel("Search or ask");
        setWidth("680px");
        setMaxWidth("calc(100vw - 32px)");
        setTop("72px");

        field.setId(ID_FIELD);
        field.setPlaceholder("Search or ask");
        field.setAriaLabel("Search or ask");
        field.setPrefixComponent(VaadinIcon.SEARCH.create());
        field.setAutofocus(true);
        field.setWidthFull();
        field.setValueChangeMode(ValueChangeMode.LAZY);
        field.setValueChangeTimeout(150);
        field.addValueChangeListener(event -> show(event.getValue()));
        // The text of the browser is sent with Enter, because the last letters may not be known here yet
        field.getElement().addEventListener("keydown", event -> {
            show(event.getEventData().get("element.value").asText());
            choose(marked);
        }).setFilter("event.key === 'Enter' && !event.isComposing").addEventData("element.value").preventDefault();
        field.getElement().addEventListener("keydown", event -> mark(marked + 1)).setFilter("event.key === 'ArrowDown'").preventDefault();
        field.getElement().addEventListener("keydown", event -> mark(marked - 1)).setFilter("event.key === 'ArrowUp'").preventDefault();
        field.getElement().executeJs("""
                const input = this.inputElement;
                input.setAttribute('role', 'combobox');
                input.setAttribute('aria-expanded', 'true');
                input.setAttribute('aria-controls', 'search-dialog-results');
                input.setAttribute('autocomplete', 'off');""");

        Button closeButton = new Button(VaadinIcon.CLOSE_SMALL.create(), event -> close());
        closeButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        closeButton.setAriaLabel("Close");
        Div head = new Div(field, closeButton);
        head.addClassName("search-dialog-head");

        results.setId("search-dialog-results");
        results.addClassName("search-dialog-results");
        results.getElement().setAttribute("role", "listbox");
        results.getElement().setAttribute("aria-label", "Results");

        Div hint = new Div("Enter opens the marked row. A key such as KAS-28 goes directly to the task. A text that ends with a question mark goes to the agent.");
        hint.addClassName("search-dialog-hint");
        Div content = new Div(head, results, hint);
        content.setId(ID_CONTENT);
        add(content);
        show("");
    }

    private void addGroup(String title) {
        Div group = new Div(title);
        group.addClassName("search-dialog-group");
        group.getElement().setAttribute("role", "presentation");
        results.add(group);
    }

    private void addNote(String text) {
        Div note = new Div(text);
        note.addClassName("search-dialog-note");
        results.add(note);
    }

    private void addRow(String id, VaadinIcon icon, Component name, String detail, Runnable action) {
        int position = rows.size();
        name.addClassName("search-dialog-name");
        Span detailSpan = new Span(detail);
        detailSpan.addClassName("search-dialog-detail");
        Component rowIcon = icon.create();
        rowIcon.getElement().setAttribute("aria-hidden", "true");
        Div row = new Div(rowIcon, name, detailSpan);
        row.setId(id);
        row.addClassName("search-dialog-row");
        row.getElement().setAttribute("role", "option");
        row.addClickListener(event -> choose(position));
        rows.add(new Row(row, action));
        results.add(row);
    }

    private void choose(int position) {
        if (position < rows.size()) {
            close();
            rows.get(position).action().run();
        }
    }

    private void mark(int position) {
        if (rows.isEmpty()) {
            return;
        }
        marked = Math.floorMod(position, rows.size());
        for (int i = 0; i < rows.size(); i++) {
            Div row = rows.get(i).component();
            row.setClassName("search-dialog-marked", i == marked);
            row.getElement().setAttribute("aria-selected", String.valueOf(i == marked));
        }
        Div row = rows.get(marked).component();
        row.getElement().executeJs("this.scrollIntoView({block: 'nearest'})");
        field.getElement().executeJs("this.inputElement.setAttribute('aria-activedescendant', $0)", row.getId().orElseThrow());
    }

    /**
     * Shows what can be done with a text.
     */
    private void show(String newText) {
        String text = newText.trim();
        if (text.equals(shownText)) {
            return;
        }
        shownText = text;
        results.removeAll();
        rows.clear();
        marked = 0;
        results.setVisible(!text.isEmpty());
        if (text.isEmpty()) {
            return;
        }
        boolean     question   = text.endsWith("?");
        String      searchText = question ? text.replaceAll("[?\\s]+$", "") : text;
        SearchWords words      = new SearchWords(searchText);

        addGroup("Go to");
        List<SearchResult> found = find(searchText);
        for (SearchResult result : found == null ? List.<SearchResult>of() : found) {
            addRow(ID_ROW_PREFIX + rows.size(), icon(result), highlight(result.name(), words), describe(result), () -> open.accept(result));
        }
        if (rows.isEmpty()) {
            addNote(found == null ? "The search does not work at the moment." : "Nothing has this name.");
        }
        int best = rows.isEmpty() ? -1 : 0;

        addGroup("Filter this page");
        if (filterBar == null) {
            addNote("This page cannot be filtered from here.");
        } else if (!words.isEmpty()) {
            PageFilter<?> filter = filterBar.getFilter();
            if (best < 0 && filter.countWithText(words) > 0) {
                best = rows.size();
            }
            addRow(ID_ROW_FILTER, VaadinIcon.SEARCH, new Span("Only " + filter.getPlural() + " with \"" + searchText + "\""),
                    filter.describeWithText(searchText), () -> filterBar.applyText(searchText));
            if (filterBar.hasAiFilter() && words.getWords().size() > 1) {
                if (best < 0) {
                    best = rows.size();
                }
                addRow(ID_ROW_AI, VaadinIcon.MAGIC, new Span("Let the AI find \"" + searchText + "\""), "Takes some seconds",
                        () -> filterBar.applyAi(searchText));
            }
        }

        addGroup("Ask the agent");
        if (best < 0 || question) {
            best = rows.size();
        }
        addRow(ID_ROW_ASK, VaadinIcon.COMMENT_ELLIPSIS_O, new Span("Ask \"" + text + "\""), "Opens the agent", () -> ask.accept(text));
        mark(best);
    }

    /**
     * Searches everything that the user may see.
     *
     * @return the results, or null if the search does not work
     */
    private List<SearchResult> find(String text) {
        try {
            return text.isEmpty() ? List.of() : finder.apply(text);
        } catch (RuntimeException e) {
            log.error("Search failed: {}", e.getMessage(), e);
            return null;
        }
    }

    private static String describe(SearchResult result) {
        String type = result.type().name().charAt(0) + result.type().name().substring(1).toLowerCase(Locale.ROOT);
        return type + (result.key() == null ? "" : " " + result.key()) + (result.place() == null ? "" : ", " + result.place());
    }

    private static VaadinIcon icon(SearchResult result) {
        return switch (result.type()) {
            case PRODUCT, VERSION, FEATURE -> VaadinIcon.CUBE;
            case SPRINT -> VaadinIcon.LINES;
            case STORY, TASK, MILESTONE -> VaadinIcon.CLIPBOARD_TEXT;
        };
    }

    /**
     * Shows the words of the user in bold letters.
     */
    static Span highlight(String name, SearchWords words) {
        String    lowerCase = name.toLowerCase(Locale.ROOT);
        boolean[] bold      = new boolean[name.length()];
        if (lowerCase.length() == name.length()) {
            for (String word : words.getWords()) {
                for (int start = lowerCase.indexOf(word); start >= 0; start = lowerCase.indexOf(word, start + word.length())) {
                    java.util.Arrays.fill(bold, start, start + word.length(), true);
                }
            }
        }
        Span result = new Span();
        for (int start = 0; start < name.length(); ) {
            int end = start;
            while (end < name.length() && bold[end] == bold[start]) {
                end++;
            }
            Span part = new Span(name.substring(start, end));
            part.setClassName("search-dialog-match", bold[start]);
            result.add(part);
            start = end;
        }
        return result;
    }

    private record Row(Div component, Runnable action) {
    }
}
