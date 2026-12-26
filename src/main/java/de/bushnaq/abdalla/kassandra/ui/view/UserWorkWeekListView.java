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
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.dto.UserWorkWeek;
import de.bushnaq.abdalla.kassandra.dto.WorkWeek;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserWorkWeekApi;
import de.bushnaq.abdalla.kassandra.rest.api.WorkWeekApi;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.OffDaysCalendarComponent;
import de.bushnaq.abdalla.kassandra.ui.component.PageFilter;
import de.bushnaq.abdalla.kassandra.ui.component.UserEntryListPage;
import de.bushnaq.abdalla.kassandra.ui.dialog.UserWorkWeekDialog;
import jakarta.annotation.security.PermitAll;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** The work weeks of one user, each from its first day on. */
@Route(value = "user-work-week/:user-email?", layout = MainLayout.class)
@PageTitle("User Work Week")
@PermitAll
public class UserWorkWeekListView extends UserEntryListPage<UserWorkWeek> {
    public static final String CREATE_BUTTON             = "create-user-work-week-button";
    public static final String GRID                      = "user-work-week-grid";
    /** Prefix of the menu entry that deletes a row. */
    public static final String GRID_DELETE_BUTTON_PREFIX = "user-work-week-delete-button-";
    /** Prefix of the menu entry that edits a row. */
    public static final String GRID_EDIT_BUTTON_PREFIX   = "user-work-week-edit-button-";
    /** Prefix of the button that opens the menu of a row, followed by the first day. */
    public static final String GRID_MENU_BUTTON_PREFIX   = "user-work-week-menu-button-";
    public static final String GRID_NAME_PREFIX          = "user-work-week-name-";
    public static final String GRID_START_DATE_PREFIX    = "user-work-week-start-";
    /** Identifier of the page help button. */
    public static final String HELP_BUTTON_ID            = "user-work-week-help-button";
    public static final String PAGE_TITLE                = "user-work-week-page-title";
    public static final String ROUTE                     = "user-work-week";
    private final UserWorkWeekApi userWorkWeekApi;
    private final WorkWeekApi workWeekApi;

    public UserWorkWeekListView(UserWorkWeekApi userWorkWeekApi, WorkWeekApi workWeekApi, UserApi userApi, Clock clock, AiFilterService aiFilterService) {
        super(clock, "User Work Week", new PageFilter<>("work week", "work weeks", entry -> formatDay(entry.getStart()) + " " + describe(entry, WorkWeek::getName)), userApi);
        this.userWorkWeekApi = userWorkWeekApi;
        this.workWeekApi     = workWeekApi;
        createHeader(TITLE, PAGE_TITLE, "Work week", CREATE_BUTTON, () -> openDialog(null), aiFilterService,
                "UserWorkWeek", new HelpDrawer("User Work Week", "help/user-work-week-list.md", true), HELP_BUTTON_ID);
        OffDaysCalendarComponent calendar = new OffDaysCalendarComponent(null, ParameterOptions.getLocalNow().getYear(), day -> { });
        calendar.setYearChangeHandler(year -> refresh());
        addCalendar(calendar, calendar::updateCalendar);
    }

    private static String describe(UserWorkWeek entry, Function<WorkWeek, String> text) {
        return entry.getWorkWeek() == null ? "" : text.apply(entry.getWorkWeek());
    }

    @Override
    protected List<UserWorkWeek> getEntries(User user) {
        return user.getUserWorkWeeks();
    }

    /** The first work week stays, so that every day has one. */
    private String getKeepReason(UserWorkWeek entry) {
        if (getDataProvider().getItems().size() <= 1) {
            return "Everybody needs at least one work week";
        }
        return getDataProvider().getItems().stream().filter(other -> other.getStart() != null).min(Comparator.comparing(UserWorkWeek::getStart))
                .filter(first -> first.getId().equals(entry.getId())).map(first -> "The first work week cannot be deleted").orElse(null);
    }

    @Override
    protected LocalDate getStart(UserWorkWeek entry) {
        return entry.getStart();
    }

    @Override
    protected void initGrid(Clock clock) {
        Grid<UserWorkWeek> grid = getGrid();
        grid.setId(GRID);
        styleTable(grid);
        grid.addComponentColumn(entry -> createName(null, GRID_START_DATE_PREFIX + Objects.toString(entry.getStart(), ""), formatDay(entry.getStart())))
                .setHeader("From").setWidth("120px").setFlexGrow(1)
                .setComparator(Comparator.comparing(UserWorkWeek::getStart, Comparator.nullsFirst(Comparator.naturalOrder())));
        grid.addComponentColumn(entry -> {
            Span name = new Span(describe(entry, WorkWeek::getName));
            name.setId(GRID_NAME_PREFIX + name.getText());
            return name;
        }).setHeader("Work week").setWidth("120px").setFlexGrow(1).setComparator(Comparator.comparing(entry -> describe(entry, WorkWeek::getName)));
        grid.addColumn(entry -> describe(entry, WorkWeek::describeDays)).setHeader("Working days").setWidth("130px").setFlexGrow(1);
        grid.addColumn(entry -> describe(entry, WorkWeek::describeHours)).setHeader("Hours").setWidth("170px").setFlexGrow(1);
        addEditMenu(GRID_MENU_BUTTON_PREFIX, GRID_EDIT_BUTTON_PREFIX, GRID_DELETE_BUTTON_PREFIX, UserWorkWeek::getStart, this::openDialog,
                entry -> userWorkWeekApi.deleteById(getCurrentUser().getId(), entry.getId()), this::getKeepReason);
    }

    private void openDialog(UserWorkWeek entry) {
        new UserWorkWeekDialog(entry, getCurrentUser(), userWorkWeekApi, workWeekApi, this::refresh).open();
    }
}
