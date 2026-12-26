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

package de.bushnaq.abdalla.kassandra.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import de.bushnaq.abdalla.util.DurationDeserializer;
import de.bushnaq.abdalla.util.DurationSerializer;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import lombok.extern.slf4j.Slf4j;
import net.sf.mpxj.ProjectCalendar;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Represents a task in a Gantt chart with scheduling, resource allocation, and progress tracking capabilities.
 * <p>
 * A Task can be:
 * <ul>
 *     <li>A milestone - a zero-duration marker in the project timeline</li>
 *     <li>A story - a task without time estimates that contains other tasks</li>
 *     <li>A task - a work item with min/max time estimates and tracking</li>
 * </ul>
 * <p>
 * Tasks support hierarchical structures (parent-child relationships), dependencies (predecessor relationships),
 * and resource assignments. They can be scheduled automatically or manually based on the task mode.
 * <p>
 * This class uses Lombok annotations for boilerplate code generation and Jackson annotations for JSON serialization.
 *
 * @author Abdalla Bushnaq
 * @version 1.0
 * @since 2025
 */
@Getter
@Setter
@EqualsAndHashCode(of = {"id"}, callSuper = false)
@JsonInclude(JsonInclude.Include.NON_EMPTY)
@ToString(callSuper = false)
@Slf4j
public class Task implements Comparable<Task> {

    public static final String         DELIVERY_BUFFER   = "Delivery buffer (from critical path tasks)";
    /**
     * List of child tasks in the task hierarchy. ONly used for Stories
     */
    @JsonIgnore
    private             List<Task>     childTasks        = new ArrayList<>();
    /**
     * Indicates whether this task is on the critical path of the project.
     */
    private             boolean        critical          = false;
    /**
     * The total duration of the task. Depends on the min estimate and the availability of the assigned resource.
     */
    @JsonSerialize(using = DurationSerializer.class)
    @JsonDeserialize(using = DurationDeserializer.class)
    private             Duration       duration;
    /**
     * The scheduled finish date and time of the task.
     */
    private             LocalDateTime  finish;
    /**
     * The unique identifier of the task. Unique within all tasks of the server.
     */
    private             UUID           id;
    /**
     * Indicates whether this task should be included in cost calculations.
     */
    private             boolean        impactOnCost      = true;
    /**
     * The maximum estimated person days for the task.
     */
    @JsonSerialize(using = DurationSerializer.class)
    @JsonDeserialize(using = DurationDeserializer.class)
    private             Duration       maxEstimate       = Duration.ZERO;
    /**
     * Indicates whether this task is a milestone.
     */
    private             boolean        milestone;
    /**
     * The minimum estimated person days for the task.
     */
    @JsonSerialize(using = DurationSerializer.class)
    @JsonDeserialize(using = DurationDeserializer.class)
    private             Duration       minEstimate       = Duration.ZERO;
    /**
     * The name of the task.
     */
    private             String         name;
    /**
     * Additional notes or comments about the task.
     */
    private             String         notes;
    /**
     * Zeero based order identifier for sorting tasks. Only unique within one sprint.
     */
    private             Integer        orderId           = -1;
    /**
     * Reference to the parent task in the hierarchy. Parent tasks are always Stories.
     */
    @JsonIgnore
    @ToString.Exclude//help intellij debugger not to go into a loop
    private             Task           parentTask;
    /**
     * The ID of the parent task. Parent tasks are always Stories.
     */
    private             UUID           parentTaskId;
    /**
     * List of predecessor tasks that this task depends on. This task can only start when all predecessors are completed.
     */
    private             List<Relation> predecessors      = new ArrayList<>();
    /**
     * The completion progress of the task (0-1).
     */
    private             Float          progress          = 0f;
    /**
     * The estimated person days remaining to complete the task.
     */
    @JsonSerialize(using = DurationSerializer.class)
    @JsonDeserialize(using = DurationDeserializer.class)
    private             Duration       remainingEstimate = Duration.ZERO;
    /**
     * The ID of the resource (user) assigned to this task. Only one resource can be assigned to a task.
     */
    private             UUID           resourceId;
    /**
     * Reference to the sprint this task belongs to.
     */
    @JsonIgnore
    @ToString.Exclude//h
    // elp intellij debugger not to go into a loop
    private             Sprint         sprint;
    /**
     * The ID of the sprint this task belongs to.
     */
    private             UUID           sprintId;
    /**
     * The scheduled start date and time of the task.
     */
    private             LocalDateTime  start;
    /**
     * The scheduling mode of the task (auto-scheduled or manually scheduled). Only milestones can be manually scheduled.
     */
    private             TaskMode       taskMode          = TaskMode.AUTO_SCHEDULED;
    /**
     * The status of the task in the Scrum board workflow (TODO, IN_PROGRESS, DONE).
     * For stories, this is calculated from child task statuses.
     */
    private             TaskStatus     taskStatus        = TaskStatus.TODO;
    /**
     * The total person days already spent on this task.
     */
    @JsonSerialize(using = DurationSerializer.class)
    @JsonDeserialize(using = DurationDeserializer.class)
    private             Duration       timeSpent         = Duration.ZERO;
    /**
     * List of work log entries recording time spent on this task. Worklogs represent time a resource spent on this task at one time.
     */
    @JsonIgnore
    private             List<Worklog>  worklogs          = new ArrayList<>();

    public Task() {
        this.setId(UUID.randomUUID());
    }

    /**
     * clear all work data, so that we can reinitialize using worklogs
     */
    public void add(List<Worklog> worklogs) {
        LocalDateTime last                  = LocalDateTime.MIN;
        Duration      timeRemainingEstimate = null;
        this.worklogs.clear();
        timeSpent = Duration.ZERO;
        for (Worklog worklog : worklogs) {
            if (worklog.getTaskId().equals(getId())) {
                if (worklog.getStart().isAfter(last)) {
                    last                  = worklog.getStart();
                    timeRemainingEstimate = worklog.getTimeRemainingEstimate();
                }
                addWorklog(worklog);
            }
        }
        if (timeRemainingEstimate == null) {
            setRemainingEstimate(minEstimate);
            return;
        }
        setRemainingEstimate(timeRemainingEstimate);
    }

    /**
     * Adds a child task to this task's hierarchy.
     * If the child task already has a parent, it will be removed from that parent first.
     * This method also sets the bidirectional relationship between parent and child.
     *
     * @param childTask the task to add as a child
     */
    public void addChildTask(Task childTask) {
        if (childTask.getParentTask() != null) {
            childTask.getParentTask().removeChildTask(childTask);
        }
        childTask.setParentTask(this);
        childTask.setParentTaskId(this.getId());
        childTasks.add(childTask);
    }

    /**
     * Adds a predecessor task dependency to this task.
     * The predecessor must be completed before this task can start.
     *
     * @param dependency the task that this task depends on
     * @param isVisible  whether the dependency relationship should be visible in the UI
     */
    public void addPredecessor(Task dependency, boolean isVisible) {
        predecessors.add(new Relation(dependency.getId(), isVisible));
    }

    /**
     * Adds time spent to the total time spent on this task.
     * If the duration is null, no action is taken.
     *
     * @param w the duration to add to the time spent
     */
    public void addTimeSpent(Duration w) {
        if (w != null) {
            timeSpent = timeSpent.plus(w);
        }
    }

    /**
     * Adds a work log entry to this task.
     * adds worklog spentTime to the tasks spentTime.
     *
     * @param worklog the work log entry to add
     */
    public void addWorklog(Worklog worklog) {
        addTimeSpent(worklog.getTimeSpent());
        setRemainingEstimate(worklog.getTimeRemainingEstimate());
        recalculate();
        worklogs.add(worklog);
    }

    public void calculateStatus(boolean enableLog) {
        if (getRemainingEstimate().isZero() && !getTaskStatus().equals(TaskStatus.DONE)) {
            if (enableLog)
                log.info("Task '{}' is DONE", getName());
            setTaskStatus(TaskStatus.DONE);
            if (getParentTask() != null && getParentTask().isAllChildTasksDone()) {
                //set story status to DONE because all child tasks are DONE
                getParentTask().setTaskStatus(TaskStatus.DONE);
                if (sprint.isAllChildTasksDone()) {
                    //set sprint status to CLOSED because all tasks are DONE
                    sprint.setStatus(Status.CLOSED);
                    if (enableLog)
                        log.info("Sprint '{}' is CLOSED", sprint.getName());
                }
            }
        } else {
            setTaskStatus(TaskStatus.IN_PROGRESS);
            if (getParentTask() != null && getParentTask().getTaskStatus() != TaskStatus.IN_PROGRESS) {
                //set story status to IN_PROGRESS
                getParentTask().setTaskStatus(TaskStatus.IN_PROGRESS);
            }
        }
    }

    /**
     * Calculates the status of a story based on its child tasks.
     * <p>
     * Status is determined as follows:
     * <ul>
     *     <li>DONE - if all child tasks are DONE</li>
     *     <li>IN_PROGRESS - if all tasks are at least IN_PROGRESS (no TODO tasks remain)</li>
     *     <li>TODO - if any child task is still TODO</li>
     * </ul>
     * If the story has no child tasks, returns the story's own status.
     *
     * @return the calculated status for the story
     */
    @JsonIgnore
    public TaskStatus calculateStoryStatus() {
        if (!isStory() || childTasks.isEmpty()) {
            return taskStatus;
        }

        boolean hasInProgress = false;
        boolean hasTodo       = false;
        boolean hasDone       = false;

        for (Task child : childTasks) {
            TaskStatus childStatus = child.getEffectiveStatus();
            switch (childStatus) {
                case IN_PROGRESS:
                    hasInProgress = true;
                    break;
                case TODO:
                    hasTodo = true;
                    break;
                case DONE:
                    hasDone = true;
                    break;
            }
        }

        // If all tasks are done, story is done
        if (hasDone && !hasTodo && !hasInProgress) {
            return TaskStatus.DONE;
        }

        // If any task is still TODO, story stays in TODO
        if (hasTodo) {
            return TaskStatus.TODO;
        }

        // If all tasks are at least IN_PROGRESS (no TODO tasks), story is IN_PROGRESS
        if (hasInProgress || hasDone) {
            return TaskStatus.IN_PROGRESS;
        }

        // Default to TODO if no specific condition met
        return TaskStatus.TODO;
    }

    /**
     * Compares this task to another task based on their IDs.
     *
     * @param other the task to compare to
     * @return a negative integer, zero, or a positive integer as this task's ID
     * is less than, equal to, or greater than the other task's ID
     */
    @Override
    public int compareTo(Task other) {
        return this.id.compareTo(other.id);
    }

    /**
     * Gets the user assigned to this task based on the resource ID.
     *
     * @return the assigned User, or null if no resource is assigned
     */
    @JsonIgnore
    public User getAssignedUser() {
        return sprint.getUser(resourceId);
    }

    @JsonIgnore
    public float getAvailability() {
        if (resourceId == null)
            return 1.0f;
        return getAssignedUser().getAvailabilities().getLast().getAvailability();
    }

    /**
     * Gets the effective calendar for this task.
     * If a user is assigned, returns the user's calendar; otherwise returns the sprint's calendar.
     *
     * @return the ProjectCalendar to use for scheduling this task
     */
    @JsonIgnore
    public ProjectCalendar getEffectiveCalendar() {
        User user = getAssignedUser();
        if (user != null) {
            return user.getCalendar();
        } else {
            return sprint.getCalendar();
        }
    }

    /**
     * Gets the effective status of this task.
     * <p>
     * For regular tasks: returns the actual taskStatus.
     * For stories: returns the calculated status based on child tasks.
     *
     * @return the effective status of this task
     */
    @JsonIgnore
    public TaskStatus getEffectiveStatus() {
        if (isStory()) {
            return calculateStoryStatus();
        }
        return taskStatus;
    }

    /**
     * Calculate the hierarchy depth of a task (how many parent levels it has)
     */
    @JsonIgnore
    public int getHierarchyDepth() {
        int  depth   = 0;
        Task current = this;
        while (current.getParentTask() != null) {
            depth++;
            current = current.getParentTask();
        }
        return depth;
    }

    /**
     * Gets the task's key in the format "T-{orderId}".
     *
     * @return the task key string
     */
    @JsonIgnore
    public String getKey() {
        return "T-" + orderId;
    }

    /**
     * Creates a searchable text string from this Task for filtering and search operations.
     * Combines all relevant text fields including key, name, notes, task status, and task mode
     * into a single string that can be used for text-based searching.
     *
     * @return a string containing all searchable text from this task, trimmed of excess whitespace
     */
    @JsonIgnore
    public String getSearchableText() {
        StringBuilder searchText = new StringBuilder();

        // Add task number
        searchText.append(getKey()).append(" ");

        // Add task name
        if (name != null) {
            searchText.append(name).append(" ");
        }

        // Add notes
        if (notes != null) {
            searchText.append(notes).append(" ");
        }

        // Add task status
        if (taskStatus != null) {
            searchText.append(taskStatus.name()).append(" ");
        }

        // Add task mode
        if (taskMode != null) {
            searchText.append(taskMode.name()).append(" ");
        }

        // Add task type identifiers
        if (isMilestone()) {
            searchText.append("milestone ");
        } else if (isStory()) {
            searchText.append("story ");
        } else if (isTask()) {
            searchText.append("task ");
        }

        return searchText.toString().trim();
    }

    /**
     * Checks if the name or the key of this task, for example "T-28", contains the text. Ignores upper and lower case.
     *
     * @param text the text to search for
     * @return true if this task matches
     */
    public boolean matchesNameOrKey(String text) {
        String searchFor = text.toLowerCase();
        return (name != null && name.toLowerCase().contains(searchFor)) || getKey().toLowerCase().contains(searchFor);
    }

    /**
     * Initializes the task. This method is currently empty but can be overridden or
     * extended for initialization logic.
     */
    public void initialize() {
    }

    @JsonIgnore
    public boolean isAllChildTasksDone() {
        for (Task task : getChildTasks()) {
            if (!task.isMilestone() && task.getTaskStatus() != TaskStatus.DONE)
                return false;
        }
        return true;
    }

    /**
     * Checks if we are an ancestor of the given task in the task hierarchy.
     * A task considered its own ancestor.
     *
     * @param task the task to check
     * @return true if we are an ancestor of the given task, false otherwise
     */
    public boolean isAncestorOf(Task task) {
        if (Objects.equals(task.getId(), getId()))
            return true;
        for (Task childTask : childTasks) {
            if (childTask.isAncestorOf(task))
                return true;
        }
        return false;
    }

    @JsonIgnore
    public boolean isDeliveryBufferTask() {
        return getName().equalsIgnoreCase(DELIVERY_BUFFER);
    }

    /**
     * Checks if we are a descendant of the given story in the task hierarchy.
     * A task is considered its own descendant.
     *
     * @param story the story to check
     * @return true if we are a descendant of the given story, false otherwise
     */
    public boolean isDescendantOf(Task story) {
        if (Objects.equals(story.getId(), getId()))
            return true;
        for (Task childTask : story.childTasks) {
            if (childTask.isDescendantOf(this))
                return true;
        }
        return false;
    }

    /**
     * Determines if this task is a story.
     * A story is a non-milestone task without time estimates (minEstimate is null or zero).
     *
     * @return true if this is a story, false otherwise
     */
    @JsonIgnore
    public boolean isStory() {
        return !isMilestone() && (getMinEstimate() == null || getMinEstimate().isZero());
    }

    /**
     * Determines if this task is a regular task.
     * A regular task is a non-milestone task with a non-zero minEstimate.
     *
     * @return true if this is a regular task, false otherwise
     */
    @JsonIgnore
    public boolean isTask() {
        return !isMilestone() && getMinEstimate() != null && !getMinEstimate().isZero();
    }

    /**
     * Recalculates the progress percentage based on time spent and remaining estimate.
     * Progress is calculated as: timeSpent / (timeSpent + remainingEstimate).
     */
    public void recalculate() {
        float fraction = ((float) getTimeSpent().toSeconds()) / getTimeSpent().plus(getRemainingEstimate()).toSeconds();
        setProgress(fraction);
    }

    /**
     * Removes a child task from this task's hierarchy.
     * This method also clears the child's parent reference.
     *
     * @param childTask the child task to remove
     */
    public void removeChildTask(Task childTask) {
        childTasks.remove(childTask);
        childTask.setParentTask(null);
        childTask.setParentTaskId(null);
    }

}
