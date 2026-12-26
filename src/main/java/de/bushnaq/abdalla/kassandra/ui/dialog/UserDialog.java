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

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.value.ValueChangeMode;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.AvatarService;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.GeneratedImageResult;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.dto.util.AvatarPrompt;
import de.bushnaq.abdalla.kassandra.dto.util.AvatarUtil;
import de.bushnaq.abdalla.kassandra.rest.api.LocationApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserWorkWeekApi;
import de.bushnaq.abdalla.kassandra.rest.api.WorkWeekApi;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import de.focus_shift.jollyday.core.HolidayManager;
import de.focus_shift.jollyday.core.ManagerParameters;
import lombok.extern.slf4j.Slf4j;

import java.awt.*;
import java.time.LocalDate;
import java.util.*;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * A reusable dialog for creating and editing users.
 */
@Slf4j
public class UserDialog extends FormDialog {
    /** Stable ID of the dialog help button. */
    public static final String HELP_BUTTON_ID = "user-dialog-help-button";
    /** Stable ID of the role selection. */
    public static final String ROLES_FIELD_ID = "user-dialog-roles";

    public static final String                 CANCEL_BUTTON                 = "cancel-user-button";
    public static final String                 CONFIRM_BUTTON                = "save-user-button";
    public static final String                 GENERATE_IMAGE_BUTTON         = "generate-user-image-button";
    public static final String                 USER_DIALOG                   = "user-dialog";
    public static final String                 USER_EMAIL_FIELD              = "user-email-field";
    public static final String                 USER_FIRST_WORKING_DAY_PICKER = "user-first-working-day-picker";
    public static final String                 USER_LAST_WORKING_DAY_PICKER  = "user-last-working-day-picker";
    public static final String                 USER_LOCATION_COUNTRY_COMBO   = "user-location-country-combo";
    public static final String                 USER_LOCATION_STATE_COMBO     = "user-location-state-combo";
    public static final String                 USER_NAME_FIELD               = "user-name-field";
    public static final String                 USER_WORK_WEEK_COMBO          = "user-work-week-combo";
    private final       Image                  avatarPreview;
    private final       AvatarService          avatarService;
    private final       AvatarUpdateRequest    avatarUpdateRequest;
    private             AvatarUpdateRequest    generatedImages;
    private final       Binder<User>           binder;
    private final       EmailField             emailField;
    private final       DatePicker             firstWorkingDayPicker;
    private final       boolean                isEditMode;
    private final       DatePicker             lastWorkingDayPicker;
    private final       LocationApi            locationApi;
    /**
     * ComboBox for country selection; only initialised in create mode (null in edit mode).
     */
    private final       ComboBox<String>       locationCountryComboBox;
    /**
     * ComboBox for state/region selection; only initialised in create mode (null in edit mode).
     */
    private final       ComboBox<String>       locationStateComboBox;
    private final       TextField              nameField;
    private final       Image                  nameFieldAvatar;
    private final       CheckboxGroup<String>  rolesCheckboxGroup;
    private final       StableDiffusionService stableDiffusionService;
    private final       User                   user;
    private final       UserApi                userApi;
    private final       UserWorkWeekApi        userWorkWeekApi;
    /**
     * ComboBox for selecting the initial work week; only initialised in create mode (null in edit mode).
     */
    private final       ComboBox<WorkWeek>     workWeekComboBox;

    /**
     * Creates a dialog for creating or editing a user.
     *
     * @param user                   The user to edit, or {@code null} for creating a new user
     * @param avatarService          The avatar generation service
     * @param stableDiffusionService The AI image generation service (optional, can be null)
     * @param userApi                The user API for saving user data
     * @param workWeekApi            REST client for global work weeks (used in create mode to populate the combo box)
     * @param userWorkWeekApi        REST client for user work-week assignments (used to create the initial assignment)
     * @param locationApi            REST client for user locations (used to create the initial location in create mode)
     */
    public UserDialog(User user, AvatarService avatarService, StableDiffusionService stableDiffusionService, UserApi userApi,
                      WorkWeekApi workWeekApi, UserWorkWeekApi userWorkWeekApi, LocationApi locationApi) {
        super(USER_DIALOG, user != null ? "Edit person" : "New person", "help/user-dialog.md", HELP_BUTTON_ID);
        this.user                   = user;
        this.avatarService          = avatarService;
        this.stableDiffusionService = stableDiffusionService;
        this.userApi                = userApi;
        this.userWorkWeekApi        = userWorkWeekApi;
        this.locationApi            = locationApi;
        isEditMode                  = user != null;
        this.binder                 = new Binder<>(User.class);

        if (isEditMode)
            this.avatarUpdateRequest = userApi.getAvatarFull(user.getId());
        else
            this.avatarUpdateRequest = null;

        // Name field
        {
            nameField = new TextField("Name");
            nameField.setId(USER_NAME_FIELD);
            nameField.setWidthFull();
            nameField.setValueChangeMode(ValueChangeMode.EAGER);

            nameFieldAvatar = new Image();
            nameFieldAvatar.setVisible(isEditMode); // a new entry has no picture yet
            nameFieldAvatar.setWidth("20px");
            nameFieldAvatar.setHeight("20px");
            nameFieldAvatar.getStyle()
                    .set("border-radius", "4px")
                    .set("object-fit", "cover");
            if (isEditMode) {
                nameFieldAvatar.setSrc(user.getAvatarUrl());
            }

            nameField.setPrefixComponent(nameFieldAvatar);
            binder.forField(nameField)
                    .asRequired("Give the person a name")
                    .withValidator(name -> !name.isBlank(), "Give the person a name")
                    .bind(User::getName, User::setName);
        }

        // AI Image generation button (only show if service is available)
        {
            Button generateImageButton = null;
            if (stableDiffusionService != null && stableDiffusionService.isAvailable()) {
                generateImageButton = new Button(new Icon(VaadinIcon.MAGIC));
                generateImageButton.setId(GENERATE_IMAGE_BUTTON);
                generateImageButton.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_PRIMARY);
                generateImageButton.getStyle().set("color", "var(--lumo-primary-contrast-color)");
                generateImageButton.addClickListener(e -> openImagePromptDialog());

                // Disable button if name field is empty
                boolean isNameEmpty = nameField.isEmpty();
                generateImageButton.setEnabled(!isNameEmpty);
                if (isNameEmpty) {
                    generateImageButton.addThemeVariants(ButtonVariant.LUMO_CONTRAST);
                    generateImageButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
                }
            }

            // Enable/disable button when name field changes
            final Button finalGenerateImageButton = generateImageButton;
            if (finalGenerateImageButton != null) {
                nameField.addValueChangeListener(e -> {
                    boolean isEmpty = e.getValue().trim().isEmpty();
                    finalGenerateImageButton.setEnabled(!isEmpty);

                    // Update button appearance based on state
                    if (isEmpty) {
                        finalGenerateImageButton.addThemeVariants(ButtonVariant.LUMO_CONTRAST);
                        finalGenerateImageButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
                    } else {
                        finalGenerateImageButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
                        finalGenerateImageButton.removeThemeVariants(ButtonVariant.LUMO_CONTRAST);
                    }
                });
            }

            // Layout for name field and button
            HorizontalLayout nameRow = new HorizontalLayout();
            nameRow.setWidthFull();
            nameRow.setAlignItems(FlexComponent.Alignment.END);
            nameRow.add(nameField);
            if (generateImageButton != null) {
                nameRow.add(generateImageButton);
            }
            nameRow.expand(nameField);
            addFields(nameRow);
        }

        // Avatar preview (if image exists or will be generated)
        {
            avatarPreview = new Image();
            avatarPreview.setWidth("64px");
            avatarPreview.setHeight("64px");
            avatarPreview.getStyle()
                    .set("border-radius", "4px")
                    .set("object-fit", "cover")
                    .set("border", "1px solid var(--lumo-contrast-20pct)");
            avatarPreview.setVisible(false);

            addFields(avatarPreview);
        }

        // Email field
        {
            emailField = new EmailField("Email");
            emailField.setId(USER_EMAIL_FIELD);
            emailField.setWidthFull();
            emailField.setValueChangeMode(ValueChangeMode.EAGER);

            binder.forField(emailField)
                    .asRequired("Enter an email address")
                    .withValidator(email -> email.contains("@"), "This is not an email address")
                    .bind(User::getEmail, User::setEmail);
        }
        // First working day picker
        {
            firstWorkingDayPicker = new DatePicker("First working day");
            firstWorkingDayPicker.setI18n(createDateFormat().setMaxErrorMessage("The first working day is after the last one"));
            firstWorkingDayPicker.setId(USER_FIRST_WORKING_DAY_PICKER);
            firstWorkingDayPicker.setWidthFull();
        }

        // Last working day picker
        {
            lastWorkingDayPicker = new DatePicker("Last working day");
            lastWorkingDayPicker.setI18n(createDateFormat().setMinErrorMessage("The last working day is before the first one"));
            lastWorkingDayPicker.setId(USER_LAST_WORKING_DAY_PICKER);
            lastWorkingDayPicker.setWidthFull();
        }

        // Add validation to ensure last working day is after first working day
        firstWorkingDayPicker.addValueChangeListener(event -> {
            lastWorkingDayPicker.setMin(event.getValue());
        });

        lastWorkingDayPicker.addValueChangeListener(event -> {
            firstWorkingDayPicker.setMax(event.getValue());
        });

        if (isEditMode) {
            firstWorkingDayPicker.setValue(user.getFirstWorkingDay());
            lastWorkingDayPicker.setValue(user.getLastWorkingDay());
        }

        addFields(emailField, createRow(firstWorkingDayPicker, lastWorkingDayPicker));

        // Roles selection (checkbox group)
        {
            rolesCheckboxGroup = new CheckboxGroup<>();
            rolesCheckboxGroup.setId(ROLES_FIELD_ID);
            rolesCheckboxGroup.setLabel("Roles");
            rolesCheckboxGroup.setItems("ADMIN", "USER");

            if (isEditMode) {
                // Set selected roles for existing user
                rolesCheckboxGroup.setValue(user.getRoleList().stream()
                        .filter(role -> role.equals("ADMIN") || role.equals("USER"))
                        .collect(java.util.stream.Collectors.toSet()));
            } else {
                // Default to USER role for new users
                rolesCheckboxGroup.setValue(java.util.Set.of("USER"));
            }

            binder.forField(rolesCheckboxGroup)
                    .withValidator(roles -> !roles.isEmpty(), "Choose at least one role")
                    .bind(person -> rolesCheckboxGroup.getValue(), (person, roles) -> person.setRoleList(roles.stream().toList()));
            addFields(rolesCheckboxGroup);
        }

        // Initial location selection — country + state (create mode only)
        if (!isEditMode) {
            locationCountryComboBox = new ComboBox<>("Country");
            locationCountryComboBox.setId(USER_LOCATION_COUNTRY_COMBO);
            locationCountryComboBox.setAllowCustomValue(false);
            locationCountryComboBox.setWidthFull();
            populateCountries();

            locationStateComboBox = new ComboBox<>("Region");
            locationStateComboBox.setId(USER_LOCATION_STATE_COMBO);
            locationStateComboBox.setAllowCustomValue(false);
            locationStateComboBox.setWidthFull();
            locationStateComboBox.setEnabled(false);

            locationCountryComboBox.addValueChangeListener(event -> {
                if (event.getValue() != null) {
                    populateStates(event.getValue());
                } else {
                    locationStateComboBox.setItems(new HashSet<>());
                    locationStateComboBox.setEnabled(false);
                }
            });

            // The location and the work week are saved separately, so nothing is written to the person
            binder.forField(locationCountryComboBox).asRequired("Choose a country").bind(person -> locationCountryComboBox.getValue(), (person, country) -> { });
            binder.forField(locationStateComboBox).asRequired("Choose a region").bind(person -> locationStateComboBox.getValue(), (person, region) -> { });
            addFields(createRow(locationCountryComboBox, locationStateComboBox));
        } else {
            locationCountryComboBox = null;
            locationStateComboBox   = null;
        }

        // Initial work week selection (create mode only)
        if (!isEditMode) {
            List<WorkWeek> allWorkWeeks = workWeekApi.getAll();
            workWeekComboBox = new ComboBox<>("Work week");
            workWeekComboBox.setId(USER_WORK_WEEK_COMBO);
            workWeekComboBox.setAllowCustomValue(false);
            workWeekComboBox.setWidthFull();
            workWeekComboBox.setItemLabelGenerator(WorkWeek::getName);
            workWeekComboBox.setItems(allWorkWeeks);
            // Auto-select when there is only one option
            if (allWorkWeeks.size() == 1) {
                workWeekComboBox.setValue(allWorkWeeks.getFirst());
            }
            binder.forField(workWeekComboBox).asRequired("Choose a work week").bind(person -> workWeekComboBox.getValue(), (person, workWeek) -> { });
            addFields(workWeekComboBox);
        } else {
            workWeekComboBox = null;
        }

        setButtons("Save", CONFIRM_BUTTON, "Cancel", CANCEL_BUTTON, this::save);

        if (isEditMode) {
            binder.readBean(user);
        } else {
            binder.readBean(new User());
        }

        setFirstField(nameField);
    }

    private void handleGeneratedImage(AvatarUpdateRequest request) {
        generatedImages = request;
        // Update UI from callback (might be from async thread)
        getUI().ifPresent(ui -> ui.access(() -> {
            String imageUrl = VaadinUtil.dataUriFromBytes(request.getLightAvatarImage());
            if (imageUrl != null) {
                // Show preview
                avatarPreview.setSrc(imageUrl);
                avatarPreview.setVisible(true);

                // Works for new and existing entries, because it is a data URL
                nameFieldAvatar.setSrc(imageUrl);
                nameFieldAvatar.setVisible(true);
            }

            showSuccess("Avatar set successfully");

            // Push the UI update
            ui.push();
        }));
    }

    private void openImagePromptDialog() {
        AvatarUpdateRequest values = generatedImages != null ? generatedImages : avatarUpdateRequest;
        if (values == null) {
            values = new AvatarUpdateRequest();
        }
        if (values.getAvatarPrompt() == null) {
            values.setAvatarPrompt(AvatarPrompt.getDefaultAvatarPrompt(nameField.getValue()));
        }
        if (values.getNegativePrompt() == null) {
            values.setNegativePrompt(AvatarPrompt.getDefaultAvatarNegativePrompt());
        }

        ImagePromptDialog imageDialog = new ImagePromptDialog(
                avatarService, stableDiffusionService, values, nameField.getValue(), "user", false, this::handleGeneratedImage);
        imageDialog.open();
    }

    /**
     * Populates the country combo box with all countries supported by jollyday,
     * sorted by their display name in the current locale.
     */
    private void populateCountries() {
        Set<String> countryCodeSet = new HashSet<>(HolidayManager.getSupportedCalendarCodes());

        List<String> sortedCodes = countryCodeSet.stream()
                .sorted((c1, c2) -> new Locale("", c1).getDisplayCountry()
                        .compareTo(new Locale("", c2).getDisplayCountry()))
                .collect(Collectors.toList());

        locationCountryComboBox.setItems(sortedCodes);
        locationCountryComboBox.setItemLabelGenerator(code -> {
            Locale locale = new Locale("", code);
            return locale.getDisplayCountry() + " (" + code + ")";
        });
    }

    /**
     * Populates the state combo box for the given country code, enabling it when states are found.
     *
     * @param countryCode ISO 3166-1 alpha-2 country code
     */
    private void populateStates(String countryCode) {
        try {
            HolidayManager manager      = HolidayManager.getInstance(ManagerParameters.create(countryCode));
            Set<String>    stateCodeSet = new HashSet<>(manager.getCalendarHierarchy().getChildren().keySet());

            if (stateCodeSet.isEmpty()) {
                stateCodeSet.add(countryCode);
            }

            Function<String, String> getDesc = stateCode -> {
                if (stateCode.equals(countryCode)) {
                    return "All of " + new Locale("", countryCode).getDisplayCountry();
                }
                try {
                    String desc = manager.getCalendarHierarchy().getChildren().get(stateCode).getDescription();
                    if (desc != null && !desc.isEmpty()) return desc;
                } catch (Exception ignored) {
                }
                return stateCode;
            };

            List<String> sortedStates = stateCodeSet.stream()
                    .sorted((c1, c2) -> getDesc.apply(c1).compareTo(getDesc.apply(c2)))
                    .collect(Collectors.toList());

            locationStateComboBox.setItems(sortedStates);
            locationStateComboBox.setItemLabelGenerator(stateCode -> {
                if (stateCode.equals(countryCode)) {
                    return "All of " + new Locale("", countryCode).getDisplayCountry();
                }
                try {
                    String desc = manager.getCalendarHierarchy().getChildren().get(stateCode).getDescription();
                    if (desc != null && !desc.isEmpty()) return desc + " (" + stateCode + ")";
                } catch (Exception ignored) {
                }
                return stateCode;
            });
            locationStateComboBox.setEnabled(true);
        } catch (Exception ex) {
            setFieldError(locationCountryComboBox, "The regions of this country cannot be loaded");
            locationStateComboBox.setEnabled(false);
        }
    }

    /** The working days are optional. Only text that is not a day and a wrong order are mistakes. */
    private boolean checkWorkingDays() {
        for (DatePicker field : List.of(firstWorkingDayPicker, lastWorkingDayPicker)) {
            if (field.getValue() == null && field.isInvalid()) {
                field.focus();
                return false;
            }
        }
        LocalDate first = firstWorkingDayPicker.getValue();
        LocalDate last  = lastWorkingDayPicker.getValue();
        setFieldError(firstWorkingDayPicker, null);
        setFieldError(lastWorkingDayPicker, first != null && last != null && last.isBefore(first) ? "The last working day is before the first one" : null);
        return !lastWorkingDayPicker.isInvalid();
    }

    private void save() {
        if (!check(binder) || !checkWorkingDays()) {
            return;
        }
        User userToSave;
        if (isEditMode) {
            userToSave = user;
        } else {
            userToSave = new User();
        }

        userToSave.setName(nameField.getValue().trim());
        userToSave.setEmail(emailField.getValue().trim());

        userToSave.setRoleList(rolesCheckboxGroup.getValue().stream().toList());

        userToSave.setFirstWorkingDay(firstWorkingDayPicker.getValue());
        userToSave.setLastWorkingDay(lastWorkingDayPicker.getValue());

        AvatarUpdateRequest images = generatedImages;
        if (images == null && avatarUpdateRequest == null) {
            images = new AvatarUpdateRequest();
        }
        if (images != null) {
            if (avatarUpdateRequest == null) {
                if (images.getLightAvatarImage() == null) {
                    GeneratedImageResult light = stableDiffusionService.generateDefaultLightAvatar("user");
                    images.setLightAvatarImage(light.getResizedImage());
                    images.setLightAvatarImageOriginal(light.getOriginalImage());
                }
                if (images.getDarkAvatarImage() == null) {
                    GeneratedImageResult dark = stableDiffusionService.generateDefaultDarkAvatar("user");
                    images.setDarkAvatarImage(dark.getResizedImage());
                    images.setDarkAvatarImageOriginal(dark.getOriginalImage());
                }
                if (images.getAvatarPrompt() == null) {
                    images.setAvatarPrompt(AvatarPrompt.getDefaultAvatarPrompt(nameField.getValue()));
                }
                if (images.getNegativePrompt() == null) {
                    images.setNegativePrompt(AvatarPrompt.getDefaultAvatarNegativePrompt());
                }
            }
            if (images.getLightAvatarImage() != null) {
                userToSave.setLightAvatarHash(AvatarUtil.computeHash(images.getLightAvatarImage()));
            }
            if (images.getDarkAvatarImage() != null) {
                userToSave.setDarkAvatarHash(AvatarUtil.computeHash(images.getDarkAvatarImage()));
            }
        }
        try {
            // Save user to backend
            if (isEditMode) {
                userApi.update(userToSave);
                if (images != null) {
                    userApi.updateAvatarFull(
                            userToSave.getId(), images);
                }
            } else {
                User saved = userApi.persist(userToSave);

                // For create mode, save avatar now since user didn't exist before
                if (images != null) {
                    userApi.updateAvatarFull(
                            saved.getId(), images);
                }

                // Create the initial work week assignment
                LocalDate workWeekStart = firstWorkingDayPicker.getValue() != null
                        ? firstWorkingDayPicker.getValue()
                        : LocalDate.now();
                userWorkWeekApi.persist(new UserWorkWeek(workWeekComboBox.getValue(), workWeekStart), saved.getId());

                // Create the initial location assignment using the same start date
                LocalDate locationStart = firstWorkingDayPicker.getValue() != null
                        ? firstWorkingDayPicker.getValue()
                        : LocalDate.now();
                locationApi.persist(new Location(
                        locationCountryComboBox.getValue(),
                        locationStateComboBox.getValue(),
                        locationStart), saved.getId());
            }

            showSuccess(isEditMode ? "Person changed" : "Person added");
            close();
        } catch (Exception e) {
            // Handle unique constraint violations for name and email fields
            // Field-independent errors (like FORBIDDEN) go to dialog-level error message
            Map<String, VaadinUtil.FieldErrorHandler> handlers = new HashMap<>();
            handlers.put("name", this::setNameFieldError);
            handlers.put("email", this::setEmailFieldError);
            VaadinUtil.handleApiException(e, handlers, this::showDialogError);
        }
    }

    /**
     * Sets an error message on the email field.
     *
     * @param errorMessage The error message to display, or null to clear the error
     */
    public void setEmailFieldError(String errorMessage) {
        setFieldError(emailField, errorMessage);
    }

    /**
     * Sets an error message on the name field.
     *
     * @param errorMessage The error message to display, or null to clear the error
     */
    public void setNameFieldError(String errorMessage) {
        setFieldError(nameField, errorMessage);
    }
}
