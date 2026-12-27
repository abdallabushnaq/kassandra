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

import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import de.bushnaq.abdalla.kassandra.dto.Relation;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Task;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * A reusable dialog for editing task dependencies.
 */
public class DependencyDialog extends FormDialog {
    /** Stable ID of the dialog help button. */
    public static final String HELP_BUTTON_ID = "dependency-dialog-help-button";
    /** Stable ID of the predecessor choices. */
    public static final String CHOICES_ID = "dependency-dialog-choices";
    /** Stable ID of the order-number editor. */
    public static final String QUICK_EDIT_ID = "dependency-dialog-quick-edit";

    /** Element ID of the Cancel button. */
    public static final String CANCEL_BUTTON     = "cancel-dependency-button";
    /** Element ID of the dialog overlay root. */
    public static final String DEPENDENCY_DIALOG = "dependency-dialog";
    /** Element ID of the Save button. */
    public static final String SAVE_BUTTON       = "save-dependency-button";

    private final Map<UUID, Checkbox> checkboxMap = new HashMap<>();
    private final Logger              logger      = LoggerFactory.getLogger(this.getClass());
    private final SaveCallback        saveCallback;
    private final TextField           numbersField;
    private final Sprint              sprint;
    private final Task                task;
    private final List<Task>          taskOrder;

    /**
     * Creates a dialog for editing task dependencies.
     *
     * @param task         The task to edit dependencies for
     * @param sprint       The sprint containing all tasks
     * @param taskOrder    The ordered list of all tasks in the sprint
     * @param saveCallback Callback that receives the updated task and selected task IDs
     */
    public DependencyDialog(Task task, Sprint sprint, List<Task> taskOrder, SaveCallback saveCallback) {
        super(DEPENDENCY_DIALOG, "What must be done before " + task.getKey() + "?", "help/dependency-dialog.md", HELP_BUTTON_ID);
        this.task         = task;
        this.sprint       = sprint;
        this.taskOrder    = taskOrder;
        this.saveCallback = saveCallback;

        setWidth("600px");
        Span info = new Span("The task starts when all marked tasks are done.");

        // Get current visible predecessors
        Set<UUID> currentPredecessorIds = task.getPredecessors().stream()
                .filter(Relation::isVisible)
                .map(Relation::getPredecessorId)
                .collect(Collectors.toSet());

        // Create checkbox group for task selection
        Div checkboxContainer = new Div();
        checkboxContainer.setId(CHOICES_ID);
        checkboxContainer.addClassName("dependency-choices");

        // Create checkboxes for ALL tasks, but disable ineligible ones
        for (Task t : taskOrder) {
            Checkbox checkbox = new Checkbox();

            String label = t.getKey() + " " + t.getName();

            checkbox.setLabel(label);
            checkbox.setValue(currentPredecessorIds.contains(t.getId()));

            // Check if this task is eligible as a predecessor
            boolean isEligible = !t.getId().equals(task.getId()) // Not the task itself
                    && !t.isDescendantOf(task) // Not a descendant (would create cycle)
                    && !task.isDescendantOf(t); // Not an ancestor (would create cycle)

            if (!isEligible) {
                checkbox.setEnabled(false);
                // Add tooltip to explain why it's disabled
                if (t.getId().equals(task.getId())) {
                    checkbox.setTooltipText("A task cannot wait for itself");
                } else if (t.isDescendantOf(task)) {
                    checkbox.setTooltipText("A story cannot wait for its own tasks");
                } else if (task.isDescendantOf(t)) {
                    checkbox.setTooltipText("A task cannot wait for its own story");
                }
            }

            checkboxMap.put(t.getId(), checkbox);

            checkbox.addClassName(t.isMilestone() || t.isStory() ? "dependency-group" : "dependency-task");
            checkbox.getStyle().set("padding-inline-start", t.getHierarchyDepth() * 20 + "px");
            checkboxContainer.add(checkbox);
        }

        // Quick edit text field (alternative input method)
        numbersField = new TextField("Or enter the numbers");
        numbersField.setId(QUICK_EDIT_ID);
        numbersField.setPlaceholder("3, 5, 12");
        numbersField.setValue(getDependencyText());
        numbersField.setValueChangeMode(ValueChangeMode.EAGER);

        // Sync quick edit field with checkboxes
        numbersField.addValueChangeListener(e -> {
            numbersField.setInvalid(false);
            if (e.isFromClient()) {
                String value = e.getValue().trim();
                if (value.isEmpty()) {
                    // Uncheck all enabled checkboxes
                    checkboxMap.values().forEach(cb -> {
                        if (cb.isEnabled()) {
                            cb.setValue(false);
                        }
                    });
                } else {
                    // Parse comma-separated values
                    Set<String> numbers = parseNumbers(value);

                    // Update checkboxes based on parsed IDs
                    for (Task t : taskOrder) {
                        Checkbox cb = checkboxMap.get(t.getId());
                        if (cb != null && cb.isEnabled()) {
                            cb.setValue(numbers.contains(numberOf(t)));
                        }
                    }
                }
            }
        });

        // Sync checkboxes with quick edit field
        for (Task t : taskOrder) {
            Checkbox cb = checkboxMap.get(t.getId());
            if (cb != null) {
                cb.addValueChangeListener(e -> {
                    if (e.isFromClient()) {
                        // Update quick edit field with current selection (only enabled checkboxes)
                        String newValue = taskOrder.stream()
                                .filter(task1 -> {
                                    Checkbox checkbox = checkboxMap.get(task1.getId());
                                    return checkbox != null && checkbox.isEnabled() && checkbox.getValue();
                                })
                                .map(DependencyDialog::numberOf)
                                .filter(number -> !number.isEmpty())
                                .collect(Collectors.joining(", "));
                        numbersField.setValue(newValue);
                    }
                });
            }
        }

        addFields(info, checkboxContainer, numbersField);
        setButtons("Save", SAVE_BUTTON, "Cancel", CANCEL_BUTTON, this::save);
        setFirstField(numbersField);
    }

    /**
     * Get the dependency text for display (comma-separated numbers of visible predecessors)
     */
    private String getDependencyText() {
        List<Relation> relations = task.getPredecessors();
        if (relations == null || relations.isEmpty()) {
            return "";
        }

        return relations.stream()
                .filter(Relation::isVisible) // Only show visible dependencies
                .map(relation -> {
                    Task predecessor = sprint.getTaskById(relation.getPredecessorId());
                    return predecessor != null ? numberOf(predecessor) : "";
                })
                .filter(number -> !number.isEmpty())
                .collect(Collectors.joining(", "));
    }

    /**
     * All tasks of the dialog belong to the same product, so the number is enough.
     *
     * @return for example 28 for KAS-28, empty for a task that is not saved yet
     */
    private static String numberOf(Task task) {
        return Task.NEW_KEY.equals(task.getKey()) ? "" : task.getKey().substring(task.getKey().indexOf('-') + 1);
    }

    /**
     * Reads comma-separated numbers or keys of tasks.
     */
    static Set<String> parseNumbers(String input) {
        return Arrays.stream(input.split(",")).map(part -> part.trim().replaceFirst("^[A-Za-z]+-", ""))
                .filter(part -> part.matches("\\d+")).collect(Collectors.toSet());
    }

    /**
     * Save the dependency changes
     */
    private void save() {
        Set<String> known   = taskOrder.stream().filter(other -> checkboxMap.get(other.getId()).isEnabled()).map(DependencyDialog::numberOf).collect(Collectors.toSet());
        String      unknown = Arrays.stream(numbersField.getValue().split(",")).map(String::trim)
                .filter(part -> !part.isEmpty() && (parseNumbers(part).isEmpty() || !known.containsAll(parseNumbers(part)))).collect(Collectors.joining(", "));
        if (!unknown.isEmpty()) {
            setFieldError(numbersField, "The task cannot wait for " + unknown);
            return;
        }
        // Get selected task IDs (only from enabled checkboxes)
        Set<UUID> selectedTaskIds = checkboxMap.entrySet().stream()
                .filter(entry -> entry.getValue().isEnabled() && entry.getValue().getValue())
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());

        // Update task dependencies
        updateTaskDependencies(selectedTaskIds);

        // Call the save callback
        saveCallback.save(task, selectedTaskIds);

        close();
    }

    /**
     * Update task dependencies based on selected task IDs
     */
    private void updateTaskDependencies(Set<UUID> selectedTaskIds) {
        // Remove all visible predecessors
        task.getPredecessors().removeIf(Relation::isVisible);

        // Add new visible predecessors
        for (UUID taskId : selectedTaskIds) {
            Task predecessor = sprint.getTaskById(taskId);
            if (predecessor != null) {
                task.addPredecessor(predecessor, true); // true = visible
            }
        }

        logger.info("Updated dependencies for task {}: {}", task.getKey(), selectedTaskIds);
    }

    /**
     * Functional interface for the save callback that receives the task and selected task IDs
     */
    @FunctionalInterface
    public interface SaveCallback {
        void save(Task task, Set<UUID> selectedTaskIds);
    }
}
