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
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.router.AfterNavigationEvent;
import com.vaadin.flow.router.AfterNavigationObserver;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * A page with one table in the common style of all lists: filters above the table, no internal identifiers, and a menu
 * with the actions at the end of each row.
 *
 * @param <T> type of the rows
 */
public abstract class EntityListPage<T> extends AbstractMainGrid<T> implements AfterNavigationObserver, FilterablePage {
    /** Address of the page without its parameters. It can contain the user whose entries are shown. */
    private       String                           address;
    private final String                           breadcrumb;
    private final Map<String, Function<T, String>> choiceValues = new LinkedHashMap<>();
    private final PageFilter<T>                    filter;
    private       FilterBar<T>                     filterBar;

    /**
     * Creates the table. The page then calls {@link #createHeader}.
     *
     * @param clock      clock of the application
     * @param breadcrumb name of the page in the path at the top
     * @param filter     the filters of the page
     */
    protected EntityListPage(Clock clock, String breadcrumb, PageFilter<T> filter) {
        super(clock);
        this.breadcrumb = breadcrumb;
        this.filter     = filter;
        addClassName("list-page");
    }

    /**
     * Adds a filter with the values that the rows have.
     *
     * @param key     its name in the address
     * @param title   its name for the user
     * @param valueOf the value of a row as the user sees it, or an empty text
     */
    protected void addChoice(String key, String title, Function<T, String> valueOf) {
        choiceValues.put(key, valueOf);
        filter.addChoice(key, title, valueOf);
    }

    /**
     * Adds the menu at the end of each row.
     *
     * @param grid     the table
     * @param idPrefix prefix of the button, followed by the name of the row
     * @param name     names a row
     * @param addItems fills the menu of a row
     * @param <E>      type of the rows
     */
    public static <E> void addRowMenu(Grid<E> grid, String idPrefix, Function<E, String> name, BiConsumer<ButtonMenu, E> addItems) {
        addRowMenu(grid, row -> idPrefix + name.apply(row), name, addItems);
    }

    /**
     * Adds the menu at the end of each row.
     *
     * @param grid     the table
     * @param id       identifier of the button of a row
     * @param name     names a row
     * @param addItems fills the menu of a row
     * @param <E>      type of the rows
     */
    public static <E> void addRowMenu(Grid<E> grid, Function<E, String> id, Function<E, String> name, BiConsumer<ButtonMenu, E> addItems) {
        grid.addComponentColumn(row -> {
            Button button = new Button(VaadinIcon.ELLIPSIS_DOTS_H.create());
            button.setId(id.apply(row));
            button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            button.setAriaLabel("More for " + name.apply(row));
            button.addClickListener(event -> {
                ButtonMenu menu = new ButtonMenu(button, "More for " + name.apply(row));
                addItems.accept(menu, row);
                menu.openOnce();
            });
            return button;
        }).setWidth("60px").setFlexGrow(0);
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        MainLayout.findParent(this).filter(MainLayout.class::isInstance).map(MainLayout.class::cast).ifPresent(mainLayout -> {
            mainLayout.getChatAgentPanel().setOnAiReply(this::refresh);
            mainLayout.getBreadcrumbs().clear();
            mainLayout.getBreadcrumbs().addItem(breadcrumb, getClass());
        });
        address = event.getLocation().getPath();
        loadRows();
        filter.clear();
        filter.readParameters(event.getLocation().getQueryParameters().getParameters());
        showRows();
        filterBar.applyAiFromLink(event.getLocation().getQueryParameters().getParameters());
    }

    /**
     * Creates the title, the filters, the button for a new entry and the help.
     *
     * @param title           title of the page
     * @param titleId         identifier of the title
     * @param addText         text of the button for a new entry
     * @param addButtonId     identifier of the button
     * @param add             opens the dialog for a new entry
     * @param aiFilterService turns a sentence into a filter
     * @param entityType      name of the rows for the AI
     * @param helpDrawer      help of the page
     * @param helpButtonId    identifier of the help button
     */
    protected void createHeader(String title, String titleId, String addText, String addButtonId, Runnable add,
                                AiFilterService aiFilterService, String entityType, HelpDrawer helpDrawer, String helpButtonId) {
        SmartHeader header = createSmartHeader(title, titleId, addButtonId, add);
        getCreateButton().setText(addText);
        filter.setEntries(getDataProvider().getItems());
        filterBar = new FilterBar<>(filter);
        filterBar.setAiFilter(sentence -> AiRowFilter.create(aiFilterService, entityType, getDataProvider().getItems(), sentence));
        filterBar.setOnChange(() -> {
            FilterBar.updateAddress(address, filter.toParameters());
            showRows();
        });
        header.setSearch(filterBar);
        header.setHelpButton(helpDrawer.createToggleButton(helpButtonId));
        add(header, getGridPanelWrapper(), helpDrawer);
    }

    /**
     * Creates the first cell of a row.
     *
     * @param picture address of the picture, or null
     * @param id      identifier of the name
     * @param text    the name
     * @return the cell
     */
    public static Div createName(String picture, String id, String text) {
        Div cell = new Div();
        cell.addClassName("list-name");
        if (picture != null) {
            cell.add(new Image(picture, ""));
        }
        Span name = new Span(text);
        name.setId(id);
        cell.add(name);
        return cell;
    }

    @Override
    public FilterBar<?> getFilterBar() {
        return filterBar;
    }

    protected static boolean isDark() {
        return UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK);
    }

    private void loadRows() {
        List<T> rows = new ArrayList<>(loadEntries());
        getDataProvider().getItems().clear();
        getDataProvider().getItems().addAll(rows);
        choiceValues.forEach((key, valueOf) -> filter.setOptions(key, rows.stream().map(valueOf).filter(Objects::nonNull)
                .filter(value -> !value.isBlank()).distinct().sorted(Comparator.comparing(Function.identity(), String.CASE_INSENSITIVE_ORDER))
                .map(value -> new PageFilter.Option(value, value)).toList()));
    }

    /**
     * Loads all rows, without a filter.
     *
     * @return the rows
     */
    protected abstract List<T> loadEntries();

    /** Loads the rows again and keeps the filters. */
    protected void refresh() {
        loadRows();
        showRows();
        getUI().ifPresent(UI::push);
    }

    private void showRows() {
        filterBar.refresh();
        getDataProvider().setFilter(filter::test);
        getDataProvider().refreshAll();
        MainLayout.findParent(this).filter(MainLayout.class::isInstance).map(MainLayout.class::cast)
                .ifPresent(mainLayout -> mainLayout.setFilterContext(filterBar.describeForAgent()));
    }

    /**
     * Gives a table the common style of all lists.
     *
     * @param grid the table
     */
    public static void styleTable(Grid<?> grid) {
        grid.addClassName("list-table");
        grid.addThemeVariants(GridVariant.LUMO_NO_BORDER);
    }
}
