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
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.AvatarService;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.dto.Availability;
import de.bushnaq.abdalla.kassandra.dto.Location;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.dto.UserWorkWeek;
import de.bushnaq.abdalla.kassandra.dto.WorkWeek;
import de.bushnaq.abdalla.kassandra.rest.api.LocationApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserWorkWeekApi;
import de.bushnaq.abdalla.kassandra.rest.api.WorkWeekApi;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.MenuSection;
import de.bushnaq.abdalla.kassandra.ui.component.EntityListPage;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.PageFilter;
import de.bushnaq.abdalla.kassandra.ui.dialog.ConfirmDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.UserDialog;
import de.bushnaq.abdalla.kassandra.ui.util.PlaceName;
import jakarta.annotation.security.RolesAllowed;

import java.text.NumberFormat;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

@Route(value = "people-users", layout = MainLayout.class)
@PageTitle("Users")
@RolesAllowed("ADMIN") // Only admins can access this view
public class PeopleUsers extends EntityListPage<User> {
    public static final  String                 CREATE_USER_BUTTON             = "create-user-button";
    /** Identifier of the page help button. */
    public static final  String                 HELP_BUTTON_ID                 = "user-help-button";
    /** Name of the country filter in the address. */
    public static final  String                 PLACE_PARAMETER                = "country";
    /** Name of the role filter in the address. */
    public static final  String                 ROLE_PARAMETER                 = "role";
    public static final  String                 ROUTE                          = "people-users";
    public static final  String                 USER_AI_PANEL_BUTTON           = MainLayout.ID_AI_PANEL_BUTTON;
    public static final  String                 USER_GRID                      = "user-grid";
    /** Prefix of the menu entry that deletes a user. */
    public static final  String                 USER_GRID_DELETE_BUTTON_PREFIX = "user-grid-delete-button-prefix-";
    /** Prefix of the menu entry that edits a user. */
    public static final  String                 USER_GRID_EDIT_BUTTON_PREFIX   = "user-grid-edit-button-prefix-";
    /** Prefix of the button that opens the menu of a user. */
    public static final  String                 USER_GRID_MENU_BUTTON_PREFIX   = "user-grid-menu-button-";
    public static final  String                 USER_GRID_NAME_PREFIX          = "user-grid-name-";
    public static final  String                 USER_LIST_PAGE_TITLE           = "people-users-page-title";
    /** Name of the work week filter in the address. */
    public static final  String                 WORK_WEEK_PARAMETER            = "week";
    private final        AvatarService          avatarService;
    private final        LocationApi            locationApi;
    private final        StableDiffusionService stableDiffusionService;
    private final        UserApi                userApi;
    private final        UserWorkWeekApi        userWorkWeekApi;
    private final        WorkWeekApi            workWeekApi;

    public PeopleUsers(UserApi userApi, Clock clock, AiFilterService aiFilterService,
                        AvatarService avatarService,
                        StableDiffusionService stableDiffusionService,
                        WorkWeekApi workWeekApi,
                        UserWorkWeekApi userWorkWeekApi,
                        LocationApi locationApi) {
        super(clock, "Users", new PageFilter<>("person", "people", PeopleUsers::getSearchText));
        this.userApi                = userApi;
        this.avatarService          = avatarService;
        this.stableDiffusionService = stableDiffusionService;
        this.workWeekApi            = workWeekApi;
        this.userWorkWeekApi        = userWorkWeekApi;
        this.locationApi            = locationApi;
        addChoice(ROLE_PARAMETER, "Role", PeopleUsers::getRole);
        addChoice(PLACE_PARAMETER, "Country", user -> PlaceName.getCountry(getLocation(user)));
        addChoice(WORK_WEEK_PARAMETER, "Work week", PeopleUsers::getWorkWeek);
        createHeader(MenuSection.PEOPLE.getTitle(), USER_LIST_PAGE_TITLE, "User", CREATE_USER_BUTTON, () -> openUserDialog(null),
                aiFilterService, "User", new HelpDrawer("Users", "help/people-users.md", true), HELP_BUTTON_ID);
    }

    private void confirmDelete(User user) {
        new ConfirmDialog("Confirm delete", "Are you sure you want to delete user \"" + user.getName() + "\"?", "Delete", () -> {
            userApi.deleteById(user.getId());
            refresh();
            Notification.show("User deleted", 3000, Notification.Position.BOTTOM_END);
        }).open();
    }

    private static String getAvailability(User user) {
        return getCurrent(user.getAvailabilities(), Availability::getStart)
                .map(availability -> NumberFormat.getPercentInstance(Locale.US).format(availability.getAvailability())).orElse("");
    }

    /**
     * Finds the entry that is valid today: the last one that has started, or the first one if all start later.
     */
    private static <E> Optional<E> getCurrent(List<E> entries, Function<E, LocalDate> start) {
        if (entries == null) {
            return Optional.empty();
        }
        LocalDate today   = ParameterOptions.getLocalNow().toLocalDate();
        List<E>   sorted  = entries.stream().filter(entry -> start.apply(entry) != null).sorted(Comparator.comparing(start)).toList();
        List<E>   started = sorted.stream().filter(entry -> !start.apply(entry).isAfter(today)).toList();
        return started.isEmpty() ? sorted.stream().findFirst() : Optional.of(started.getLast());
    }

    private static Location getLocation(User user) {
        return getCurrent(user.getLocations(), Location::getStart).orElse(null);
    }

    private static String getRole(User user) {
        return user.getRoleList().contains("ADMIN") ? "Administrator" : "User";
    }

    /** The words by which a user is found: everything that the table shows. */
    private static String getSearchText(User user) {
        return String.join(" ", user.getName(), Objects.toString(user.getEmail(), ""), getRole(user), getAvailability(user),
                PlaceName.of(getLocation(user)), getWorkWeek(user));
    }

    private static String getWorkWeek(User user) {
        return getCurrent(user.getUserWorkWeeks(), UserWorkWeek::getStart).map(UserWorkWeek::getWorkWeek).map(WorkWeek::getName).orElse("");
    }

    @Override
    protected void initGrid(Clock clock) {
        Grid<User> grid = getGrid();
        grid.setId(USER_GRID);
        styleTable(grid);
        grid.addItemClickListener(event -> openUserDialog(event.getItem()));
        grid.addComponentColumn(user -> createName(user.getAvatarUrl(isDark()), USER_GRID_NAME_PREFIX + user.getName(), user.getName()))
                .setHeader("Name").setWidth("180px").setFlexGrow(2).setComparator(Comparator.comparing(User::getName, String.CASE_INSENSITIVE_ORDER));
        grid.addColumn(User::getEmail).setHeader("Email").setSortable(true).setWidth("180px").setFlexGrow(2).setTooltipGenerator(User::getEmail)
                .setPartNameGenerator(user -> "soft");
        grid.addColumn(PeopleUsers::getRole).setHeader("Role").setSortable(true).setWidth("120px").setFlexGrow(0);
        grid.addColumn(PeopleUsers::getAvailability).setHeader("Works").setWidth("90px").setFlexGrow(0)
                .setComparator(Comparator.comparingDouble(user -> getCurrent(user.getAvailabilities(), Availability::getStart)
                        .map(availability -> (double) availability.getAvailability()).orElse(0.0)));
        grid.addColumn(user -> PlaceName.of(getLocation(user))).setHeader("Place").setSortable(true).setWidth("180px").setFlexGrow(2)
                .setTooltipGenerator(user -> PlaceName.of(getLocation(user)));
        grid.addColumn(PeopleUsers::getWorkWeek).setHeader("Work week").setSortable(true).setWidth("170px").setFlexGrow(0)
                .setTooltipGenerator(PeopleUsers::getWorkWeek);
        addRowMenu(grid, USER_GRID_MENU_BUTTON_PREFIX, User::getName, (menu, user) -> {
            menu.addItem("Edit", USER_GRID_EDIT_BUTTON_PREFIX + user.getName(), () -> openUserDialog(user));
            menu.addItem("Delete", USER_GRID_DELETE_BUTTON_PREFIX + user.getName(), () -> confirmDelete(user));
        });
    }

    @Override
    protected List<User> loadEntries() {
        return userApi.getAll().stream().sorted(Comparator.comparing(User::getName, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private void openUserDialog(User user) {
        UserDialog dialog = new UserDialog(user, avatarService, stableDiffusionService, userApi, workWeekApi, userWorkWeekApi, locationApi);
        dialog.addOpenedChangeListener(event -> {
            if (!event.isOpened()) {
                refresh();
            }
        });
        dialog.open();
    }
}
