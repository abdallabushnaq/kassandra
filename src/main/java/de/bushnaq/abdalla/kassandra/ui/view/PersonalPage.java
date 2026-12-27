/*
 *
 * Copyright (C) 2026-2026 Abdalla Bushnaq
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

import de.bushnaq.abdalla.kassandra.dto.Location;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.router.*;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.rest.api.*;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.AvatarService;
import de.bushnaq.abdalla.kassandra.service.insights.Absence;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.*;
import de.bushnaq.abdalla.kassandra.ui.dialog.*;
import de.bushnaq.abdalla.kassandra.ui.util.PlaceName;
import jakarta.annotation.security.PermitAll;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Everything about one person: profile, absences, availability, work week and location, next to one calendar of the year.
 * The address names the person, otherwise it is the user that is logged in.
 */
@Route(value = "profile/:user-email?", layout = MainLayout.class)
@RouteAlias(value = "offday/:user-email?", layout = MainLayout.class)
@RouteAlias(value = "availability/:user-email?", layout = MainLayout.class)
@RouteAlias(value = "location/:user-email?", layout = MainLayout.class)
@RouteAlias(value = "user-work-week/:user-email?", layout = MainLayout.class)
@PageTitle("Personal page")
@PermitAll
public class PersonalPage extends Main implements BeforeEnterObserver, AfterNavigationObserver {
    /** Prefix of the menu entry that deletes a row, followed by the first day. The other prefixes work the same way. */
    public static final String AVAILABILITY_DELETE_PREFIX = "availability-delete-button-";
    public static final String AVAILABILITY_EDIT_PREFIX   = "availability-edit-button-";
    public static final String AVAILABILITY_LIST          = "availability-grid";
    public static final String AVAILABILITY_MENU_PREFIX   = "availability-menu-button-";
    public static final String AVAILABILITY_START_PREFIX  = "availability-start-";
    public static final String AVAILABILITY_VALUE_PREFIX  = "availability-value-";
    public static final String CREATE_AVAILABILITY_BUTTON = "create-availability-button";
    public static final String CREATE_LOCATION_BUTTON     = "create-location-button";
    public static final String CREATE_OFFDAY_BUTTON       = "create-offday-button";
    public static final String CREATE_WORK_WEEK_BUTTON    = "create-user-work-week-button";
    public static final String EDIT_PROFILE_BUTTON        = "edit-profile-button";
    /** Identifier of the page help button. */
    public static final String HELP_BUTTON_ID             = "profile-help-button";
    public static final String LOCATION_DELETE_PREFIX     = "location-delete-button-";
    public static final String LOCATION_EDIT_PREFIX       = "location-edit-button-";
    public static final String LOCATION_LIST              = "location-grid";
    public static final String LOCATION_MENU_PREFIX       = "location-menu-button-";
    public static final String LOCATION_START_PREFIX      = "location-start-";
    public static final String LOCATION_VALUE_PREFIX      = "location-value-";
    public static final String OFFDAY_DELETE_PREFIX       = "offday-delete-button-";
    public static final String OFFDAY_EDIT_PREFIX         = "offday-edit-button-";
    public static final String OFFDAY_LIST                = "offday-grid";
    public static final String OFFDAY_MENU_PREFIX         = "offday-menu-button-";
    public static final String OFFDAY_START_PREFIX        = "offday-start-";
    public static final String OFFDAY_TYPE_PREFIX         = "offday-type-";
    public static final String PAGE_TITLE_ID              = "profile-page-title";
    public static final String ROUTE                      = "profile";
    public static final String WORK_WEEK_DELETE_PREFIX    = "user-work-week-delete-button-";
    public static final String WORK_WEEK_EDIT_PREFIX      = "user-work-week-edit-button-";
    public static final String WORK_WEEK_LIST             = "user-work-week-grid";
    public static final String WORK_WEEK_MENU_PREFIX      = "user-work-week-menu-button-";
    public static final String WORK_WEEK_START_PREFIX     = "user-work-week-start-";
    public static final String WORK_WEEK_VALUE_PREFIX     = "user-work-week-value-";

    private final EntrySection<Absence>         absences;
    private final EntrySection<Availability>    availabilities;
    private final AvatarService            avatarService;
    private final Button                   awayButton;
    private final OffDaysCalendarComponent calendar;
    private final Button                   editButton;
    private final Span                     email = new Span();
    private final SmartHeader              header;
    private final EntrySection<Location>        locations;
    private final OffDayApi                offDayApi;
    private final StableDiffusionService   stableDiffusionService;
    private       User                     user;
    private final UserApi                  userApi;
    private final EntrySection<UserWorkWeek>    workWeeks;

    public PersonalPage(UserApi userApi, OffDayApi offDayApi, AvailabilityApi availabilityApi, LocationApi locationApi, UserWorkWeekApi userWorkWeekApi,
                        WorkWeekApi workWeekApi, AvatarService avatarService, StableDiffusionService stableDiffusionService) {
        this.userApi                = userApi;
        this.offDayApi              = offDayApi;
        this.avatarService          = avatarService;
        this.stableDiffusionService = stableDiffusionService;
        addClassName("personal-page");

        header = new SmartHeader("", PAGE_TITLE_ID, null);
        header.setId("page-header");
        email.addClassName("personal-soft");
        header.setSummary(email);
        editButton = new Button("Edit profile", VaadinIcon.EDIT.create(), event -> new ProfileDialog(user, this.userApi, this.avatarService, this.stableDiffusionService, this::refreshProfile).open());
        editButton.setId(EDIT_PROFILE_BUTTON);
        awayButton = new Button("I am away", VaadinIcon.CALENDAR_USER.create(), event -> openAbsence(null));
        awayButton.setId(CREATE_OFFDAY_BUTTON);
        awayButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        header.addActions(editButton, awayButton);
        HelpDrawer helpDrawer = new HelpDrawer("Personal page", "help/personal-page.md", true);
        header.setHelpButton(helpDrawer.createToggleButton(HELP_BUTTON_ID));

        absences = new EntrySection<>("Absences", OFFDAY_LIST, null, null);
        absences.setRow(OFFDAY_START_PREFIX, Absence::firstDay, absence -> formatDays(absence.firstDay(), absence.lastDay()), OFFDAY_TYPE_PREFIX, absence -> describeType(absence.type()));
        absences.setMenu(OFFDAY_MENU_PREFIX, OFFDAY_EDIT_PREFIX, OFFDAY_DELETE_PREFIX, this::openAbsence,
                absence -> absence.parts().forEach(part -> offDayApi.deleteById(user.getId(), part.getId())), absence -> null);

        availabilities = new EntrySection<>("Availability", AVAILABILITY_LIST, CREATE_AVAILABILITY_BUTTON,
                entry -> new AvailabilityDialog(entry, user, availabilityApi, this::refresh).open());
        availabilities.setRow(AVAILABILITY_START_PREFIX, Availability::getStart, entry -> formatStart(entry.getStart()), AVAILABILITY_VALUE_PREFIX,
                entry -> Math.round(entry.getAvailability() * 100) + "%");
        availabilities.setMenu(AVAILABILITY_MENU_PREFIX, AVAILABILITY_EDIT_PREFIX, AVAILABILITY_DELETE_PREFIX, availabilities.open,
                entry -> availabilityApi.deleteById(user.getId(), entry.getId()), entry -> user.getAvailabilities().size() > 1 ? null : "Everybody needs at least one availability");

        workWeeks = new EntrySection<>("Work week", WORK_WEEK_LIST, CREATE_WORK_WEEK_BUTTON,
                entry -> new UserWorkWeekDialog(entry, user, userWorkWeekApi, workWeekApi, this::refresh).open());
        workWeeks.setRow(WORK_WEEK_START_PREFIX, UserWorkWeek::getStart, entry -> formatStart(entry.getStart()), WORK_WEEK_VALUE_PREFIX,
                entry -> entry.getWorkWeek() == null ? "" : entry.getWorkWeek().getName());
        workWeeks.setMenu(WORK_WEEK_MENU_PREFIX, WORK_WEEK_EDIT_PREFIX, WORK_WEEK_DELETE_PREFIX, workWeeks.open,
                entry -> userWorkWeekApi.deleteById(user.getId(), entry.getId()), this::getKeepReason);

        locations = new EntrySection<>("Location", LOCATION_LIST, CREATE_LOCATION_BUTTON,
                entry -> new LocationDialog(entry, user, locationApi, this::refresh).open());
        locations.setRow(LOCATION_START_PREFIX, Location::getStart, entry -> formatStart(entry.getStart()), LOCATION_VALUE_PREFIX, PlaceName::of);
        locations.setMenu(LOCATION_MENU_PREFIX, LOCATION_EDIT_PREFIX, LOCATION_DELETE_PREFIX, locations.open,
                entry -> locationApi.deleteById(user.getId(), entry.getId()), entry -> user.getLocations().size() > 1 ? null : "Everybody needs at least one location");

        calendar = new OffDaysCalendarComponent(ParameterOptions.getLocalNow().getYear(),
                day -> Absence.of(user).stream().filter(absence -> absence.contains(day)).findFirst().ifPresent(this::openAbsence));
        calendar.setYearChangeHandler(year -> showAbsences());
        Div entries = new Div(absences, availabilities, workWeeks, locations);
        entries.addClassName("personal-entries");
        Div content = new Div(entries, calendar);
        content.addClassName("personal-content");
        add(header, content, helpDrawer);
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

    /**
     * Writes a time so that people can read it.
     *
     * @param first first day
     * @param last  last day
     * @return for example "April 8" or "March 30 to April 10", with the year if it is not the current one
     */
    public static String formatDays(LocalDate first, LocalDate last) {
        LocalDateTime now = ParameterOptions.getLocalNow();
        String        day = SprintKeyNumbers.formatDay(first.atStartOfDay(), now);
        return first.equals(last) ? day : day + " to " + SprintKeyNumbers.formatDay(last.atStartOfDay(), now);
    }

    private static String formatStart(LocalDate start) {
        return start == null ? "Always" : (start.isAfter(ParameterOptions.getLocalNow().toLocalDate()) ? "From " : "Since ") + formatDays(start, start);
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        MainLayout.findParent(this).filter(MainLayout.class::isInstance).map(MainLayout.class::cast).ifPresent(mainLayout -> {
            mainLayout.getChatAgentPanel().setOnAiReply(this::refresh);
            mainLayout.getBreadcrumbs().clear();
            mainLayout.getBreadcrumbs().addItem(isOwnPage() ? "Personal page" : user.getName(), getClass());
        });
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        String userEmail = event.getRouteParameters().get("user-email").orElse(SecurityUtils.getUserEmail());
        user = userApi.getByEmail(userEmail).orElseThrow(() -> new NotFoundException("Kassandra has no person with this email address."));
        refresh();
    }

    /** The first work week stays, so that every day has one. */
    private String getKeepReason(UserWorkWeek entry) {
        if (user.getUserWorkWeeks().size() <= 1) {
            return "Everybody needs at least one work week";
        }
        return user.getUserWorkWeeks().stream().filter(other -> other.getStart() != null).min(Comparator.comparing(UserWorkWeek::getStart))
                .filter(first -> first.getId().equals(entry.getId())).map(first -> "The first work week cannot be deleted").orElse(null);
    }

    /** Only the person and administrators can change something. The REST API checks this, too. */
    private boolean isEditable() {
        return isOwnPage() || SecurityUtils.isAdmin();
    }

    private boolean isOwnPage() {
        return user.getEmail().equalsIgnoreCase(SecurityUtils.getUserEmail());
    }

    private void openAbsence(Absence absence) {
        if (isEditable()) {
            new OffDayDialog(absence, user, offDayApi, this::refresh).open();
        }
    }

    /** Loads everything again, for example after an entry was changed. */
    private void refresh() {
        user = userApi.getById(user.getId());
        user.initialize();
        header.setTitle(user.getName());
        Image picture = new Image(user.getAvatarUrl(UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK)), "");
        header.setTitleIcon(picture);
        email.setText(user.getEmail());
        editButton.setVisible(isEditable());
        awayButton.setVisible(isEditable());
        awayButton.setText(isOwnPage() ? "I am away" : "Absence");

        LocalDate today = ParameterOptions.getLocalNow().toLocalDate();
        availabilities.show("How much of the time is for sprints", user.getAvailabilities(), today);
        WorkWeek week = findCurrent(user.getUserWorkWeeks(), UserWorkWeek::getStart, today) instanceof UserWorkWeek current ? current.getWorkWeek() : null;
        workWeeks.show(week == null ? "" : week.describeDays() + ", " + week.describeHours(), user.getUserWorkWeeks(), today);
        locations.show("Decides which holidays apply", user.getLocations(), today);
        calendar.show(user);
        showAbsences();
    }

    private void refreshProfile() {
        refresh();
        ComponentUtil.fireEvent(UI.getCurrent(), new UserProfileChangedEvent(UI.getCurrent()));
    }

    private static <T> T findCurrent(List<T> entries, Function<T, LocalDate> start, LocalDate today) {
        return entries.stream().filter(entry -> start.apply(entry) == null || !start.apply(entry).isAfter(today))
                .max(Comparator.comparing(start, Comparator.nullsFirst(Comparator.naturalOrder()))).orElse(null);
    }

    /** The absences of the year that the calendar shows. */
    private void showAbsences() {
        int           year = calendar.getYear();
        List<Absence> all  = Absence.of(user).stream().filter(absence -> absence.firstDay().getYear() <= year && absence.lastDay().getYear() >= year).toList();
        long          days = all.stream().filter(absence -> absence.type() == OffDayType.VACATION).mapToLong(absence -> absence.countDays(year)).sum();
        absences.show(days == 0 ? "No vacation in " + year : (days == 1 ? "One day" : days + " days") + " of vacation in " + year,
                all, ParameterOptions.getLocalNow().toLocalDate());
    }

    /** One kind of entries with its rows. Each row has the time, the value and a menu. */
    private class EntrySection<T> extends Div {
        private       Function<T, String>                 describe;
        private       Consumer<T>      delete;
        private       String                              deletePrefix;
        private       Consumer<T>      edit;
        private       String                              editPrefix;
        private       Function<T, String>                 keepReason;
        private       String                              menuPrefix;
        private final Consumer<T>      open;
        private final Button                              openButton;
        private final UnorderedList                       rows = new UnorderedList();
        private       Function<T, LocalDate>              start;
        private       String                              startPrefix;
        private final Paragraph                           text = new Paragraph();
        private       Function<T, String>                 time;
        private       String                              valuePrefix;

        private EntrySection(String title, String listId, String createId, Consumer<T> open) {
            this.open = open;
            Div head = new Div(new H3(title));
            head.addClassName("personal-section-title");
            if (open == null) {
                openButton = null;
            } else {
                openButton = new Button("Change", VaadinIcon.PLUS.create(), event -> open.accept(null));
                openButton.setId(createId);
                openButton.setAriaLabel("Change " + title.toLowerCase());
                openButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
                head.add(openButton);
            }
            text.addClassName("personal-soft");
            rows.setId(listId);
            add(head, text, rows);
        }

        private void confirmDelete(T entry) {
            new ConfirmDialog("Confirm delete", "Are you sure you want to delete this entry?", "Delete", () -> {
                try {
                    delete.accept(entry);
                    Notification.show("Entry deleted", 3000, Notification.Position.BOTTOM_END);
                } catch (Exception e) {
                    Notification.show("Failed to delete: " + e.getMessage(), 3000, Notification.Position.MIDDLE).addThemeVariants(NotificationVariant.LUMO_ERROR);
                }
                refresh();
            }).open();
        }

        private Component createMenu(T entry, String day) {
            Button button = new Button(VaadinIcon.ELLIPSIS_DOTS_H.create());
            button.setId(menuPrefix + day);
            button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            button.setAriaLabel("More for " + time.apply(entry));
            button.addClickListener(event -> {
                ButtonMenu menu = new ButtonMenu(button, "More for " + time.apply(entry));
                menu.addItem("Edit", editPrefix + day, () -> edit.accept(entry));
                Button deleteItem = menu.addItem("Delete", deletePrefix + day, () -> confirmDelete(entry));
                String reason     = keepReason.apply(entry);
                if (reason != null) {
                    deleteItem.setEnabled(false);
                    deleteItem.setTooltipText(reason);
                }
                menu.openOnce();
            });
            return button;
        }

        private void setMenu(String menuPrefix, String editPrefix, String deletePrefix, Consumer<T> edit, Consumer<T> delete,
                             Function<T, String> keepReason) {
            this.menuPrefix   = menuPrefix;
            this.editPrefix   = editPrefix;
            this.deletePrefix = deletePrefix;
            this.edit         = edit;
            this.delete       = delete;
            this.keepReason   = keepReason;
        }

        private void setRow(String startPrefix, Function<T, LocalDate> start, Function<T, String> time, String valuePrefix, Function<T, String> describe) {
            this.startPrefix = startPrefix;
            this.start       = start;
            this.time        = time;
            this.valuePrefix = valuePrefix;
            this.describe    = describe;
        }

        /** Shows the entries, the latest first. The one that counts today is bold. Absences are in the order of the year, past ones are gray. */
        private void show(String description, List<T> entries, LocalDate today) {
            text.setText(description);
            text.setVisible(!description.isEmpty());
            if (openButton != null) {
                openButton.setVisible(isEditable());
            }
            rows.removeAll();
            T             current = open == null ? null : findCurrent(entries, start, today);
            Comparator<T> order   = Comparator.comparing(start, Comparator.nullsFirst(Comparator.<LocalDate>naturalOrder()));
            entries.stream().sorted(open == null ? order : order.reversed()).forEach(entry -> {
                String day   = Objects.toString(start.apply(entry), "");
                Span   from  = new Span(time.apply(entry));
                Span   value = new Span(describe.apply(entry));
                from.setId(startPrefix + day);
                value.setId(valuePrefix + day);
                ListItem row = new ListItem(from, value);
                if (entry == current) {
                    row.addClassName("personal-current");
                }
                if (entry instanceof Absence absence && absence.lastDay().isBefore(today)) {
                    row.addClassName("personal-soft");
                }
                if (isEditable()) {
                    row.add(createMenu(entry, day));
                }
                rows.add(row);
            });
        }
    }
}
