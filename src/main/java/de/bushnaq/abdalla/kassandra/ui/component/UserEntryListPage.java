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

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.Availability;
import de.bushnaq.abdalla.kassandra.dto.Location;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;
import de.bushnaq.abdalla.kassandra.ui.dialog.ConfirmDialog;
import lombok.AccessLevel;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Color;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A page of the section "Absences": the dated entries of one user in the common style of all lists, next to the calendar
 * of a year. The address names the user, otherwise it is the user that is logged in.
 *
 * @param <T> type of the rows
 */
public abstract class UserEntryListPage<T> extends EntityListPage<T> implements BeforeEnterObserver {
    /** Title of all pages of this section. */
    protected static final String          TITLE = "Absences";
    private                Consumer<User>  calendarUpdate;
    @Getter(AccessLevel.PROTECTED)
    private                User            currentUser;
    private final          UserApi         userApi;

    /**
     * Creates the table. The page then calls {@link #createHeader} and {@link #addCalendar}.
     *
     * @param clock      clock of the application
     * @param breadcrumb name of the page in the path at the top
     * @param filter     the filters of the page
     * @param userApi    finds the user
     */
    protected UserEntryListPage(Clock clock, String breadcrumb, PageFilter<T> filter, UserApi userApi) {
        super(clock, breadcrumb, filter);
        this.userApi = userApi;
    }

    /**
     * Shows the calendar next to the table.
     *
     * @param calendar the calendar
     * @param update   shows the entries of a user in the calendar
     */
    protected void addCalendar(Component calendar, Consumer<User> update) {
        calendarUpdate = update;
        Div content = new Div(calendar);
        content.addClassName("list-with-calendar");
        wrapTable(content);
    }

    /**
     * Adds the menu with "Edit" and "Delete" at the end of each row. A click on the row edits it, too.
     *
     * @param menuPrefix   prefix of the button that opens the menu, followed by the start of the entry
     * @param editPrefix   prefix of the entry "Edit"
     * @param deletePrefix prefix of the entry "Delete"
     * @param start        first day of an entry
     * @param edit         opens the dialog of an entry
     * @param delete       deletes an entry
     * @param keepReason   tells why an entry cannot be deleted, or null if it can
     */
    protected void addEditMenu(String menuPrefix, String editPrefix, String deletePrefix, Function<T, LocalDate> start, Consumer<T> edit,
                               Consumer<T> delete, Function<T, String> keepReason) {
        addRowMenu(getGrid(), menuPrefix, row -> Objects.toString(start.apply(row), ""), (menu, row) -> {
            String day = Objects.toString(start.apply(row), "");
            menu.addItem("Edit", editPrefix + day, () -> edit.accept(row));
            Button deleteItem = menu.addItem("Delete", deletePrefix + day, () -> confirmDelete(row, delete));
            String reason     = keepReason.apply(row);
            if (reason != null) {
                deleteItem.setEnabled(false);
                deleteItem.setTooltipText(reason);
            }
        });
        getGrid().addItemClickListener(event -> edit.accept(event.getItem()));
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        String userEmail = event.getRouteParameters().get("user-email").orElse(SecurityUtils.getUserEmail());
        if (userEmail == null) {
            event.forwardTo("");
            return;
        }
        try {
            currentUser = userApi.getByEmail(userEmail).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        } catch (ResponseStatusException e) {
            if (!e.getStatusCode().equals(HttpStatus.NOT_FOUND)) {
                throw e;
            }
            currentUser = userApi.persist(createDefaultUser(userEmail));
            Notification.show("Created new user: " + userEmail, 3000, Notification.Position.MIDDLE).addThemeVariants(NotificationVariant.LUMO_SUCCESS);
        }
        getSmartHeader().setTitle(userEmail.equals(SecurityUtils.getUserEmail()) ? TITLE : TITLE + " of " + currentUser.getName());
    }

    private void confirmDelete(T row, Consumer<T> delete) {
        new ConfirmDialog("Confirm Delete", "Are you sure you want to delete this entry?", "Delete", () -> {
            try {
                delete.accept(row);
                refresh();
                Notification.show("Entry deleted", 3000, Notification.Position.MIDDLE);
            } catch (Exception e) {
                Notification.show("Failed to delete: " + e.getMessage(), 3000, Notification.Position.MIDDLE).addThemeVariants(NotificationVariant.LUMO_ERROR);
            }
        }).open();
    }

    /** Creates a user with the standard availability and location. */
    private static User createDefaultUser(String email) {
        LocalDate today = ParameterOptions.getLocalNow().toLocalDate();
        User      user  = new User();
        user.setName(email);
        user.setEmail(email);
        user.setFirstWorkingDay(today);
        user.setColor(new Color(51, 102, 204));
        user.addAvailability(new Availability(1.0f, today));
        user.addLocation(new Location("DE", "nw", today));
        return user;
    }

    /**
     * Writes a day so that people can read it.
     *
     * @param day the day, or null
     * @return for example "April 8", with the year if it is not the current one
     */
    protected static String formatDay(LocalDate day) {
        return day == null ? "" : SprintKeyNumbers.formatDay(day.atStartOfDay(), ParameterOptions.getLocalNow());
    }

    /**
     * Lists the entries of the user.
     *
     * @param user the user with the latest data
     * @return the entries in any order
     */
    protected abstract List<T> getEntries(User user);

    /**
     * Reads the first day of an entry. The latest entry is the first row.
     *
     * @param entry the entry
     * @return the day, or null
     */
    protected abstract LocalDate getStart(T entry);

    @Override
    protected List<T> loadEntries() {
        if (currentUser == null) {
            return List.of();
        }
        currentUser = userApi.getById(currentUser.getId());
        currentUser.initialize();
        calendarUpdate.accept(currentUser);
        return getEntries(currentUser).stream()
                .sorted(Comparator.comparing(this::getStart, Comparator.nullsFirst(Comparator.<LocalDate>naturalOrder())).reversed()).toList();
    }
}
