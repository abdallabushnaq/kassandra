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
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.dto.OffDay;
import de.bushnaq.abdalla.kassandra.dto.OffDayType;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.rest.api.OffDayApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.OffDaysCalendarComponent;
import de.bushnaq.abdalla.kassandra.ui.component.PageFilter;
import de.bushnaq.abdalla.kassandra.ui.component.UserEntryListPage;
import de.bushnaq.abdalla.kassandra.ui.dialog.OffDayDialog;
import jakarta.annotation.security.PermitAll;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Route(value = "offday/:user-email?", layout = MainLayout.class)
@PageTitle("User Off Days")
@PermitAll
public class OffDayListView extends UserEntryListPage<OffDay> {
    public static final String CREATE_OFFDAY_BUTTON             = "create-offday-button";
    /** Identifier of the page help button. */
    public static final String HELP_BUTTON_ID                   = "offday-help-button";
    public static final String OFFDAY_GRID                      = "offday-grid";
    /** Prefix of the menu entry that deletes a row. */
    public static final String OFFDAY_GRID_DELETE_BUTTON_PREFIX = "offday-delete-button-";
    /** Prefix of the menu entry that edits a row. */
    public static final String OFFDAY_GRID_EDIT_BUTTON_PREFIX   = "offday-edit-button-";
    public static final String OFFDAY_GRID_END_DATE_PREFIX      = "offday-end-";
    /** Prefix of the button that opens the menu of a row, followed by the first day. */
    public static final String OFFDAY_GRID_MENU_BUTTON_PREFIX   = "offday-menu-button-";
    public static final String OFFDAY_GRID_START_DATE_PREFIX    = "offday-start-";
    public static final String OFFDAY_GRID_TYPE_PREFIX          = "offday-type-";
    public static final String OFFDAY_LIST_PAGE_TITLE           = "offday-page-title";
    public static final String ROUTE                            = "offday";
    private final OffDaysCalendarComponent calendar;
    private final OffDayApi offDayApi;

    public OffDayListView(OffDayApi offDayApi, UserApi userApi, Clock clock, AiFilterService aiFilterService) {
        super(clock, "User Off Days", new PageFilter<>("absence", "absences", offDay -> formatDay(offDay.getFirstDay()) + " " + formatDay(offDay.getLastDay()) + " " + describeType(offDay.getType())), userApi);
        this.offDayApi = offDayApi;
        addChoice("type", "Type", offDay -> describeType(offDay.getType()));
        createHeader(TITLE, OFFDAY_LIST_PAGE_TITLE, "Absence", CREATE_OFFDAY_BUTTON, () -> openDialog(null), aiFilterService,
                "OffDay", new HelpDrawer("Off Days", "help/off-day-list.md", true), HELP_BUTTON_ID);
        calendar = new OffDaysCalendarComponent(null, ParameterOptions.getLocalNow().getYear(), this::editDay);
        calendar.setYearChangeHandler(year -> refresh());
        addCalendar(calendar, calendar::updateCalendar);
    }

    private static Span createText(String id, String text) {
        Span span = new Span(text);
        span.setId(id);
        return span;
    }

    /**
     * Names the type of an absence.
     *
     * @param type the type
     * @return for example "Sick leave"
     */
    public static String describeType(OffDayType type) {
        return switch (type) {
            case VACATION -> "Vacation";
            case SICK -> "Sick leave";
            case TRIP -> "Business trip";
            case HOLIDAY -> "Holiday";
            case AWAY -> "Away";
            case AWAY_UNPLANNED -> "Away, unplanned";
        };
    }

    /** Edits the absence on a day of the calendar. */
    private void editDay(LocalDate day) {
        getCurrentUser().getOffDays().stream().filter(offDay -> !day.isBefore(offDay.getFirstDay()) && !day.isAfter(offDay.getLastDay()))
                .findFirst().ifPresent(this::openDialog);
    }

    /** Only the absences of the year that the calendar shows. */
    @Override
    protected List<OffDay> getEntries(User user) {
        int year = calendar.getCurrentYear();
        return user.getOffDays().stream().filter(offDay -> offDay.getFirstDay().getYear() <= year && offDay.getLastDay().getYear() >= year).toList();
    }

    @Override
    protected LocalDate getStart(OffDay offDay) {
        return offDay.getFirstDay();
    }

    @Override
    protected void initGrid(Clock clock) {
        Grid<OffDay> grid = getGrid();
        grid.setId(OFFDAY_GRID);
        styleTable(grid);
        grid.addComponentColumn(offDay -> createName(null, OFFDAY_GRID_START_DATE_PREFIX + offDay.getFirstDay(), formatDay(offDay.getFirstDay())))
                .setHeader("First day").setWidth("150px").setFlexGrow(1).setComparator(Comparator.comparing(OffDay::getFirstDay));
        grid.addComponentColumn(offDay -> createText(OFFDAY_GRID_END_DATE_PREFIX + offDay.getFirstDay(), formatDay(offDay.getLastDay())))
                .setHeader("Last day").setWidth("150px").setFlexGrow(1).setComparator(Comparator.comparing(OffDay::getLastDay));
        grid.addComponentColumn(offDay -> createText(OFFDAY_GRID_TYPE_PREFIX + offDay.getFirstDay(), describeType(offDay.getType())))
                .setHeader("Type").setWidth("120px").setFlexGrow(1).setComparator(Comparator.comparing(offDay -> describeType(offDay.getType())));
        addEditMenu(OFFDAY_GRID_MENU_BUTTON_PREFIX, OFFDAY_GRID_EDIT_BUTTON_PREFIX, OFFDAY_GRID_DELETE_BUTTON_PREFIX,
                OffDay::getFirstDay, this::openDialog, offDay -> offDayApi.deleteById(getCurrentUser().getId(), offDay.getId()), offDay -> null);
    }

    private void openDialog(OffDay offDay) {
        new OffDayDialog(offDay, getCurrentUser(), offDayApi, this::refresh).open();
    }
}
