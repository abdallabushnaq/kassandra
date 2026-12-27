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

package de.bushnaq.abdalla.kassandra.ui.component;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.Availability;
import de.bushnaq.abdalla.kassandra.dto.Location;
import de.bushnaq.abdalla.kassandra.dto.OffDayType;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.dto.UserWorkWeek;
import lombok.Getter;
import lombok.Setter;
import net.sf.mpxj.ProjectCalendarException;

import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.*;
import java.util.function.Consumer;

/**
 * The calendar of one person for a year: absences, holidays, days that are free in the work week, and the days on which the
 * availability, the work week or the location changes.
 */
public class OffDaysCalendarComponent extends Div {
    public static final  String CALENDAR_NEXT_YEAR_BTN              = "calendar-next-year-btn";
    public static final  String CALENDAR_PREV_YEAR_BTN              = "calendar-prev-year-btn";
    /** Prefix of a day, followed by the date. */
    public static final  String DAY_PREFIX                          = "calendar-day-";
    /** The line below a day. It is only explained in a year that has one. */
    public static final String LEGEND_ITEM_ID_CHANGE = "calendar-legend-item-change";
    public static final  String LEGEND_ITEM_ID_PREFIX_BUSINESS_TRIP = "calendar-legend-item-business-trip";
    public static final  String LEGEND_ITEM_ID_PREFIX_HOLIDAY       = "calendar-legend-item-holiday";
    public static final  String LEGEND_ITEM_ID_PREFIX_SICK_LEAVE    = "calendar-legend-item-sick-leave";
    public static final  String LEGEND_ITEM_ID_PREFIX_VACATION      = "calendar-legend-item-vacation";
    private static final String CLASS_HOLIDAY                       = "calendar-holiday-day";
    private static final Map<String, String> CLASSES = Map.of(OffDayType.VACATION.name(), "calendar-vacation-day", OffDayType.SICK.name(), "calendar-sick-day",
            OffDayType.TRIP.name(), "calendar-trip-day", OffDayType.HOLIDAY.name(), CLASS_HOLIDAY, OffDayType.AWAY.name(), "calendar-vacation-day", OffDayType.AWAY_UNPLANNED.name(), "calendar-sick-day");

    private final Consumer<LocalDate> onAbsenceClick;
    private       User                user;
    @Getter
    private       int                 year;
    /** Called after the user has chosen another year. */
    @Setter
    private       Consumer<Integer>   yearChangeHandler;

    /**
     * Creates an empty calendar, {@link #show} fills it.
     *
     * @param year           the first year to show
     * @param onAbsenceClick called with the day of an absence that was clicked
     */
    public OffDaysCalendarComponent(int year, Consumer<LocalDate> onAbsenceClick) {
        this.year           = year;
        this.onAbsenceClick = onAbsenceClick;
        addClassName("year-calendar");
    }

    private Div createDay(LocalDate date, Map<LocalDate, String> changes) {
        Div day = new Div(String.valueOf(date.getDayOfMonth()));
        day.setId(DAY_PREFIX + date);
        day.addClassName("calendar-day");
        ProjectCalendarException exception = user.getCalendar().getException(date);
        List<String>             hints     = new ArrayList<>();
        if (exception != null) {
            String  absence   = CLASSES.get(exception.getName());
            boolean isAbsence = absence != null;
            day.addClassName(isAbsence ? absence : CLASS_HOLIDAY);
            hints.add(isAbsence ? describe(exception.getName()) : getHolidayName(exception));
            if (isAbsence) {
                day.addClassName("calendar-absence");
                day.addClickListener(event -> onAbsenceClick.accept(date));
            }
        } else if (!user.isWorkingDay(date)) {
            day.addClassName("calendar-weekend-day");
        }
        if (changes.containsKey(date)) {
            day.addClassName("calendar-change");
            hints.add(changes.get(date));
        }
        if (date.equals(ParameterOptions.getLocalNow().toLocalDate())) {
            day.addClassName("calendar-today");
            hints.addFirst("Today");
        }
        if (!hints.isEmpty()) {
            day.setTitle(String.join(", ", hints));
        }
        return day;
    }

    /**
     * Names a holiday without the location, which is part of the name in the calendar.
     *
     * @param holiday the holiday
     * @return for example "Easter Monday"
     */
    public static String getHolidayName(ProjectCalendarException holiday) {
        return holiday.getName().replaceFirst(" \\([^()]*/[^()]*\\)$", "");
    }

    private Div createLegend(boolean hasChanges) {
        Div legend = new Div();
        legend.addClassName("calendar-legend");
        boolean neutral = user.getOffDays().stream().anyMatch(offDay -> offDay.getType() == OffDayType.AWAY || offDay.getType() == OffDayType.AWAY_UNPLANNED);
        if (neutral) {
            legend.add(createLegendItem(LEGEND_ITEM_ID_PREFIX_VACATION, "Away", "calendar-vacation-day"),
                    createLegendItem(LEGEND_ITEM_ID_PREFIX_SICK_LEAVE, "Away, unplanned", "calendar-sick-day"));
        } else {
            legend.add(createLegendItem(LEGEND_ITEM_ID_PREFIX_VACATION, "Vacation", "calendar-vacation-day"),
                    createLegendItem(LEGEND_ITEM_ID_PREFIX_SICK_LEAVE, "Sick leave", "calendar-sick-day"),
                    createLegendItem(LEGEND_ITEM_ID_PREFIX_BUSINESS_TRIP, "Business trip", "calendar-trip-day"));
        }
        legend.add(createLegendItem(LEGEND_ITEM_ID_PREFIX_HOLIDAY, "Holiday", CLASS_HOLIDAY));
        if (hasChanges) {
            legend.add(createLegendItem(LEGEND_ITEM_ID_CHANGE, "New availability, work week or location", "calendar-change"));
        }
        return legend;
    }

    private static Div createLegendItem(String id, String text, String className) {
        Span box = new Span();
        box.addClassNames("calendar-legend-box", className);
        Div item = new Div(box, new Span(text));
        item.setId(id);
        return item;
    }

    private Div createMonth(Month month, Map<LocalDate, String> changes) {
        Div days = new Div();
        days.addClassName("calendar-days");
        for (String name : List.of("M", "T", "W", "T", "F", "S", "S")) {
            Span weekday = new Span(name);
            weekday.addClassName("calendar-weekday");
            days.add(weekday);
        }
        LocalDate first = LocalDate.of(year, month, 1);
        first.datesUntil(first.plusMonths(1)).forEach(date -> days.add(createDay(date, changes)));
        // The first day starts in the column of its weekday
        days.getComponentAt(7).getElement().getStyle().set("grid-column-start", String.valueOf(first.getDayOfWeek().getValue()));
        return new Div(new H4(month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)), days);
    }

    private Button createYearButton(VaadinIcon icon, int newYear, String id) {
        Button button = new Button(icon.create(), event -> {
            year = newYear;
            show(user);
            if (yearChangeHandler != null) {
                yearChangeHandler.accept(newYear);
            }
        });
        button.setId(id);
        button.setAriaLabel(String.valueOf(newYear));
        button.setTooltipText(String.valueOf(newYear));
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        return button;
    }

    private static String describe(String type) {
        return switch (OffDayType.valueOf(type)) {
            case VACATION -> "Vacation";
            case SICK -> "Sick leave";
            case TRIP -> "Business trip";
            case HOLIDAY -> "Holiday";
            case AWAY -> "Away";
            case AWAY_UNPLANNED -> "Away, unplanned";
        };
    }

    /** Finds the days with a new availability, work week or location. The first entry of each kind is the start and no change. */
    private Map<LocalDate, String> findChanges() {
        Map<LocalDate, String> changes = new HashMap<>();
        addChanges(changes, "New availability", user.getAvailabilities().stream().map(Availability::getStart).toList());
        addChanges(changes, "New work week", user.getUserWorkWeeks().stream().map(UserWorkWeek::getStart).toList());
        addChanges(changes, "New location", user.getLocations().stream().map(Location::getStart).toList());
        return changes;
    }

    private static void addChanges(Map<LocalDate, String> changes, String text, List<LocalDate> starts) {
        starts.stream().filter(Objects::nonNull).sorted().skip(1).forEach(day -> changes.merge(day, text, (one, two) -> one + ", " + two));
    }

    /**
     * Shows a person.
     *
     * @param person the person with a calendar
     */
    public void show(User person) {
        user = person;
        removeAll();
        Div title = new Div(new H3(String.valueOf(year)), createYearButton(VaadinIcon.ANGLE_LEFT, year - 1, CALENDAR_PREV_YEAR_BTN),
                createYearButton(VaadinIcon.ANGLE_RIGHT, year + 1, CALENDAR_NEXT_YEAR_BTN));
        title.addClassName("calendar-title");
        Map<LocalDate, String> changes = findChanges();
        Div                    months  = new Div();
        months.addClassName("calendar-months");
        for (Month month : Month.values()) {
            months.add(createMonth(month, changes));
        }
        add(title, months, createLegend(changes.keySet().stream().anyMatch(day -> day.getYear() == year)));
    }
}
