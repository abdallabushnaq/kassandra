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

import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.dto.Availability;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.rest.api.AvailabilityApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.AvailabilityCalendarComponent;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.PageFilter;
import de.bushnaq.abdalla.kassandra.ui.component.UserEntryListPage;
import de.bushnaq.abdalla.kassandra.ui.dialog.AvailabilityDialog;
import jakarta.annotation.security.PermitAll;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Route(value = "availability/:user-email?", layout = MainLayout.class)
@PageTitle("User Availability")
@PermitAll
public class AvailabilityListView extends UserEntryListPage<Availability> {
    public static final String AVAILABILITY_GRID                      = "availability-grid";
    /** Prefix of the menu entry that deletes a row. */
    public static final String AVAILABILITY_GRID_DELETE_BUTTON_PREFIX = "availability-delete-button-";
    /** Prefix of the menu entry that edits a row. */
    public static final String AVAILABILITY_GRID_EDIT_BUTTON_PREFIX   = "availability-edit-button-";
    /** Prefix of the button that opens the menu of a row, followed by the first day. */
    public static final String AVAILABILITY_GRID_MENU_BUTTON_PREFIX   = "availability-menu-button-";
    public static final String AVAILABILITY_GRID_START_DATE_PREFIX    = "availability-start-";
    public static final String AVAILABILITY_LIST_PAGE_TITLE           = "availability-page-title";
    public static final String CREATE_AVAILABILITY_BUTTON             = "create-availability-button";
    /** Identifier of the page help button. */
    public static final String HELP_BUTTON_ID                         = "availability-help-button";
    public static final String ROUTE                                  = "availability";
    private final AvailabilityApi availabilityApi;

    public AvailabilityListView(AvailabilityApi availabilityApi, UserApi userApi, Clock clock, AiFilterService aiFilterService) {
        super(clock, "User Availability", new PageFilter<>("entry", "entries", entry -> formatDay(entry.getStart()) + " " + formatShare(entry)), userApi);
        this.availabilityApi = availabilityApi;
        createHeader(TITLE, AVAILABILITY_LIST_PAGE_TITLE, "Availability", CREATE_AVAILABILITY_BUTTON, () -> openDialog(null), aiFilterService,
                "Availability", new HelpDrawer("Availability", "help/availability-list.md", true), HELP_BUTTON_ID);
        AvailabilityCalendarComponent calendar = new AvailabilityCalendarComponent(null, ParameterOptions.getLocalNow().getYear(), this::editDay);
        calendar.setYearChangeHandler(year -> refresh());
        addCalendar(calendar, user -> calendar.updateCalendar(user, user.getAvailabilities().stream()
                .sorted(Comparator.comparing(Availability::getStart).reversed()).toList()));
    }

    /** Edits the entry that applies to a day of the calendar. */
    private void editDay(LocalDate day) {
        getCurrentUser().getAvailabilities().stream().filter(entry -> !entry.getStart().isAfter(day))
                .max(Comparator.comparing(Availability::getStart)).ifPresent(this::openDialog);
    }

    private static String formatShare(Availability entry) {
        return Math.round(entry.getAvailability() * 100) + "%";
    }

    @Override
    protected List<Availability> getEntries(User user) {
        return user.getAvailabilities();
    }

    @Override
    protected LocalDate getStart(Availability entry) {
        return entry.getStart();
    }

    @Override
    protected void initGrid(Clock clock) {
        Grid<Availability> grid = getGrid();
        grid.setId(AVAILABILITY_GRID);
        styleTable(grid);
        grid.addComponentColumn(entry -> createName(null, AVAILABILITY_GRID_START_DATE_PREFIX + entry.getStart(), formatDay(entry.getStart())))
                .setHeader("From").setWidth("150px").setFlexGrow(1).setComparator(Comparator.comparing(Availability::getStart));
        grid.addColumn(AvailabilityListView::formatShare).setHeader("Availability").setWidth("110px").setFlexGrow(1)
                .setComparator(Comparator.comparingDouble(Availability::getAvailability));
        addEditMenu(AVAILABILITY_GRID_MENU_BUTTON_PREFIX, AVAILABILITY_GRID_EDIT_BUTTON_PREFIX, AVAILABILITY_GRID_DELETE_BUTTON_PREFIX,
                Availability::getStart, this::openDialog, entry -> availabilityApi.deleteById(getCurrentUser().getId(), entry.getId()),
                entry -> getDataProvider().getItems().size() <= 1 ? "Everybody needs at least one availability" : null);
    }

    private void openDialog(Availability entry) {
        new AvailabilityDialog(entry, getCurrentUser(), availabilityApi, this::refresh).open();
    }
}
