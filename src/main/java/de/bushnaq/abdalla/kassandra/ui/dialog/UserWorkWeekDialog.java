/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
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
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.binder.ValidationException;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.dto.UserWorkWeek;
import de.bushnaq.abdalla.kassandra.dto.WorkWeek;
import de.bushnaq.abdalla.kassandra.rest.api.UserWorkWeekApi;
import de.bushnaq.abdalla.kassandra.rest.api.WorkWeekApi;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Dialog for assigning a global {@link WorkWeek} to a {@link User} with an effective start date.
 * Mirrors the pattern of {@link LocationDialog}.
 */
@Slf4j
public class UserWorkWeekDialog extends FormDialog {
    /** Stable ID of the dialog help button. */
    public static final String HELP_BUTTON_ID = "user-work-week-dialog-help-button";

    public static final String CANCEL_BUTTON         = "user-work-week-dialog-cancel";
    public static final String CONFIRM_BUTTON        = "user-work-week-dialog-confirm";
    public static final String START_DATE_FIELD      = "user-work-week-start-date-field";
    public static final String USER_WORK_WEEK_DIALOG = "user-work-week-dialog";
    public static final String WORK_WEEK_COMBO_FIELD = "user-work-week-combo-field";

    private final Binder<UserWorkWeek> binder          = new Binder<>(UserWorkWeek.class);
    private final boolean              isEditMode;
    private final Runnable             onSaveCallback;
    private final DatePicker           startDatePicker = new DatePicker("From");
    private final User                 user;
    private final UserWorkWeek         userWorkWeek;
    private final UserWorkWeekApi      userWorkWeekApi;
    private final WorkWeekApi          workWeekApi;
    private final ComboBox<WorkWeek>   workWeekCombo   = new ComboBox<>("Work week");

    /**
     * Opens the dialog.
     *
     * @param userWorkWeek    existing assignment to edit, or {@code null} to create
     * @param user            the user to whom the work week is assigned
     * @param userWorkWeekApi REST API stub for assignments
     * @param workWeekApi     REST API stub for global work weeks
     * @param onSaveCallback  called after a successful save
     */
    public UserWorkWeekDialog(UserWorkWeek userWorkWeek, User user,
                              UserWorkWeekApi userWorkWeekApi, WorkWeekApi workWeekApi, Runnable onSaveCallback) {
        super(USER_WORK_WEEK_DIALOG, userWorkWeek != null ? "Edit work week" : "New work week", "help/user-work-week-dialog.md", HELP_BUTTON_ID);
        this.userWorkWeek    = userWorkWeek != null ? userWorkWeek : new UserWorkWeek();
        this.user            = user;
        this.userWorkWeekApi = userWorkWeekApi;
        this.workWeekApi     = workWeekApi;
        this.onSaveCallback  = onSaveCallback;
        this.isEditMode      = userWorkWeek != null;

        createContent();
        setButtons("Save", CONFIRM_BUTTON, "Cancel", CANCEL_BUTTON, this::save);
        configureBinder();
    }

    // -------------------------------------------------------------------------

    private void configureBinder() {
        binder.forField(workWeekCombo)
                .asRequired("Choose a work week")
                .bind(UserWorkWeek::getWorkWeek, UserWorkWeek::setWorkWeek);

        binder.forField(startDatePicker)
                .asRequired("Choose the first day")
                .withValidator(this::validateStartDateUniqueness, "There is already a work week from this day")
                .bind(UserWorkWeek::getStart, UserWorkWeek::setStart);

        if (isEditMode) {
            binder.readBean(this.userWorkWeek);
        } else {
            binder.readBean(new UserWorkWeek());
            startDatePicker.setValue(LocalDate.now());
        }
    }

    private void createContent() {
        // Populate work week combo box
        workWeekCombo.setId(WORK_WEEK_COMBO_FIELD);
        workWeekCombo.setAllowCustomValue(false);
        workWeekCombo.setItemLabelGenerator(WorkWeek::getName);
        List<WorkWeek> allWorkWeeks = workWeekApi.getAll();
        workWeekCombo.setItems(allWorkWeeks);

        // Start date picker
        startDatePicker.setId(START_DATE_FIELD);
        startDatePicker.setI18n(createDateFormat());

        addFields(workWeekCombo, startDatePicker);
    }

    private void save() {
        if (!check(binder)) {
            return;
        }
        try {
            binder.writeBean(userWorkWeek);
        } catch (ValidationException ex) {
            return; // Validation errors are shown inline
        }
        try {
            if (isEditMode) {
                userWorkWeekApi.update(userWorkWeek, user.getId());
            } else {
                userWorkWeek.setUser(user);
                userWorkWeekApi.persist(userWorkWeek, user.getId());
            }
            onSaveCallback.run();
            close();
        } catch (Exception ex) {
            log.error("Cannot save the work week", ex);
            VaadinUtil.handleApiException(ex, Map.of(), this::showDialogError);
        }
    }

    private boolean validateStartDateUniqueness(LocalDate date) {
        if (date == null || user == null) return true;
        return user.getUserWorkWeeks().stream()
                .filter(uww -> !isEditMode || !uww.getId().equals(userWorkWeek.getId()))
                .noneMatch(uww -> date.equals(uww.getStart()));
    }
}
