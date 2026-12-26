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

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBoxVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.popover.Popover;
import com.vaadin.flow.component.popover.PopoverPosition;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.textfield.TextFieldVariant;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.QueryParameters;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Shows the filters of a page as small labels that can be removed one by one, a button to add a filter, and how many
 * entries are visible. A page has at most one filter bar.
 *
 * @param <T> type of the entries that the page shows
 */
@Slf4j
public class FilterBar<T> extends Div {
    /** Opens the window to add a filter. */
    public static final String ID_ADD_BUTTON    = "filter-add-button";
    /** Lets the AI turn the text into a filter. */
    public static final String ID_AI_BUTTON     = "filter-ai-button";
    /** The whole bar. */
    public static final String ID_BAR           = "filter-bar";
    /** Prefix of the selection of a filter, followed by its name in the address. */
    public static final String ID_CHOICE_PREFIX = "filter-choice-";
    /** Removes all filters. */
    public static final String ID_CLEAR_BUTTON  = "filter-clear-button";
    /** How many entries are visible. */
    public static final String ID_COUNT         = "filter-count";
    /** Prefix of a label, followed by the name of the filter in the address and by its position. */
    public static final String ID_LABEL_PREFIX  = "filter-label-";
    /** The text that the entries must contain. */
    public static final String ID_TEXT          = "filter-text";
    /** The window with all filters. */
    public static final String ID_WINDOW        = "filter-window";

    private final Button                                               aiButton    = new Button("Let the AI find them", VaadinIcon.MAGIC.create());
    private       Function<String, Predicate<T>>                       aiFilter;
    private final Map<String, MultiSelectComboBox<PageFilter.Option>>  choiceBoxes = new LinkedHashMap<>();
    private final Button                                               clearButton = new Button("Clear all");
    private final Span                                                 count       = new Span();
    @Getter
    private final PageFilter<T>                                        filter;
    private final Span                                                 labels      = new Span();
    private       Runnable                                             onChange    = () -> { };
    private final TextField                                            textField   = new TextField();

    /**
     * Creates the bar.
     *
     * @param filter the filters of the page, with all choices
     */
    public FilterBar(PageFilter<T> filter) {
        this.filter = filter;
        setId(ID_BAR);
        addClassName("filter-bar");
        labels.addClassName("filter-labels");

        Button addButton = new Button("Filter", VaadinIcon.PLUS.create());
        addButton.setId(ID_ADD_BUTTON);
        addButton.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        addButton.addClassName("filter-add");

        clearButton.setId(ID_CLEAR_BUTTON);
        clearButton.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        clearButton.addClickListener(event -> {
            filter.clear();
            changed();
        });

        count.setId(ID_COUNT);
        count.addClassName("filter-count");
        count.getElement().setAttribute("role", "status");
        add(labels, addButton, count, clearButton, createWindow(addButton));
        refresh();
    }

    private Popover createWindow(Button addButton) {
        textField.setId(ID_TEXT);
        textField.setPlaceholder("Only " + filter.getPlural() + " with this text");
        textField.setAriaLabel("Only " + filter.getPlural() + " with this text");
        textField.setPrefixComponent(VaadinIcon.SEARCH.create());
        textField.setClearButtonVisible(true);
        textField.addThemeVariants(TextFieldVariant.LUMO_SMALL);
        textField.setWidthFull();
        textField.setValueChangeMode(ValueChangeMode.LAZY);
        textField.setValueChangeTimeout(200);
        textField.addValueChangeListener(event -> {
            if (event.isFromClient()) {
                applyText(event.getValue());
            }
        });

        aiButton.setId(ID_AI_BUTTON);
        aiButton.addThemeVariants(ButtonVariant.LUMO_SMALL);
        aiButton.setTooltipText("For a sentence such as \"end in April\"");
        aiButton.setVisible(false);
        aiButton.setDisableOnClick(true);
        aiButton.addClickListener(event -> {
            applyAi(textField.getValue());
            aiButton.setEnabled(true);
        });

        Div content = new Div(textField, aiButton);
        content.setId(ID_WINDOW);
        content.addClassName("filter-window");
        for (PageFilter.Choice<T> choice : filter.getChoices()) {
            MultiSelectComboBox<PageFilter.Option> box = new MultiSelectComboBox<>(choice.getTitle());
            box.setId(ID_CHOICE_PREFIX + choice.getKey());
            box.setItemLabelGenerator(PageFilter.Option::label);
            box.addThemeVariants(MultiSelectComboBoxVariant.LUMO_SMALL);
            box.setWidthFull();
            box.addValueChangeListener(event -> {
                if (event.isFromClient()) {
                    filter.setSelected(choice.getKey(), event.getValue().stream().map(PageFilter.Option::id).toList());
                    changed();
                }
            });
            choiceBoxes.put(choice.getKey(), box);
            content.add(box);
        }
        Popover window = new Popover(content);
        window.setTarget(addButton);
        window.setPosition(PopoverPosition.BOTTOM_START);
        window.setAriaLabel("Add a filter");
        window.setAutofocus(true);
        textField.addKeyDownListener(Key.ENTER, event -> window.close());
        return window;
    }

    /**
     * Shows only the entries that the AI finds. Tells the user if the AI does not work.
     *
     * @param sentence what the user wants to see
     */
    public void applyAi(String sentence) {
        String text = sentence == null ? "" : sentence.trim();
        if (aiFilter == null || text.isEmpty()) {
            return;
        }
        try {
            filter.setAi(text, aiFilter.apply(text));
        } catch (RuntimeException e) {
            log.error("AI filter for '{}' failed: {}", text, e.getMessage(), e);
            Notification.show("The AI filter did not work. The filters stay as they were.", 5000, Notification.Position.BOTTOM_END)
                    .addThemeVariants(NotificationVariant.LUMO_ERROR);
            return;
        }
        filter.setText(""); // the sentence itself is not part of the entries
        changed();
    }

    /**
     * Shows only the entries that contain a text.
     *
     * @param text the words, or an empty text to remove this filter
     */
    public void applyText(String text) {
        filter.setText(text);
        changed();
    }

    private void changed() {
        refresh();
        onChange.run();
    }

    private Span createLabel(String key, int position, VaadinIcon icon, String text, String description, Runnable remove) {
        Span name = new Span(text);
        name.addClassName("filter-label-text");
        Button removeButton = new Button(VaadinIcon.CLOSE_SMALL.create());
        removeButton.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ICON);
        removeButton.setAriaLabel("Remove the filter " + description);
        removeButton.addClickListener(event -> {
            remove.run();
            changed();
        });
        Span label = new Span();
        label.setId(ID_LABEL_PREFIX + key + "-" + position);
        label.addClassName("filter-label");
        label.setTitle(description);
        if (icon != null) {
            label.add(icon.create());
        }
        label.add(name, removeButton);
        return label;
    }

    /**
     * Tells if this page can use the AI to filter.
     *
     * @return true if {@link #setAiFilter} was called
     */
    public boolean hasAiFilter() {
        return aiFilter != null;
    }

    /** Shows the current filters and the number of visible entries. Call this after the entries have changed. */
    public void refresh() {
        labels.removeAll();
        for (PageFilter.Choice<T> choice : filter.getChoices()) {
            List<PageFilter.Option> selected = choice.getSelectedOptions();
            for (int i = 0; i < selected.size(); i++) {
                PageFilter.Option option = selected.get(i);
                labels.add(createLabel(choice.getKey(), i, null, option.name(), choice.getTitle() + ": " + option.label(), () -> {
                    Set<String> rest = new LinkedHashSet<>(filter.getSelected(choice.getKey()));
                    rest.remove(option.id());
                    filter.setSelected(choice.getKey(), rest);
                }));
            }
            MultiSelectComboBox<PageFilter.Option> box = choiceBoxes.get(choice.getKey());
            if (!box.getListDataView().getItems().toList().equals(choice.getOptions())) {
                box.setItems(choice.getOptions());
            }
            box.setValue(selected);
        }
        if (!filter.getText().isEmpty()) {
            labels.add(createLabel(PageFilter.TEXT_PARAMETER, 0, VaadinIcon.SEARCH, "\"" + filter.getText() + "\"",
                    "Text: " + filter.getText(), () -> filter.setText("")));
        }
        if (!filter.getAiSentence().isEmpty()) {
            labels.add(createLabel(PageFilter.AI_PARAMETER, 0, VaadinIcon.MAGIC, filter.getAiSentence(),
                    "Found by the AI: " + filter.getAiSentence(), filter::clearAi));
        }
        if (!textField.getValue().trim().equals(filter.getText())) {
            textField.setValue(filter.getText());
        }
        labels.setVisible(labels.getComponentCount() > 0);
        clearButton.setVisible(filter.isActive());
        count.setText(filter.describe());
    }

    /**
     * Sets how the AI turns a sentence into a filter. Without this, the page only offers the other filters.
     *
     * @param aiFilter makes a filter from a sentence, may throw a {@link RuntimeException}
     */
    public void setAiFilter(Function<String, Predicate<T>> aiFilter) {
        this.aiFilter = aiFilter;
        aiButton.setVisible(aiFilter != null);
    }

    /**
     * Sets what happens after the user has changed a filter.
     *
     * @param onChange shows the entries again
     */
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /**
     * Applies the AI sentence of a link. The page is shown first, because the AI needs some seconds.
     *
     * @param parameters the parameters of the address
     */
    public void applyAiFromLink(Map<String, List<String>> parameters) {
        List<String> sentences = parameters.get(PageFilter.AI_PARAMETER);
        if (sentences != null && !sentences.isEmpty() && !sentences.getFirst().isBlank() && aiFilter != null
                && !sentences.getFirst().equals(filter.getAiSentence())) {
            getElement().executeJs("return true").then(done -> applyAi(sentences.getFirst()));
        }
    }

    /**
     * Writes parameters into the address of the browser without loading the page again.
     *
     * @param route      the page
     * @param parameters the filters and other parameters of the page
     */
    public static void updateAddress(String route, Map<String, String> parameters) {
        String query = QueryParameters.simple(parameters).getQueryString();
        UI.getCurrent().getPage().getHistory().replaceState(null, route + (query.isEmpty() ? "" : "?" + query));
    }

    /**
     * Describes the filters for the agent.
     *
     * @return a sentence, or null without filters
     */
    public String describeForAgent() {
        if (!filter.isActive()) {
            return null;
        }
        List<String> parts = filter.getChoices().stream().filter(choice -> !choice.getSelectedOptions().isEmpty())
                .map(choice -> choice.getTitle() + ": " + choice.getSelectedOptions().stream().map(PageFilter.Option::label)
                        .collect(Collectors.joining(", "))).collect(Collectors.toCollection(ArrayList::new));
        if (!filter.getText().isEmpty()) {
            parts.add("text '" + filter.getText() + "'");
        }
        if (!filter.getAiSentence().isEmpty()) {
            parts.add("the sentence '" + filter.getAiSentence() + "'");
        }
        return "The page is filtered by " + String.join("; ", parts) + ". Visible are " + filter.describe() + ".";
    }
}
