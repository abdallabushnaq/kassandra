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

package de.bushnaq.abdalla.kassandra.ui.util;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Utility class for common Vaadin UI components and layouts
 */
public final class VaadinUtil {
    public static String DIALOG_DEFAULT_WIDTH = "480px";

    /**
     * Converts a PNG payload into a browser-safe data URL for use in Vaadin image components.
     *
     * @param imageBytes raw PNG bytes, or null/empty for a no-op
     * @return a data URI suitable for an {@code Image#setSrc(String)} call, or null when no image is available
     */
    public static String dataUriFromBytes(byte[] imageBytes) {
        if (imageBytes == null || imageBytes.length == 0) {
            return null;
        }
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(imageBytes);
    }

    /**
     * Applies or clears a themed entity-header background and the surfaces that keep its content readable.
     *
     * @param header          header layout that displays the background
     * @param title           title displayed in the header
     * @param backgroundUrl   cache-busted image URL, or null to clear the background
     * @param contentSurfaces header child layouts that require a translucent background
     */
    public static void applyHeaderBackground(HorizontalLayout header, Component title, String backgroundUrl,
            HorizontalLayout... contentSurfaces) {
        if (backgroundUrl == null || backgroundUrl.isBlank()) {
            header.getStyle().remove("background-image");
            header.getStyle().remove("background-position");
            header.getStyle().remove("background-size");
            header.getStyle().remove("min-height");
            header.getStyle().remove("padding");
            header.getStyle().remove("border-radius");
            title.getStyle().remove("color");
            title.getStyle().remove("text-shadow");
            for (HorizontalLayout contentSurface : contentSurfaces) {
                clearHeaderContentSurface(contentSurface);
            }
            return;
        }

        header.getStyle()
                .set("background-image", "linear-gradient(rgba(0, 0, 0, 0.20), rgba(0, 0, 0, 0.10)), url('" + backgroundUrl + "')")
                .set("background-position", "center")
                .set("background-size", "cover")
                .set("min-height", "48px")
                .set("padding", "0 var(--lumo-space-s)")
                .set("border-radius", "var(--lumo-border-radius)");
        title.getStyle()
                .set("color", "var(--lumo-body-text-color)")
                .remove("text-shadow");
        for (HorizontalLayout contentSurface : contentSurfaces) {
            applyHeaderContentSurface(contentSurface);
        }
    }

    private static void applyHeaderContentSurface(HorizontalLayout layout) {
        if (layout != null) {
            layout.getStyle()
                    .set("background-color", "color-mix(in srgb, var(--lumo-base-color) 35%, transparent)")
                    .set("backdrop-filter", "blur(6px)")
                    .set("border-radius", "var(--lumo-border-radius)")
                    .set("padding", "var(--lumo-space-xs) var(--lumo-space-s)");
        }
    }

    private static void clearHeaderContentSurface(HorizontalLayout layout) {
        if (layout != null) {
            layout.getStyle().remove("background-color");
            layout.getStyle().remove("backdrop-filter");
            layout.getStyle().remove("border-radius");
            layout.getStyle().remove("padding");
        }
    }

    /**
     * Generates a unique lane ID for Selenium testing based on a Feature and TaskStatus enum.
     * Type-safe method that accepts a Feature object and TaskStatus enum directly.
     *
     * @param feature The Feature object
     * @param status  The TaskStatus enum value
     * @return A lane ID in the format: feature-name-with-hyphens-STATUS
     */
    public static String generateFeatureLaneId(Feature feature, TaskStatus status) {
        return generateLaneId(feature.getName(), status);
    }

    /**
     * Generates a unique lane ID for Selenium testing based on a name and TaskStatus enum.
     * This is used to create predictable IDs for drag-and-drop testing in Selenium.
     *
     * @param name   The name of the story, feature, or other entity (e.g., "Config API Implementation")
     * @param status The TaskStatus enum value
     * @return A lane ID in the format: name-with-hyphens-STATUS (e.g., "Config-API-Implementation-IN-PROGRESS")
     */
    private static String generateLaneId(String name, TaskStatus status) {
        // Replace all non-alphanumeric characters with hyphens
        String sanitizedName = name.replaceAll("[^a-zA-Z0-9]", "-");
        // Replace underscores in status with hyphens
        String sanitizedStatus = status.name().replace("_", "-");
        return sanitizedName + "-" + sanitizedStatus;
    }

    /**
     * Generates a unique lane ID for Selenium testing based on a Task (story) and TaskStatus enum.
     * Type-safe method that accepts a Task object and TaskStatus enum directly.
     *
     * @param story  The Task object representing a story
     * @param status The TaskStatus enum value
     * @return A lane ID in the format: story-name-with-hyphens-STATUS
     */
    public static String generateStoryLaneId(Task story, TaskStatus status) {
        return generateLaneId(story.getName(), status);
    }

    /**
     * Handles exceptions from API calls, with special handling for unique constraint violations (409 CONFLICT)
     * and access control errors (403 FORBIDDEN).
     * This method parses field-specific error information from the exception and routes it to the appropriate
     * field error handler. Access control errors are always routed to the default handler (typically dialog-level error).
     *
     * @param e                   The exception to handle
     * @param fieldErrorHandlers  Map of field names to their error handlers (e.g., "name" -> nameField::setError)
     * @param defaultErrorHandler Optional fallback handler for fields not in the map or generic errors
     * @return true if the error was handled, false if it should be propagated
     */
    public static boolean handleApiException(
            Exception e,
            Map<String, FieldErrorHandler> fieldErrorHandlers,
            Consumer<String> defaultErrorHandler) {

        if (e instanceof ResponseStatusException rse) {

            // Handle access control errors (403 FORBIDDEN) - always use default handler
            if (HttpStatus.FORBIDDEN.equals(rse.getStatusCode())) {
                String errorMessage = rse.getReason() != null ? rse.getReason() : "Access Denied";
                // Strip "Access Denied: " prefix if present for cleaner display
                if (errorMessage.startsWith("Access Denied: ")) {
                    errorMessage = errorMessage.substring("Access Denied: ".length());
                }

                if (defaultErrorHandler != null) {
                    defaultErrorHandler.accept(errorMessage);
                } else {
                    showErrorNotification(errorMessage);
                }
                return true;
            }

            // Handle unique constraint violations (409 CONFLICT) - route to specific field
            if (HttpStatus.CONFLICT.equals(rse.getStatusCode())) {
                String reason = rse.getReason();

                // Parse field information from the error message
                // Format: "message|field=fieldName|value=fieldValue"
                String fieldName    = null;
                String errorMessage = reason;

                if (reason != null && reason.contains("|field=")) {
                    String[] parts = reason.split("\\|");
                    errorMessage = parts[0]; // The main message

                    for (String part : parts) {
                        if (part.startsWith("field=")) {
                            fieldName = part.substring("field=".length());
                        }
                    }
                }

                // Try to find a specific handler for this field
                if (fieldName != null && fieldErrorHandlers.containsKey(fieldName)) {
                    fieldErrorHandlers.get(fieldName).setError(errorMessage);
                } else if (defaultErrorHandler != null) {
                    // Use default handler if field not found or no field specified
                    defaultErrorHandler.accept(errorMessage);
                } else if (!fieldErrorHandlers.isEmpty()) {
                    // Fallback: use the first field handler if no default specified
                    fieldErrorHandlers.values().iterator().next().setError(errorMessage);
                } else {
                    // Last resort: show notification
                    showErrorNotification(errorMessage);
                }

                return true; // Error was handled
            }
        }

        // For other errors, use default handler or show notification
        String errorMessage = "An error occurred: " + e.getMessage();
        if (defaultErrorHandler != null) {
            defaultErrorHandler.accept(errorMessage);
        } else {
            showErrorNotification(errorMessage);
        }
        return true; // Error was handled
    }

    /**
     * Convenience method for handling API exceptions when you only have one field.
     *
     * @param e                 The exception to handle
     * @param fieldName         The name of the field (should match the field name in the error response)
     * @param fieldErrorHandler The error handler for this field
     */
    public static boolean handleApiException(
            Exception e,
            String fieldName,
            FieldErrorHandler fieldErrorHandler) {
        Map<String, FieldErrorHandler> handlers = new HashMap<>();
        handlers.put(fieldName, fieldErrorHandler);
        return handleApiException(e, handlers, null);
    }

    /**
     * Convenience method for handling API exceptions with a single field and a default error handler.
     * Field-specific errors (like CONFLICT) are routed to the field handler.
     * Field-independent errors (like FORBIDDEN) are routed to the default handler.
     *
     * @param e                   The exception to handle
     * @param fieldName           The name of the field (should match the field name in the error response)
     * @param fieldErrorHandler   The error handler for this field
     * @param defaultErrorHandler The default error handler for non-field-specific errors
     */
    public static boolean handleApiException(
            Exception e,
            String fieldName,
            FieldErrorHandler fieldErrorHandler,
            Consumer<String> defaultErrorHandler) {
        Map<String, FieldErrorHandler> handlers = new HashMap<>();
        handlers.put(fieldName, fieldErrorHandler);
        return handleApiException(e, handlers, defaultErrorHandler);
    }

    /**
     * Shows an error notification to the user.
     *
     * @param message The error message to display
     */
    private static void showErrorNotification(String message) {
        Notification notification = new Notification(message, 5000, Notification.Position.MIDDLE);
        notification.addThemeVariants(NotificationVariant.LUMO_ERROR);
        notification.open();
    }

    /**
     * Functional interface for field-specific error handlers.
     * Implementations should set the error message on the appropriate field component.
     */
    @FunctionalInterface
    public interface FieldErrorHandler {
        /**
         * Sets an error message on a specific field.
         *
         * @param errorMessage The error message to display
         */
        void setError(String errorMessage);
    }

    /**
     * Functional interface for dialog save button click handlers
     */
    @FunctionalInterface
    public interface SaveButtonClickHandler {
        void onClick();
    }
}
