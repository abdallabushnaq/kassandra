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

package de.bushnaq.abdalla.kassandra.ui.dialog;

import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.binder.ValidationException;
import de.bushnaq.abdalla.kassandra.dto.OffDay;
import de.bushnaq.abdalla.kassandra.dto.OffDayType;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.rest.api.OffDayApi;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import de.bushnaq.abdalla.kassandra.ui.view.OffDayListView;
import lombok.extern.slf4j.Slf4j;
import net.sf.mpxj.ProjectCalendar;
import net.sf.mpxj.ProjectCalendarException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
public class OffDayDialog extends FormDialog {
    /** Stable ID of the dialog help button. */
    public static final String HELP_BUTTON_ID = "offday-dialog-help-button";
    public static final String               CANCEL_BUTTON           = "offday-dialog-cancel";
    public static final String               CONFIRM_BUTTON          = "offday-dialog-confirm";
    public static final String               OFFDAY_DIALOG           = "offday-dialog";
    public static final String               OFFDAY_END_DATE_FIELD   = "offday-end-date-field";
    public static final String               OFFDAY_START_DATE_FIELD = "offday-start-date-field";
    public static final String               OFFDAY_TYPE_FIELD       = "offday-type-field";
    private final       Binder<OffDay>       binder                  = new Binder<>(OffDay.class);
    private final       DatePicker           firstDayField           = new DatePicker("First day");
    private final       boolean              isNewOffDay;
    private final       DatePicker           lastDayField            = new DatePicker("Last day");
    private final       OffDay               offDay;
    private final       OffDayApi            offDayApi;
    private final       Runnable             onSaveCallback;
    private final       ComboBox<OffDayType> typeField               = new ComboBox<>("Type");
    private final       User                 user;

    public OffDayDialog(OffDay offDay, User user, OffDayApi offDayApi, Runnable onSaveCallback) {
        super(OFFDAY_DIALOG, offDay != null ? "Edit absence" : "New absence", "help/off-day-dialog.md", HELP_BUTTON_ID);
        this.offDayApi      = offDayApi;
        this.user           = user;
        this.onSaveCallback = onSaveCallback;
        this.isNewOffDay    = (offDay == null);
        this.offDay         = isNewOffDay ? new OffDay(LocalDate.now(), LocalDate.now(), OffDayType.VACATION) : offDay;

        createForm();
        setButtons("Save", CONFIRM_BUTTON, "Cancel", CANCEL_BUTTON, this::save);
        configureFormBinder();
    }

    private void configureFormBinder() {
        // Ensure offDay has user set and calendar is initialized for validation
        offDay.setUser(user);
        if (user.getCalendar() == null) {
            user.initialize();
        }

        // First day binding
        binder.forField(firstDayField)
                .asRequired("Choose the first day")
                .withValidator(date -> date == null || lastDayField.getValue() == null ||
                                !date.isAfter(lastDayField.getValue()),
                        "The first day is after the last day")
                .withValidator(this::validateDateRangeHasWorkingDays,
                        "There is no working day in this time")
                .bind(OffDay::getFirstDay, OffDay::setFirstDay);

        // Last day binding
        binder.forField(lastDayField)
                .asRequired("Choose the last day")
                .withValidator(date -> date == null || firstDayField.getValue() == null ||
                                !date.isBefore(firstDayField.getValue()),
                        "The last day is before the first day")
                .withValidator(this::validateDateRangeHasWorkingDays,
                        "There is no working day in this time")
                .bind(OffDay::getLastDay, OffDay::setLastDay);

        // Type binding
        binder.forField(typeField)
                .asRequired("Choose a type")
                .bind(OffDay::getType, OffDay::setType);

        // Load data into the form
        if (!isNewOffDay) {
            binder.readBean(offDay);
        } else {
            binder.readBean(new OffDay(LocalDate.now(), LocalDate.now(), OffDayType.VACATION));
        }
    }

    private void createForm() {
        firstDayField.setI18n(createDateFormat().setMaxErrorMessage("The first day is after the last day"));
        firstDayField.setId(OFFDAY_START_DATE_FIELD);

        lastDayField.setI18n(createDateFormat().setMinErrorMessage("The last day is before the first day"));
        lastDayField.setId(OFFDAY_END_DATE_FIELD);

        typeField.setItems(OffDayType.values());
        typeField.setItemLabelGenerator(OffDayListView::describeType);
        typeField.setId(OFFDAY_TYPE_FIELD);

        // Add validation for date range relationship
        firstDayField.addValueChangeListener(e -> {
            lastDayField.setMin(e.getValue());
            // Re-validate both fields when first day changes
            binder.validate();
        });
        lastDayField.addValueChangeListener(e -> {
            firstDayField.setMax(e.getValue());
            // Re-validate both fields when last day changes
            binder.validate();
        });

        addFields(typeField, createRow(firstDayField, lastDayField));
    }

    /**
     * Checks if a given date is a holiday (excluding user off-days like vacation, sick leave, or business trips).
     *
     * @param date The date to check
     * @return true if the date is a holiday, false otherwise
     */
    private boolean isHoliday(LocalDate date) {
        ProjectCalendar          calendar  = user.getCalendar();
        ProjectCalendarException exception = calendar.getException(date);
        if (exception == null) {
            return false;
        }

        String name = exception.getName();
        // Check if it's NOT a user off-day type (vacation, sick, or trip)
        // If it's an exception but not one of these types, it's a holiday
        return !name.equals(OffDayType.VACATION.name())
                && !name.equals(OffDayType.SICK.name())
                && !name.equals(OffDayType.TRIP.name());
    }

    /**
     * Checks if a given date falls on a structurally non-working day according to the user's
     * effective work-week definition for that date. Ignores holiday and off-day exceptions.
     *
     * @param date The date to check
     * @return true if the date is a non-working day in the applicable work week, false otherwise
     */
    private boolean isWeekend(LocalDate date) {
        return !user.isWorkingDay(date);
    }

    private void save() {
        try {
            if (!check(binder)) {
                return;
            }

            // Write values to bean
            binder.writeBean(offDay);

            // Ensure user association is set (should already be set, but ensure it)
            offDay.setUser(user);

            // Split the off-day range to exclude weekends and holidays
            // This will succeed because the validator already checked that working days exist
            List<OffDay> splitOffDays = splitOffDayExcludingWeekendsAndHolidays(
                    offDay.getFirstDay(),
                    offDay.getLastDay(),
                    offDay.getType()
            );

            // Save to backend - save each split off-day separately
            if (isNewOffDay) {
                for (OffDay splitOffDay : splitOffDays) {
                    offDayApi.persist(splitOffDay, user.getId());
                }
            } else {
                // For updates, we need to handle differently - just save the first split for now
                // In a real scenario, you might want to delete the old one and create multiple new ones
                for (OffDay splitOffDay : splitOffDays) {
                    if (splitOffDay == splitOffDays.getFirst()) {
                        // Update the first one with the original ID
                        splitOffDay.setId(offDay.getId());
                        offDayApi.update(splitOffDay, user.getId());
                    } else {
                        // Persist additional split ranges as new records
                        offDayApi.persist(splitOffDay, user.getId());
                    }
                }
            }

            // Notify success
            String message;
            if (splitOffDays.size() == 1) {
                message = isNewOffDay ? "Absence added" : "Absence changed";
            } else {
                message = splitOffDays.size() + " absences saved, without weekends and holidays";
            }
            showSuccess(message);

            // Trigger refresh callback and close dialog
            onSaveCallback.run();
            close();
        } catch (ValidationException e) {
            // The messages are next to the fields
        } catch (Exception e) {
            if (e instanceof ResponseStatusException conflict && HttpStatus.CONFLICT.equals(conflict.getStatusCode())) {
                setFieldError(lastDayField, conflict.getReason());
                setFieldError(firstDayField, conflict.getReason());
            } else {
                log.error("Cannot save the absence", e);
                VaadinUtil.handleApiException(e, Map.of(), this::showDialogError);
            }
        }
    }

    /**
     * Splits an off-day range into multiple ranges, excluding weekends and holidays.
     * This ensures that vacation, sick leave, or business trips never fall on weekends or holidays.
     *
     * @param firstDay The first day of the off-day range
     * @param lastDay  The last day of the off-day range
     * @param type     The type of off-day (vacation, sick leave, or business trip)
     * @return A list of OffDay objects with weekends and holidays excluded
     */
    private List<OffDay> splitOffDayExcludingWeekendsAndHolidays(LocalDate firstDay, LocalDate lastDay, OffDayType type) {
        List<OffDay> result = new ArrayList<>();

        LocalDate rangeStart = null;
        LocalDate current    = firstDay;

        while (!current.isAfter(lastDay)) {
            boolean isWeekend = isWeekend(current);
            boolean isHoliday = isHoliday(current);

            if (!isWeekend && !isHoliday) {
                // This is a valid working day - include it in the range
                if (rangeStart == null) {
                    rangeStart = current;
                }
            } else {
                // This is a weekend or holiday - end the current range if one exists
                if (rangeStart != null) {
                    OffDay splitOffDay = new OffDay(rangeStart, current.minusDays(1), type);
                    //todo we might be overwriting created here
                    //todo we might be overwriting updated here
                    splitOffDay.setUser(user);
                    result.add(splitOffDay);
                    rangeStart = null;
                }
            }

            current = current.plusDays(1);
        }

        // Add the final range if one is still open
        if (rangeStart != null) {
            OffDay splitOffDay = new OffDay(rangeStart, lastDay, type);
            //todo we might be overwriting created here
            //todo we might be overwriting updated here
            splitOffDay.setUser(user);
            result.add(splitOffDay);
        }

        return result;
    }

    /**
     * Validates that the date range contains at least one working day (excluding weekends and holidays).
     *
     * @param date The date to validate (can be either firstDay or lastDay)
     * @return true if the range contains at least one working day, false otherwise
     */
    private boolean validateDateRangeHasWorkingDays(LocalDate date) {
        if (date == null) return true; // Let the required validator handle null values

        LocalDate firstDay = firstDayField.getValue();
        LocalDate lastDay  = lastDayField.getValue();

        // Both dates must be set to perform this validation
        if (firstDay == null || lastDay == null) {
            return true; // Let the required validators handle missing dates
        }

        // Check if the date range is valid (first <= last)
        if (firstDay.isAfter(lastDay)) {
            return true; // Let the date comparison validators handle this
        }

        // Check if there's at least one working day in the range
        List<OffDay> splitOffDays = splitOffDayExcludingWeekendsAndHolidays(firstDay, lastDay, OffDayType.VACATION);
        return !splitOffDays.isEmpty();
    }
}
