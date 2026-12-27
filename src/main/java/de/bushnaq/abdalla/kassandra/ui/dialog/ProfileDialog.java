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

package de.bushnaq.abdalla.kassandra.ui.dialog;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.dto.util.AvatarPrompt;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.dto.AvatarUpdateRequest;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.dto.util.AvatarUtil;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.AvatarService;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import lombok.extern.slf4j.Slf4j;
import org.vaadin.addons.tatu.ColorPicker;

import java.awt.Color;
import java.util.List;
import java.util.Map;

/** Changes the name, the picture and the color of a person. */
@Slf4j
public class ProfileDialog extends FormDialog {
    public static final String CANCEL_BUTTON          = "cancel-profile-button";
    public static final String GENERATE_AVATAR_BUTTON = "generate-avatar-button";
    /** Stable ID of the dialog help button. */
    public static final String HELP_BUTTON_ID         = "profile-dialog-help-button";
    public static final String PROFILE_DIALOG         = "profile-dialog";
    public static final String SAVE_PROFILE_BUTTON    = "save-profile-button";
    public static final String USER_COLOR_PICKER      = "user-color-picker";
    public static final String USER_EMAIL_FIELD       = "user-email-field";
    public static final String USER_NAME_FIELD        = "user-name-field";

    private final AvatarService          avatarService;
    private       AvatarUpdateRequest    changedPicture;
    private final ColorPicker            colorPicker = new ColorPicker();
    private final TextField              nameField   = new TextField("Name");
    private final Runnable               onSaved;
    private final Image                  picture     = new Image();
    private final StableDiffusionService stableDiffusionService;
    private final User                   user;
    private final UserApi                userApi;

    /**
     * Creates the dialog.
     *
     * @param user                   the person
     * @param userApi                saves the person
     * @param avatarService          prepares pictures
     * @param stableDiffusionService creates pictures
     * @param onSaved                called after the profile was saved
     */
    public ProfileDialog(User user, UserApi userApi, AvatarService avatarService, StableDiffusionService stableDiffusionService, Runnable onSaved) {
        super(PROFILE_DIALOG, "Edit profile", "help/profile-dialog.md", HELP_BUTTON_ID);
        this.user                   = user;
        this.userApi                = userApi;
        this.avatarService          = avatarService;
        this.stableDiffusionService = stableDiffusionService;
        this.onSaved                = onSaved;

        picture.addClassName("profile-picture");
        picture.setAlt("");
        picture.setSrc(user.getAvatarUrl(UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK)));
        Div pictureRow = new Div(picture);
        pictureRow.addClassName("profile-picture-row");
        if (stableDiffusionService.isAvailable()) {
            Button change = new Button("Change picture", VaadinIcon.EDIT.create(), event -> openPictureDialog());
            change.setId(GENERATE_AVATAR_BUTTON);
            Span hint = new Span("Describe it for the AI, or upload your own");
            hint.addClassName("form-dialog-hint");
            pictureRow.add(new Div(change, hint));
        }

        nameField.setId(USER_NAME_FIELD);
        nameField.setValue(user.getName() == null ? "" : user.getName());
        TextField emailField = new TextField("Email");
        emailField.setId(USER_EMAIL_FIELD);
        emailField.setValue(user.getEmail() == null ? "" : user.getEmail());
        emailField.setReadOnly(true);
        emailField.setHelperText("Used to sign in. An administrator can change it.");

        colorPicker.setId(USER_COLOR_PICKER);
        colorPicker.setLabel("Color in charts");
        colorPicker.setPresets(List.of(
                new ColorPicker.ColorPreset("#2AA496", "Teal"), new ColorPicker.ColorPreset("#E6715B", "Coral"),
                new ColorPicker.ColorPreset("#A37EF4", "Violet"), new ColorPicker.ColorPreset("#A44181", "Plum"),
                new ColorPicker.ColorPreset("#85670B", "Olive"), new ColorPicker.ColorPreset("#1369CB", "Blue"),
                new ColorPicker.ColorPreset("#6B961E", "Green"), new ColorPicker.ColorPreset("#6685C6", "Steel Blue"),
                new ColorPicker.ColorPreset("#17754E", "Dark Green"), new ColorPicker.ColorPreset("#725EA1", "Purple"),
                new ColorPicker.ColorPreset("#AE69AC", "Orchid"), new ColorPicker.ColorPreset("#7575E9", "Periwinkle")));
        if (user.getColor() != null) {
            colorPicker.setValue(String.format("#%06X", 0xFFFFFF & user.getColor().getRGB()));
        }
        addFields(pictureRow, nameField, emailField, colorPicker);
        setFirstField(nameField);
        setButtons("Save", SAVE_PROFILE_BUTTON, "Cancel", CANCEL_BUTTON, this::save);
    }

    private void openPictureDialog() {
        AvatarUpdateRequest values = changedPicture != null ? changedPicture : userApi.getAvatarFull(user.getId());
        if (values == null) {
            values = new AvatarUpdateRequest();
        }
        if (values.getAvatarPrompt() == null) {
            values.setAvatarPrompt(AvatarPrompt.getDefaultAvatarPrompt(nameField.getValue()));
        }
        if (values.getNegativePrompt() == null) {
            values.setNegativePrompt(AvatarPrompt.getDefaultAvatarNegativePrompt());
        }
        new ImagePromptDialog(avatarService, stableDiffusionService, values, nameField.getValue(), "user", false, this::showPicture).open();
    }

    private void save() {
        if (nameField.getValue().isBlank()) {
            setFieldError(nameField, "Enter a name");
            return;
        }
        setFieldError(nameField, null);
        String oldName  = user.getName();
        Color  oldColor = user.getColor();
        try {
            user.setName(nameField.getValue().trim());
            if (colorPicker.getValue() != null && !colorPicker.getValue().isEmpty()) {
                user.setColor(Color.decode(colorPicker.getValue()));
            }
            if (changedPicture != null) {
                if (changedPicture.getLightAvatarImage() != null) {
                    user.setLightAvatarHash(AvatarUtil.computeHash(changedPicture.getLightAvatarImage()));
                }
                if (changedPicture.getDarkAvatarImage() != null) {
                    user.setDarkAvatarHash(AvatarUtil.computeHash(changedPicture.getDarkAvatarImage()));
                }
            }
            userApi.update(user);
            if (changedPicture != null) {
                userApi.updateAvatarFull(user.getId(), changedPicture);
            }
            showSuccess("Profile saved");
            close();
            onSaved.run();
        } catch (Exception e) {
            user.setName(oldName);
            user.setColor(oldColor);
            log.error("Cannot save the profile", e);
            VaadinUtil.handleApiException(e, Map.of("name", message -> setFieldError(nameField, message)), this::showDialogError);
        }
    }

    /** Shows the new picture. It is saved with the profile. The picture dialog can call this from another thread. */
    private void showPicture(AvatarUpdateRequest request) {
        changedPicture = request;
        getUI().ifPresent(ui -> ui.access(() -> {
            String source = VaadinUtil.dataUriFromBytes(request.getLightAvatarImage());
            if (source != null) {
                picture.setSrc(source);
            }
            ui.push();
        }));
    }
}
