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

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasComponents;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.shared.Registration;
import com.vaadin.flow.theme.lumo.LumoUtility;
import lombok.AccessLevel;
import lombok.Getter;

import java.time.Clock;
import java.util.ArrayList;

@Getter
public abstract class AbstractMainGrid<T> extends Main {
    private final ListDataProvider<T> dataProvider;
    private final Grid<T>             grid;
    private final VerticalLayout      gridPanelWrapper;
    @Getter(AccessLevel.NONE)
    private final VerticalLayout      pageContent;
    /** Button of the header that creates a new entry. */
    private       Button              createButton;
    private       SmartHeader         smartHeader;
    /**
     * Registration for the {@link ThemeChangedEvent} listener; removed in {@link #onDetach}.
     */
    private       Registration        themeChangedRegistration;

    public AbstractMainGrid(Clock clock) {
        setClassName("grid-wrapper");
        setSizeFull();
        addClassNames(LumoUtility.BoxSizing.BORDER, LumoUtility.Display.FLEX, LumoUtility.FlexDirection.COLUMN);
        this.getStyle().set("padding-left", "var(--lumo-space-m)");
        this.getStyle().set("padding-right", "var(--lumo-space-m)");

        pageContent = new VerticalLayout();
        pageContent.setPadding(false);
        pageContent.setSpacing(false);
        pageContent.setWidthFull();
        pageContent.getStyle().set("min-height", "0");
        Scroller pageScroller = new Scroller(pageContent);
        pageScroller.setScrollDirection(Scroller.ScrollDirection.VERTICAL);
        pageScroller.setSizeFull();
        pageScroller.getStyle().set("min-height", "0");
        super.add(pageScroller);

        grid         = new Grid<>();
        dataProvider = new ListDataProvider<T>(new ArrayList<>());
        grid.setDataProvider(dataProvider);
        grid.addThemeVariants(GridVariant.LUMO_COMPACT);
        grid.setWidthFull();
        grid.setAllRowsVisible(true);
//        grid.addThemeVariants(GridVariant.LUMO_NO_BORDER, GridVariant.LUMO_NO_ROW_BORDERS);
        gridPanelWrapper = new VerticalLayout();
        gridPanelWrapper.setPadding(false);
        gridPanelWrapper.setSpacing(false);
        gridPanelWrapper.setWidthFull();
        gridPanelWrapper.addClassName("grid-panel-wrapper");

        var innerWrapper = new VerticalLayout();
        innerWrapper.setPadding(false);
        innerWrapper.setSpacing(false);
        gridPanelWrapper.add(innerWrapper);

        var gridPanel = new VerticalLayout(grid);
        gridPanel.setPadding(false);
        gridPanel.setSpacing(false);
        gridPanel.setWidthFull();
        gridPanel.addClassName("grid-panel");

        innerWrapper.add(gridPanel);

        initGrid(clock);
    }

    /**
     * Adds view content inside the shared page scroller.
     *
     * @param components the components to add
     */
    @Override
    public void add(Component... components) {
        pageContent.add(components);
    }

    /**
     * Removes view content from inside the shared page scroller.
     *
     * @param components the components to remove
     */
    @Override
    public void remove(Component... components) {
        pageContent.remove(components);
    }

    /**
     * Creates the header of the page with a button for a new entry.
     *
     * @param title          title of the page
     * @param titleId        identifier of the title
     * @param createButtonId identifier of the button
     * @param create         opens the dialog for a new entry
     * @return the header
     */
    protected SmartHeader createSmartHeader(String title, String titleId, String createButtonId, Runnable create) {
        smartHeader = new SmartHeader(title, titleId, null);
        smartHeader.setId("page-layout");
        createButton = new Button("Create", new Icon(VaadinIcon.PLUS), event -> create.run());
        createButton.setId(createButtonId);
        createButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
        smartHeader.addActions(createButton);
        return smartHeader;
    }

    /**
     * Puts the table into a component that takes its place in the page.
     *
     * @param container shows the table as its first component
     */
    protected void wrapTable(HasComponents container) {
        pageContent.replace(gridPanelWrapper, (Component) container);
        container.addComponentAsFirst(gridPanelWrapper);
    }

    protected abstract void initGrid(Clock clock);

    /**
     * Subscribes to {@link ThemeChangedEvent} so that the grid's component renderers
     * are re-evaluated with the new theme (e.g. to swap light/dark avatar URLs).
     *
     * @param attachEvent the attach event
     */
    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        themeChangedRegistration = ComponentUtil.addListener(
                attachEvent.getUI(), ThemeChangedEvent.class,
                e -> {
                    getDataProvider().refreshAll();
                });
    }

    /**
     * Removes the {@link ThemeChangedEvent} subscription to prevent memory leaks.
     *
     * @param detachEvent the detach event
     */
    @Override
    protected void onDetach(DetachEvent detachEvent) {
        if (themeChangedRegistration != null) {
            themeChangedRegistration.remove();
            themeChangedRegistration = null;
        }
        super.onDetach(detachEvent);
    }

}
