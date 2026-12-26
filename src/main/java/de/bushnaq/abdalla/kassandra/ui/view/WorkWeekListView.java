/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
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

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.dto.WorkWeek;
import de.bushnaq.abdalla.kassandra.rest.api.WorkWeekApi;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.MenuSection;
import de.bushnaq.abdalla.kassandra.ui.component.EntityListPage;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.PageFilter;
import de.bushnaq.abdalla.kassandra.ui.dialog.ConfirmDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.WorkWeekDialog;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import jakarta.annotation.security.RolesAllowed;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Admin-only view for managing global work week definitions.
 * Allows admins to create, edit and delete work weeks that can then be assigned to users.
 */
@Route(value = "work-week-list", layout = MainLayout.class)
@PageTitle("Work weeks")
@RolesAllowed("ADMIN")
public class WorkWeekListView extends EntityListPage<WorkWeek> {
    public static final String      CREATE_BUTTON             = "create-work-week-button";
    public static final String      GRID                      = "work-week-grid";
    public static final String      GRID_CANNOT_DELETE_BUTTON = "work-week-cannot-delete-ok-button";
    /** Prefix of the menu entry that deletes a work week. */
    public static final String      GRID_DELETE_BUTTON_PREFIX = "work-week-delete-button-";
    /** Prefix of the menu entry that edits a work week. */
    public static final String      GRID_EDIT_BUTTON_PREFIX   = "work-week-edit-button-";
    /** Prefix of the button that opens the menu of a work week. */
    public static final String      GRID_MENU_BUTTON_PREFIX   = "work-week-menu-button-";
    public static final String      GRID_NAME_PREFIX          = "work-week-name-";
    public static final String      GRID_USER_COUNT_PREFIX    = "work-week-user-count-";
    /** Identifier of the page help button. */
    public static final String      HELP_BUTTON_ID            = "work-week-help-button";
    public static final String      PAGE_TITLE                = "work-week-page-title";
    public static final String      ROUTE                     = "work-week-list";
    private final       WorkWeekApi workWeekApi;

    /**
     * Constructs the view.
     *
     * @param workWeekApi     REST client for work weeks
     * @param clock           application clock
     * @param aiFilterService AI filter service
     */
    public WorkWeekListView(WorkWeekApi workWeekApi, Clock clock, AiFilterService aiFilterService) {
        super(clock, "Work weeks", new PageFilter<>("work week", "work weeks", workWeek -> workWeek.getName() + " "
                + Objects.toString(workWeek.getDescription(), "") + " " + workWeek.describeDays() + " " + workWeek.describeHours()));
        this.workWeekApi = workWeekApi;
        createHeader(MenuSection.PEOPLE.getTitle(), PAGE_TITLE, "Work week", CREATE_BUTTON, () -> openDialog(null),
                aiFilterService, "WorkWeek", new HelpDrawer("Work Weeks", "help/work-week-list.md", true), HELP_BUTTON_ID);
    }

    private void confirmDelete(WorkWeek workWeek) {
        if (workWeek.getUserCount() > 0) {
            // Show an informational dialog explaining why deletion is not possible
            int count = workWeek.getUserCount();
            String message = "Cannot delete work week \"" + workWeek.getName() + "\": it is used by "
                    + count + (count == 1 ? " person." : " people.")
                    + " Give them another work week first.";
            Dialog infoDialog = new Dialog();
            infoDialog.setWidth("480px");
            infoDialog.getHeader().add(VaadinUtil.createDialogHeader("Cannot Delete", VaadinIcon.WARNING));
            VerticalLayout layout =
                    new VerticalLayout();
            layout.setPadding(false);
            layout.setSpacing(true);
            layout.add(new Span(message));
            Button okButton =
                    new Button("OK",
                            new Icon(VaadinIcon.CHECK));
            okButton.setId(GRID_CANNOT_DELETE_BUTTON);
            okButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            okButton.addClickListener(e -> infoDialog.close());
            layout.add(okButton);
            infoDialog.add(layout);
            infoDialog.open();
            return;
        }
        ConfirmDialog dialog = new ConfirmDialog("Confirm Delete",
                "Are you sure you want to delete work week \"" + workWeek.getName() + "\"?",
                "Delete",
                () -> {
                    try {
                        workWeekApi.deleteById(workWeek.getId());
                        refresh();
                    } catch (Exception ex) {
                        Notification notification =
                                Notification.show(
                                        "Failed to delete: " + ex.getMessage(), 3000,
                                        Notification.Position.MIDDLE);
                        notification.addThemeVariants(NotificationVariant.LUMO_ERROR);
                    }
                });
        dialog.open();
    }

    @Override
    protected void initGrid(Clock clock) {
        Grid<WorkWeek> grid = getGrid();
        grid.setId(GRID);
        styleTable(grid);
        grid.addItemClickListener(event -> openDialog(event.getItem()));
        grid.addComponentColumn(workWeek -> createName(null, GRID_NAME_PREFIX + workWeek.getName(), workWeek.getName()))
                .setHeader("Name").setWidth("180px").setFlexGrow(2).setTooltipGenerator(WorkWeek::getDescription)
                .setComparator(Comparator.comparing(WorkWeek::getName, String.CASE_INSENSITIVE_ORDER));
        grid.addColumn(WorkWeek::describeDays).setHeader("Working days").setSortable(true).setWidth("180px").setFlexGrow(2);
        grid.addColumn(WorkWeek::describeHours).setHeader("Hours").setSortable(true).setWidth("180px").setFlexGrow(1);
        grid.addComponentColumn(workWeek -> {
            int  count = workWeek.getUserCount();
            Span users = new Span(count == 0 ? "Nobody" : count + (count == 1 ? " person" : " people"));
            users.setId(GRID_USER_COUNT_PREFIX + workWeek.getName());
            return users;
        }).setHeader("Used by").setWidth("130px").setFlexGrow(0).setComparator(Comparator.comparingInt(WorkWeek::getUserCount));
        addRowMenu(grid, GRID_MENU_BUTTON_PREFIX, WorkWeek::getName, (menu, workWeek) -> {
            menu.addItem("Edit", GRID_EDIT_BUTTON_PREFIX + workWeek.getName(), () -> openDialog(workWeek));
            menu.addItem("Delete", GRID_DELETE_BUTTON_PREFIX + workWeek.getName(), () -> confirmDelete(workWeek));
        });
    }

    @Override
    protected List<WorkWeek> loadEntries() {
        return workWeekApi.getAll().stream().sorted(Comparator.comparing(WorkWeek::getName, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private void openDialog(WorkWeek workWeek) {
        new WorkWeekDialog(workWeek, workWeekApi, this::refresh).open();
    }
}
