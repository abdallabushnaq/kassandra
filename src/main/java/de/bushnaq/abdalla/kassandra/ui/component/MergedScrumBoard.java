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

import java.util.UUID;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.QueryParameters;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.rest.api.TaskApi;
import de.bushnaq.abdalla.kassandra.rest.api.WorklogApi;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.ui.dialog.TaskDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.WorklogDialog;
import de.bushnaq.abdalla.kassandra.ui.view.GroupingMode;
import de.bushnaq.abdalla.kassandra.ui.view.SprintPlan;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * A Scrum board component that displays merged data from multiple sprints.
 * <p>
 * Can group by Features (stories from multiple sprints under same feature) or
 * by Stories (traditional view with all stories across sprints).
 * </p>
 *
 * @author Abdalla Bushnaq
 * @version 1.0
 * @since 2025
 */
@Slf4j
public class MergedScrumBoard extends VerticalLayout {
    /**
     * Prefix of the identifiers of the column titles, followed by the status.
     */
    public static final String COLUMN_ID_PREFIX = "board-column-";

    private final BoardActions       actions;
    private final List<Task>         allTasks;
    private final VerticalLayout     contentLayout;
    /** Groups that the user has closed. */
    private final Set<UUID>          closedGroups;
    private final Map<UUID, Feature> featureMap;
    private final GroupingMode       groupingMode;
    private final Runnable            onPlanningChange;
    private final List<Sprint>       sprints;
    private final TaskApi            taskApi;
    private final Map<UUID, User>    userMap;
    private final Predicate<Task>    visible;
    private final WorklogApi         worklogApi;

    public MergedScrumBoard(List<Sprint> sprints, List<Task> allTasks, TaskApi taskApi,
                            Map<UUID, User> userMap, Predicate<Task> visible, GroupingMode groupingMode,
                            Map<UUID, Feature> featureMap, WorklogApi worklogApi,
                            Set<UUID> closedGroups, Runnable onPlanningChange) {
        this.sprints       = sprints;
        this.allTasks      = allTasks;
        this.taskApi       = taskApi;
        this.userMap       = userMap;
        this.visible       = visible;
        this.groupingMode  = groupingMode;
        getElement().setAttribute("data-grouping-mode", groupingMode.name());
        this.featureMap    = featureMap;
        this.worklogApi    = worklogApi;
        this.onPlanningChange = onPlanningChange;
        this.closedGroups     = closedGroups;
        this.actions          = new BoardActions(this::handleTaskStatusChange, this::handleTaskClick, this::handleTaskTitleClick,
                this::canChange, this::canLogWork);

        setPadding(false);
        setSpacing(true);
        setWidthFull();

        contentLayout = new VerticalLayout();
        contentLayout.setPadding(false);
        contentLayout.setSpacing(true);
        contentLayout.setWidthFull();

        add(contentLayout);

        refresh();
    }

    /**
     * The tasks of a closed sprint stay as they are.
     */
    private boolean canChange(Task task) {
        return sprints.stream().noneMatch(sprint -> sprint.getId().equals(task.getSprintId()) && sprint.isClosed());
    }

    private boolean canLogWork(Task task) {
        return task.getTaskStatus() != TaskStatus.DONE && validateTaskForLogging(task, SecurityUtils.getUserEmail()) == null;
    }

    /**
     * Handle task click - open worklog dialog
     */
    private void handleTaskClick(Task task) {
        log.info("Task clicked: {} (ID: {})", task.getName(), task.getId());

        // Get current user email
        String currentUserEmail = SecurityUtils.getUserEmail();

        // Validate that the task can have work logged on it
        String validationError = validateTaskForLogging(task, currentUserEmail);
        if (validationError != null) {
            // Show error notification and don't open the dialog
            showError(validationError);
            return;
        }

        // Find current user to get their ID
        User currentUser = userMap.values().stream()
                .filter(u -> currentUserEmail.equalsIgnoreCase(u.getEmail()))
                .findFirst()
                .orElse(null);

        if (currentUser == null) {
            showError("Cannot find your user profile. Please contact administrator.");
            return;
        }

        // Validation passed - open the dialog
        WorklogDialog dialog = new WorklogDialog(task, taskApi, worklogApi, worklog -> {
            // After saving the worklog, refresh the board
            log.info("Worklog saved for task {}", task.getId());
            refresh();
            onPlanningChange.run();
        }, currentUser.getId());

        dialog.open();
    }

    /**
     * Handle task title click - open the TaskDialog for viewing and editing the task.
     * Any user can open the dialog; write operations are gated inside the dialog.
     *
     * @param task the task whose title was clicked
     */
    private void handleTaskTitleClick(Task task) {
        log.info("Task title clicked: {} (ID: {})", task.getName(), task.getId());

        String currentUserEmail = SecurityUtils.getUserEmail();
        User   currentUser      = userMap.values().stream()
                .filter(u -> currentUserEmail != null && currentUserEmail.equalsIgnoreCase(u.getEmail()))
                .findFirst()
                .orElse(null);

        UUID currentUserId = currentUser != null ? currentUser.getId() : null;

        TaskDialog dialog = new TaskDialog(task, taskApi, worklogApi, userMap, currentUserId, () -> {
            refresh();
            onPlanningChange.run();
        });
        dialog.open();
    }

    private void handleTaskStatusChange(Task task, TaskStatus newStatus) {
        try {
            log.info("handleTaskStatusChange called for task {} from {} to {}",
                    task.getId(), task.getTaskStatus(), newStatus);

            // Update task status via API
            taskApi.updateTaskStatus(task.getId(), newStatus);

            // Update local task object
            task.setTaskStatus(newStatus);

            // Refresh the board to show the changes
            // Story status will be recalculated correctly - story only moves to IN_PROGRESS
            // when ALL tasks are at least IN_PROGRESS (no TODO tasks remain)
            refresh();
            onPlanningChange.run();

            // Show success notification
            showSuccess(task.getKey() + " is now in \"" + BoardRow.getStatusName(newStatus) + "\"");

        } catch (Exception e) {
            log.error("Error updating task status", e);
            showError("Failed to update task status: " + e.getMessage());
        }
    }

    /**
     * Shows the filtered tasks in groups.
     */
    public void refresh() {
        contentLayout.removeAll();
        Map<Task, List<Task>> stories = new LinkedHashMap<>();
        for (Task story : allTasks) {
            if (story.isStory()) {
                List<Task> tasks = allTasks.stream().filter(task -> story.getId().equals(task.getParentTaskId())).filter(visible).toList();
                if (!tasks.isEmpty()) {
                    stories.put(story, tasks);
                }
            }
        }
        if (stories.isEmpty()) {
            showEmptyState();
            return;
        }
        contentLayout.add(createColumnTitles(stories.values()));
        if (groupingMode == GroupingMode.SPRINTS) {
            for (Sprint sprint : sprints) {
                List<Task> tasks = stories.entrySet().stream().filter(entry -> sprint.getId().equals(entry.getKey().getSprintId()))
                        .flatMap(entry -> entry.getValue().stream()).toList();
                if (!tasks.isEmpty()) {
                    addRow(sprint.getId(), new SprintRow(sprint, tasks, userMap, actions));
                }
            }
        } else if (groupingMode == GroupingMode.FEATURES) {
            Map<UUID, UUID>                  featureIds = sprints.stream().filter(sprint -> sprint.getFeatureId() != null)
                    .collect(Collectors.toMap(Sprint::getId, Sprint::getFeatureId));
            Map<UUID, Map<Task, List<Task>>> features   = new LinkedHashMap<>();
            stories.forEach((story, tasks) -> features.computeIfAbsent(featureIds.get(story.getSprintId()), id -> new LinkedHashMap<>()).put(story, tasks));
            features.forEach((id, group) -> {
                Feature feature = featureMap.get(id);
                if (feature == null) {
                    log.warn("Feature {} not found in feature map", id);
                } else {
                    addRow(id, new FeatureCard(feature, group, userMap, actions));
                }
            });
        } else {
            stories.forEach((story, tasks) -> addRow(story.getId(), new StoryCard(story, tasks, userMap, actions)));
        }
    }

    private void addRow(UUID id, BoardRow row) {
        row.setExpanded(!closedGroups.contains(id));
        row.setOnToggle(expanded -> {
            if (expanded) {
                closedGroups.remove(id);
            } else {
                closedGroups.add(id);
            }
        });
        contentLayout.add(row);
    }

    /**
     * Creates the titles of the columns with the number of their tasks.
     */
    private static Div createColumnTitles(Collection<List<Task>> tasks) {
        Div titles = new Div();
        titles.addClassNames("board-lanes", "board-columns");
        for (TaskStatus status : TaskStatus.values()) {
            Span count = new Span(String.valueOf(tasks.stream().flatMap(List::stream).filter(task -> task.getTaskStatus() == status).count()));
            count.addClassName("board-row-details");
            Div title = new Div(new Span(BoardRow.getStatusName(status)), count);
            title.setId(COLUMN_ID_PREFIX + status.name());
            titles.add(title);
        }
        return titles;
    }

    private void showEmptyState() {
        EmptyState emptyState;
        if (allTasks.stream().anyMatch(task -> task.getParentTaskId() != null)) {
            emptyState = new EmptyState("No tasks match the filters", "Remove a filter to see more tasks.");
        } else {
            emptyState = new EmptyState("There are no tasks yet", "The board shows the tasks of stories. Add them in the plan of the sprint.");
            if (sprints.size() == 1) {
                emptyState.addAction("Go to the plan", () -> UI.getCurrent().navigate(SprintPlan.class,
                        QueryParameters.of("sprint", sprints.getFirst().getId().toString())));
            }
        }
        contentLayout.add(emptyState);
    }

    private void showError(String message) {
        Notification notification = Notification.show(message, 5000, Notification.Position.BOTTOM_END);
        notification.addThemeVariants(NotificationVariant.LUMO_ERROR);
    }

    private void showSuccess(String message) {
        Notification notification = Notification.show(message, 3000, Notification.Position.BOTTOM_END);
        notification.addThemeVariants(NotificationVariant.LUMO_SUCCESS);
    }

    /**
     * Validates that the task can have work logged on it.
     * Returns null if valid, or an error message if invalid.
     */
    private String validateTaskForLogging(Task task, String currentUserEmail) {
        // Check if task is assigned
        if (task.getResourceId() == null) {
            return "Cannot log work on unassigned task. Please assign the task to yourself first.";
        }

        // Check if task is assigned to current user
        User assignedUser = userMap.get(task.getResourceId());
        if (assignedUser == null) {
            return "Cannot find assigned user for this task.";
        }

        // Find current user by email in the userMap
        if (currentUserEmail == null) {
            return "Cannot determine current user.";
        }

        User currentUser = userMap.values().stream()
                .filter(u -> currentUserEmail.equalsIgnoreCase(u.getEmail()))
                .findFirst()
                .orElse(null);

        if (currentUser == null) {
            log.warn("Current user with email {} not found in userMap", currentUserEmail);
            return "Cannot find your user profile. Please contact administrator.";
        }

        // Compare user IDs instead of emails
        if (!currentUser.getId().equals(assignedUser.getId())) {
            return "You can only log work on tasks assigned to you. This task is assigned to: " + assignedUser.getName();
        }

        if (!canChange(task)) {
            return "This sprint is closed. Its work cannot be changed.";
        }

        // Work on a task in "To do" starts the task
        if (task.getTaskStatus() == TaskStatus.DONE) {
            return "This task is done. Move it back to \"In progress\" to log more work.";
        }

        return null; // Validation passed
    }
}
