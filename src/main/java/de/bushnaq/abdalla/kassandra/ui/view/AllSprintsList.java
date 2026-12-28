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
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.Version;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.CloseSprintDialogOpener;
import de.bushnaq.abdalla.kassandra.ui.component.SprintMenuGroup;
import de.bushnaq.abdalla.kassandra.ui.component.EntityListPage;
import de.bushnaq.abdalla.kassandra.ui.dialog.ConfirmDialog;
import jakarta.annotation.security.PermitAll;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * The list of all sprints, to compare, edit and delete them.
 */
@Route(value = AllSprintsList.ROUTE, layout = MainLayout.class)
@PageTitle("All sprints")
@PermitAll
public class AllSprintsList extends AbstractSprintsPage {
    /** Address of the page. */
    public static final String ROUTE                            = "all-sprints-list";
    /** Prefix of the menu entry that closes a running sprint. */
    public static final String SPRINT_GRID_CLOSE_BUTTON_PREFIX  = "sprint-grid-close-button-";
    /** Prefix of the menu entry that opens a closed sprint again. */
    public static final String SPRINT_GRID_REOPEN_BUTTON_PREFIX = "sprint-grid-reopen-button-";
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

    @Autowired
    private CloseSprintDialogOpener closeSprintDialogOpener;

    public AllSprintsList(Clock clock) {
        super(clock, "the list of all sprints");
        add(getGridPanelWrapper());
    }

    private void confirmDelete(Sprint sprint) {
        new ConfirmDialog("Confirm delete", "Are you sure you want to delete sprint \"" + sprint.getName() + "\"?", "Delete", () -> {
            sprintApi.deleteById(sprint.getId());
            refresh();
            refreshUndoRedoToolbar();
            Notification.show("Sprint deleted", 3000, Notification.Position.BOTTOM_END);
        }).open();
    }

    private static Div createName(Sprint sprint) {
        return EntityListPage.createName(sprint.getAvatarUrl(UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK)),
                SPRINT_GRID_NAME_PREFIX + sprint.getName(), sprint.getName());
    }

    private static String formatDay(LocalDateTime day) {
        return day == null ? "" : SprintKeyNumbers.formatDay(day, ParameterOptions.getLocalNow());
    }

    @Override
    protected void initGrid(Clock clock) {
        Grid<Sprint> grid = getGrid();
        grid.setId(SPRINT_GRID);
        EntityListPage.styleTable(grid);
        grid.addItemClickListener(event -> openSprint(event.getItem()));
        grid.addComponentColumn(AllSprintsList::createName).setHeader("Sprint").setWidth("150px").setFlexGrow(2)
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
        EntityListPage.addRowMenu(grid, SPRINT_GRID_MENU_BUTTON_PREFIX, Sprint::getName, (menu, sprint) -> {
            menu.addItem("Open the plan", SPRINT_GRID_CONFIG_BUTTON_PREFIX + sprint.getName(),
                    () -> UI.getCurrent().navigate(SprintPlan.class, QueryParameters.of("sprint", sprint.getId().toString())));
            menu.addItem("Edit", SPRINT_GRID_EDIT_BUTTON_PREFIX + sprint.getName(), () -> openSprintDialog(sprint));
            if (sprint.getStatus() == Status.STARTED) {
                menu.addItem("Close sprint", SPRINT_GRID_CLOSE_BUTTON_PREFIX + sprint.getName(),
                        () -> closeSprintDialogOpener.open(sprint.getId(), () -> openSprintOverview(sprint)));
            } else if (sprint.isClosed()) {
                menu.addItem("Open again", SPRINT_GRID_REOPEN_BUTTON_PREFIX + sprint.getName(),
                        () -> closeSprintDialogOpener.confirmReopen(sprint, () -> openSprintOverview(sprint)));
            }
            menu.addItem("Delete", SPRINT_GRID_DELETE_BUTTON_PREFIX + sprint.getName(), () -> confirmDelete(sprint));
        });
    }

    private static void openSprintOverview(Sprint sprint) {
        UI.getCurrent().navigate(SprintOverview.class, QueryParameters.of("sprint", sprint.getId().toString()));
    }

    @Override
    protected void showSprints(List<Sprint> sprints) {
        getGridPanelWrapper().setVisible(!getAllSprints().isEmpty());
        getDataProvider().getItems().clear();
        getDataProvider().getItems().addAll(sprints);
        getDataProvider().refreshAll();
    }
}
