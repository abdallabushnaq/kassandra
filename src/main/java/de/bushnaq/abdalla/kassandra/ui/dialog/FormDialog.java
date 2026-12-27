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

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Focusable;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.shared.HasValidationProperties;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.binder.BindingValidationStatus;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;

/**
 * The common layout and behavior of all dialogs: the title, help and close at the top, the fields below each other,
 * and the buttons at the bottom right.
 * <p>
 * Enter does the same as the main button, Escape closes the dialog. The main button can always be clicked. If something
 * is missing or wrong, the message is shown next to the field, and the dialog stays open.
 * </p>
 */
public class FormDialog extends Dialog {
    /** Added to the ID of a dialog, this is the ID of its title. */
    public static final  String TITLE_SUFFIX = "-title";
    /** Added to the ID of a dialog, this is the ID of the button in its corner that closes it. */
    public static final  String CLOSE_SUFFIX = "-close";
    /** Shift and Enter is used by date fields to finish the input, so it does not save. */
    private static final String ENTER_FILTER = "event.key === 'Enter' && !event.shiftKey && !event.ctrlKey && !event.altKey && !event.metaKey && !event.repeat && !event.defaultPrevented"
            + " && event.target.closest('.form-dialog') === element" // not from a dialog that was opened by this one
            + " && !event.target.closest('vaadin-text-area, vaadin-button, vaadin-select, a, .help-drawer')";

    private final Div      body         = new Div();
    private final Button   closeButton;
    private       Runnable confirm;
    private       Button   confirmButton;
    private final Span     errorMessage = new Span();
    private final Div      titles       = new Div();

    /**
     * Creates a dialog without buttons. Add them with {@link #setButtons}.
     *
     * @param id           ID of the dialog
     * @param title        title, for example "Edit product"
     * @param helpResource help of this dialog, or {@code null} without help
     * @param helpButtonId ID of the help button, or {@code null} without help
     */
    protected FormDialog(String id, String title, String helpResource, String helpButtonId) {
        setId(id);
        addClassName("form-dialog");
        setWidth("500px");
        H2 heading = new H2(title);
        heading.setId(id + TITLE_SUFFIX);
        titles.addClassName("form-dialog-titles");
        titles.add(heading);
        getHeader().add(titles);
        if (helpResource != null) {
            HelpDrawer helpDrawer = new HelpDrawer(title, helpResource, true);
            getHeader().add(helpDrawer.createToggleButton(helpButtonId));
            super.add(helpDrawer);
            addOpenedChangeListener(event -> {
                if (!event.isOpened()) {
                    helpDrawer.close();
                }
            });
        }
        closeButton = new Button(VaadinIcon.CLOSE_SMALL.create(), event -> close());
        closeButton.setId(id + CLOSE_SUFFIX);
        closeButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        closeButton.setAriaLabel("Close");
        closeButton.setTooltipText("Close (Escape)");
        getHeader().add(closeButton);

        errorMessage.addClassName("form-dialog-error");
        errorMessage.getElement().setAttribute("role", "alert");
        errorMessage.setVisible(false);
        body.addClassName("form-dialog-body");
        body.add(errorMessage);
        super.add(body);
        getElement().addEventListener("keydown", event -> {
            if (isOpened()) {
                confirm();
            }
        }).setFilter(ENTER_FILTER);
    }

    /** Adds fields below each other. */
    protected final void addFields(Component... fields) {
        body.add(fields);
    }

    /**
     * Creates a row for fields that belong together, for example a first and a last day. On a narrow window they are
     * below each other.
     *
     * @param fields the fields
     * @return the row
     */
    protected static Div createRow(Component... fields) {
        Div row = new Div(fields);
        row.addClassName("form-dialog-row");
        return row;
    }

    /**
     * Sets the buttons. The main button is at the right.
     *
     * @param confirmText text of the main button, for example "Save"
     * @param confirmId   ID of the main button
     * @param cancelText  text of the button that closes the dialog, or {@code null} without this button
     * @param cancelId    ID of the button that closes the dialog
     * @param action      what the main button and Enter do
     * @return the main button
     */
    protected final Button setButtons(String confirmText, String confirmId, String cancelText, String cancelId, Runnable action) {
        if (cancelText != null) {
            Button cancelButton = new Button(cancelText, event -> close());
            cancelButton.setId(cancelId);
            getFooter().add(cancelButton);
        }
        confirmButton = new Button(confirmText, event -> confirm());
        confirmButton.setId(confirmId);
        confirmButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        confirm = action;
        getFooter().add(confirmButton);
        return confirmButton;
    }

    /** Shows a line above the title, for example the sprint of a task. */
    protected final void setContext(String text) {
        Span context = new Span(text);
        context.addClassName("form-dialog-context");
        titles.addComponentAsFirst(context);
    }

    /** Shows a line below the title. */
    protected final void setSubtitle(String text) {
        Span subtitle = new Span(text);
        subtitle.addClassName("form-dialog-subtitle");
        titles.add(subtitle);
    }

    /** Moves the cursor to a field when the dialog opens. */
    protected final void setFirstField(Focusable<?> field) {
        addOpenedChangeListener(event -> {
            if (event.isOpened()) {
                field.focus();
            }
        });
    }

    /**
     * Checks all fields. The first field with wrong input gets the cursor.
     *
     * @param binder the fields
     * @return true if the input can be saved
     */
    protected static boolean check(Binder<?> binder) {
        var status = binder.validate();
        status.getFieldValidationErrors().stream().map(BindingValidationStatus::getField)
                .filter(Focusable.class::isInstance).map(Focusable.class::cast).findFirst().ifPresent(Focusable::focus);
        return status.isOk();
    }

    /**
     * Shows or removes the message of a field.
     *
     * @param field   the field
     * @param message the message, or {@code null} if the input is right
     */
    protected static void setFieldError(HasValidationProperties field, String message) {
        field.setErrorMessage(message);
        field.setInvalid(message != null);
        if (message != null && field instanceof Focusable<?> focusable) {
            focusable.focus();
        }
    }

    /**
     * Shows a message that does not belong to a field, for example a missing right.
     *
     * @param message the message, or {@code null} to remove it
     */
    public final void showDialogError(String message) {
        errorMessage.setText(message == null ? "" : message);
        errorMessage.setVisible(message != null);
    }

    /** Tells that something was saved. */
    protected static void showSuccess(String message) {
        Notification.show(message, 3000, Notification.Position.BOTTOM_END).addThemeVariants(NotificationVariant.LUMO_SUCCESS);
    }

    /** The way all dialogs show and read dates. A field with a first or last possible day also needs a message for it. */
    protected static DatePicker.DatePickerI18n createDateFormat() {
        return new DatePicker.DatePickerI18n().setDateFormat("yyyy-MM-dd").setBadInputErrorMessage("Write a day such as 2026-03-23");
    }

    private void confirm() {
        if (confirm != null && confirmButton.isEnabled()) {
            showDialogError(null);
            confirm.run();
        }
    }
}
