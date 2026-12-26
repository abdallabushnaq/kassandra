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

import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.binder.ValidationException;
import com.vaadin.flow.data.validator.RangeValidator;
import com.vaadin.flow.data.value.ValueChangeMode;
import de.bushnaq.abdalla.kassandra.dto.Availability;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.rest.api.AvailabilityApi;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.util.Map;

@Slf4j
public class AvailabilityDialog extends FormDialog {
    /** Stable ID of the dialog help button. */
    public static final String HELP_BUTTON_ID = "availability-dialog-help-button";
    public static final String               AVAILABILITY_DIALOG           = "availability-dialog";
    public static final String               AVAILABILITY_PERCENTAGE_FIELD = "availability-percentage-field";
    public static final String               AVAILABILITY_START_DATE_FIELD = "availability-start-date-field";
    public static final String               CANCEL_BUTTON                 = "availability-dialog-cancel";
    public static final String               CONFIRM_BUTTON                = "availability-dialog-confirm";
    private final       Availability         availability;
    private final       AvailabilityApi      availabilityApi;
    private final       IntegerField         availabilityField             = new IntegerField("Availability");
    private final       Binder<Availability> binder                        = new Binder<>(Availability.class);
    private final       boolean              isNewAvailability;
    private final       Runnable             onSaveCallback;
    private final       DatePicker           startDateField                = new DatePicker("From");
    private final       User                 user;

    public AvailabilityDialog(Availability availability, User user, AvailabilityApi availabilityApi, Runnable onSaveCallback) {
        super(AVAILABILITY_DIALOG, availability != null ? "Edit availability" : "New availability", "help/availability-dialog.md", HELP_BUTTON_ID);
        this.availabilityApi   = availabilityApi;
        this.user              = user;
        this.onSaveCallback    = onSaveCallback;
        this.isNewAvailability = (availability == null);
        this.availability      = isNewAvailability ? new Availability() : availability;

        createForm();
        setButtons("Save", CONFIRM_BUTTON, "Cancel", CANCEL_BUTTON, this::save);
        configureFormBinder();
    }

    private void configureFormBinder() {
        // Start date binding with custom validator to ensure uniqueness
        binder.forField(startDateField)
                .asRequired("Choose the first day")
                .withValidator(this::validateStartDateUniqueness, "There is already an availability from this day")
                .bind(Availability::getStart, Availability::setStart);

        // Availability binding (as percentage, converting between 0-150% display and 0-1.5 stored value)
        binder.forField(availabilityField)
                .asRequired("Enter a share from 0 to 150")
                .withConverter(
                        value -> value != null ? value.floatValue() / 100 : 0.0f,  // Double to float and convert from percentage
                        value -> value != null ? Math.round(value * 100) : 0  // float to Double and convert to percentage
                )
                .withValidator(new RangeValidator<>("Enter a share from 0 to 150", Float::compare, 0.0f, 1.5f))
                .bind(Availability::getAvailability, Availability::setAvailability);

        // Load data into the form
        if (!isNewAvailability) {
            binder.readBean(availability);
            // If editing, convert the stored value (0-1.5) to percentage display (0-150)
            availabilityField.setValue(Math.round(availability.getAvailability() * 100));
        }
    }

    private void createForm() {
        startDateField.setI18n(createDateFormat());
        startDateField.setId(AVAILABILITY_START_DATE_FIELD);

        availabilityField.setHelperText("100 is full time, 50 is half of the working time");
        availabilityField.setSuffixComponent(new Span("%"));
        availabilityField.setId(AVAILABILITY_PERCENTAGE_FIELD);
        availabilityField.setValueChangeMode(ValueChangeMode.EAGER);

        addFields(createRow(startDateField, availabilityField));
    }

    private void save() {
        try {
            if (!check(binder)) {
                return;
            }

            // Write values to bean
            binder.writeBean(availability);

            // Ensure user association is set
            availability.setUser(user);

            // Save to backend
            if (isNewAvailability) {
                availabilityApi.persist(availability, user.getId());
            } else {
                availabilityApi.update(availability, user.getId());
            }

            // Notify success
            String message = isNewAvailability ? "Availability added" : "Availability changed";
            showSuccess(message);

            // Trigger refresh callback and close dialog
            onSaveCallback.run();
            close();
        } catch (ValidationException e) {
            // The messages are next to the fields
        } catch (Exception e) {
            log.error("Cannot save the availability", e);
            VaadinUtil.handleApiException(e, Map.of(), this::showDialogError);
        }
    }

    private boolean validateStartDateUniqueness(LocalDate date) {
        if (date == null) return true; // Let the required validator handle null values

        // If editing existing record and date hasn't changed, it's valid
        if (!isNewAvailability && availability.getStart().equals(date)) {
            return true;
        }

        // Check if any other availability record exists with the same date
        return user.getAvailabilities().stream().noneMatch(a -> date.equals(a.getStart()) && !a.equals(availability));
    }
}
