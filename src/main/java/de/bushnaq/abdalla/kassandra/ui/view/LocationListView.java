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
import de.bushnaq.abdalla.kassandra.dto.Location;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.rest.api.LocationApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.OffDaysCalendarComponent;
import de.bushnaq.abdalla.kassandra.ui.component.PageFilter;
import de.bushnaq.abdalla.kassandra.ui.component.UserEntryListPage;
import de.bushnaq.abdalla.kassandra.ui.dialog.LocationDialog;
import de.bushnaq.abdalla.kassandra.ui.util.PlaceName;
import jakarta.annotation.security.PermitAll;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Route(value = "location/:user-email?", layout = MainLayout.class)
@PageTitle("User Location")
@PermitAll
public class LocationListView extends UserEntryListPage<Location> {
    public static final String CREATE_LOCATION_BUTTON             = "create-location-button";
    /** Identifier of the page help button. */
    public static final String HELP_BUTTON_ID                     = "location-help-button";
    public static final String LOCATION_GRID                      = "location-grid";
    public static final String LOCATION_GRID_COUNTRY_PREFIX       = "location-country-";
    /** Prefix of the menu entry that deletes a row. */
    public static final String LOCATION_GRID_DELETE_BUTTON_PREFIX = "location-delete-button-";
    /** Prefix of the menu entry that edits a row. */
    public static final String LOCATION_GRID_EDIT_BUTTON_PREFIX   = "location-edit-button-";
    /** Prefix of the button that opens the menu of a row, followed by the first day. */
    public static final String LOCATION_GRID_MENU_BUTTON_PREFIX   = "location-menu-button-";
    public static final String LOCATION_GRID_START_DATE_PREFIX    = "location-start-";
    public static final String LOCATION_GRID_STATE_PREFIX         = "location-state-";
    public static final String LOCATION_LIST_PAGE_TITLE           = "location-page-title";
    public static final String ROUTE                              = "location";
    private final LocationApi locationApi;

    public LocationListView(LocationApi locationApi, UserApi userApi, Clock clock, AiFilterService aiFilterService) {
        super(clock, "User Location", new PageFilter<>("location", "locations", location -> formatDay(location.getStart()) + " " + PlaceName.of(location)), userApi);
        this.locationApi = locationApi;
        createHeader(TITLE, LOCATION_LIST_PAGE_TITLE, "Location", CREATE_LOCATION_BUTTON, () -> openDialog(null), aiFilterService,
                "Location", new HelpDrawer("Location", "help/location-list.md", true), HELP_BUTTON_ID);
        OffDaysCalendarComponent calendar = new OffDaysCalendarComponent(null, ParameterOptions.getLocalNow().getYear(), day -> { });
        calendar.setYearChangeHandler(year -> refresh());
        addCalendar(calendar, calendar::updateCalendar);
    }

    private static Span createText(String id, String text) {
        Span span = new Span(text);
        span.setId(id);
        return span;
    }

    private static String describeRegion(Location location) {
        String region = PlaceName.getRegion(location);
        return region.isEmpty() ? "Whole country" : region;
    }

    @Override
    protected List<Location> getEntries(User user) {
        return user.getLocations();
    }

    @Override
    protected LocalDate getStart(Location location) {
        return location.getStart();
    }

    @Override
    protected void initGrid(Clock clock) {
        Grid<Location> grid = getGrid();
        grid.setId(LOCATION_GRID);
        styleTable(grid);
        grid.addComponentColumn(location -> createName(null, LOCATION_GRID_START_DATE_PREFIX + location.getStart(), formatDay(location.getStart())))
                .setHeader("From").setWidth("150px").setFlexGrow(1).setComparator(Comparator.comparing(Location::getStart));
        grid.addComponentColumn(location -> createText(LOCATION_GRID_COUNTRY_PREFIX + PlaceName.getCountry(location) + " (" + location.getCountry() + ")",
                PlaceName.getCountry(location))).setHeader("Country").setWidth("120px").setFlexGrow(1).setComparator(Comparator.comparing(PlaceName::getCountry));
        grid.addComponentColumn(location -> createText(LOCATION_GRID_STATE_PREFIX + describeRegion(location) + " (" + location.getState() + ")",
                describeRegion(location))).setHeader("Region").setWidth("170px").setFlexGrow(1).setComparator(Comparator.comparing(LocationListView::describeRegion));
        addEditMenu(LOCATION_GRID_MENU_BUTTON_PREFIX, LOCATION_GRID_EDIT_BUTTON_PREFIX, LOCATION_GRID_DELETE_BUTTON_PREFIX,
                Location::getStart, this::openDialog, location -> locationApi.deleteById(getCurrentUser().getId(), location.getId()),
                location -> getDataProvider().getItems().size() <= 1 ? "Everybody needs at least one location" : null);
    }

    private void openDialog(Location location) {
        new LocationDialog(location, getCurrentUser(), locationApi, this::refresh).open();
    }
}
