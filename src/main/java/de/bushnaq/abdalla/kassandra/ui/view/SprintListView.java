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

package de.bushnaq.abdalla.kassandra.ui.view;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Version;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.ButtonMenu;
import de.bushnaq.abdalla.kassandra.ui.component.SprintMenuGroup;
import de.bushnaq.abdalla.kassandra.ui.dialog.ConfirmDialog;
import jakarta.annotation.security.PermitAll;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * The list of all sprints, to compare, edit and delete them.
 */
@Route(value = "sprint-list", layout = MainLayout.class)
@PageTitle("All sprints")
@PermitAll
public class SprintListView extends AbstractSprintsPage {
    public static final String SPRINT_GRID                      = "sprint-grid";
    /** Prefix of the menu entry that opens the plan. */
    public static final String SPRINT_GRID_CONFIG_BUTTON_PREFIX = "sprint-grid-config-button-";
    /** Prefix of the menu entry that deletes a sprint. */
    public static final String SPRINT_GRID_DELETE_BUTTON_PREFIX = "sprint-grid-delete-button-";
    /** Prefix of the menu entry that edits a sprint. */
    public static final String SPRINT_GRID_EDIT_BUTTON_PREFIX   = "sprint-grid-edit-button-";
    /** Prefix of the button that opens the menu of a sprint. */
    public static final String SPRINT_GRID_MENU_BUTTON_PREFIX   = "sprint-grid-menu-button-";
    public static final String SPRINT_GRID_NAME_PREFIX          = "sprint-grid-name-";

    public SprintListView(Clock clock) {
        super(clock, "the list of all sprints");
        add(getGridPanelWrapper());
    }

    private void confirmDelete(Sprint sprint) {
        new ConfirmDialog("Confirm Delete", "Are you sure you want to delete sprint \"" + sprint.getName() + "\"?", "Delete", () -> {
            sprintApi.deleteById(sprint.getId());
            refresh();
            refreshUndoRedoToolbar();
            Notification.show("Sprint deleted", 3000, Notification.Position.BOTTOM_END);
        }).open();
    }

    private static Div createName(Sprint sprint) {
        Image picture = new Image(sprint.getAvatarUrl(UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK)), "");
        Span  name    = new Span(sprint.getName());
        name.setId(SPRINT_GRID_NAME_PREFIX + sprint.getName());
        Div cell = new Div(picture, name);
        cell.addClassName("sprints-name");
        return cell;
    }

    private static String formatDay(LocalDateTime day) {
        return day == null ? "" : SprintKeyNumbers.formatDay(day, ParameterOptions.getLocalNow());
    }

    @Override
    protected void initGrid(Clock clock) {
        Grid<Sprint> grid = getGrid();
        grid.setId(SPRINT_GRID);
        grid.addClassName("sprints-table");
        grid.addThemeVariants(GridVariant.LUMO_NO_BORDER);
        grid.addItemClickListener(event -> openSprint(event.getItem()));
        grid.addComponentColumn(SprintListView::createName).setHeader("Sprint").setWidth("150px").setFlexGrow(2)
                .setComparator(Comparator.comparing(Sprint::getName, String.CASE_INSENSITIVE_ORDER));
        grid.addColumn(sprint -> getProduct(sprint).map(Product::getName).orElse("")).setHeader("Product").setSortable(true);
        grid.addColumn(sprint -> getVersion(sprint).map(Version::getName).orElse("")).setHeader("Version").setSortable(true)
                .setWidth("90px").setFlexGrow(0);
        grid.addColumn(sprint -> getFeature(sprint).map(Feature::getName).orElse("")).setHeader("Feature").setSortable(true).setFlexGrow(2);
        grid.addColumn(sprint -> getStatusName(getShownStatus(sprint))).setHeader("Status").setWidth("110px").setFlexGrow(0)
                .setComparator(Comparator.comparing(AbstractSprintsPage::getShownStatus));
        grid.addColumn(sprint -> formatDay(sprint.getStart())).setHeader("Start").setWidth("130px").setFlexGrow(0)
                .setComparator(Comparator.comparing(Sprint::getStart, Comparator.nullsLast(Comparator.naturalOrder())));
        grid.addColumn(sprint -> formatDay(sprint.getEnd())).setHeader("Planned end").setWidth("130px").setFlexGrow(0)
                .setComparator(Comparator.comparing(Sprint::getEnd, Comparator.nullsLast(Comparator.naturalOrder())));
        grid.addComponentColumn(AbstractSprintsPage::createDoneBar).setHeader("Done").setWidth("150px").setFlexGrow(0)
                .setComparator(Comparator.comparingDouble(SprintMenuGroup::progress));
        grid.addComponentColumn(sprint -> {
            Button button = new Button(VaadinIcon.ELLIPSIS_DOTS_H.create());
            button.setId(SPRINT_GRID_MENU_BUTTON_PREFIX + sprint.getName());
            button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            button.setAriaLabel("More for " + sprint.getName());
            button.addClickListener(event -> openRowMenu(button, sprint));
            return button;
        }).setWidth("60px").setFlexGrow(0);
    }

    private void openRowMenu(Button button, Sprint sprint) {
        ButtonMenu menu = new ButtonMenu(button, "More for " + sprint.getName());
        menu.addItem("Open the plan", SPRINT_GRID_CONFIG_BUTTON_PREFIX + sprint.getName(),
                () -> UI.getCurrent().navigate(Backlog.class, QueryParameters.of("sprint", sprint.getId().toString())));
        menu.addItem("Edit", SPRINT_GRID_EDIT_BUTTON_PREFIX + sprint.getName(), () -> openSprintDialog(sprint));
        menu.addItem("Delete", SPRINT_GRID_DELETE_BUTTON_PREFIX + sprint.getName(), () -> confirmDelete(sprint));
        menu.openOnce();
    }

    @Override
    protected void showSprints(List<Sprint> sprints) {
        getDataProvider().getItems().clear();
        getDataProvider().getItems().addAll(sprints);
        getDataProvider().refreshAll();
    }
}
