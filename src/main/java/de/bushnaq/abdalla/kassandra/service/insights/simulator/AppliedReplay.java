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

package de.bushnaq.abdalla.kassandra.service.insights.simulator;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.dto.Worklog;
import net.sf.mpxj.ProjectCalendar;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Applies replay state for a bounded operation and restores the original sprint state when closed.
 *
 * <p>This is a temporary in-memory reporting view, not a persisted update. It captures the original task data,
 * calendars and sprint aggregates before replacing them, and also restores partial changes if application fails.
 * Always use it in a try-with-resources scope so exceptions during metric or chart generation cannot leak replay state.
 */
public final class AppliedReplay implements AutoCloseable {
    private final Map<User, ProjectCalendar> originalCalendars  = new LinkedHashMap<>();
    private final SprintChartState           originalSprintState;
    private final Map<Task, TaskChartState>  originalTaskStates = new LinkedHashMap<>();
    private final Sprint                     sprint;
    private final List<ProjectCalendar>      temporaryCalendars = new ArrayList<>();

    private AppliedReplay(Sprint sprint) {
        this.sprint         = sprint;
        originalSprintState = new SprintChartState(new ArrayList<>(sprint.getWorklogs()),
                new ArrayList<>(sprint.getWorklogRemaining()), sprint.getWorked(), sprint.getRemaining(),
                sprint.getOriginalEstimation(), sprint.getReleaseDate(), sprint.getStatus());
    }

    private void apply(ReplayResult replay, LocalDateTime now, boolean removeSickLeave, String comment) {
        // Use sickness-free calendars only for this view of the sprint.
        if (removeSickLeave) {
            for (User user : sprint.getUserMap().values()) {
                ProjectCalendar originalCalendar = user.getCalendar();
                originalCalendars.put(user, originalCalendar);
                ProjectCalendar calendarWithoutSickLeave = user.createCalendarWithoutSickDays(sprint);
                temporaryCalendars.add(calendarWithoutSickLeave);
                user.setCalendar(calendarWithoutSickLeave);
            }
        }

        // Replace task worklogs with synthetic replay rows while retaining each task's original state for close().
        List<Worklog> replayedWorklogs = new ArrayList<>();
        for (Task task : sprint.getTasks()) {
            originalTaskStates.put(task, new TaskChartState(task.getWorklogs(), task.getTimeSpent(),
                    task.getRemainingEstimate(), task.getProgress(), task.getTaskStatus()));
            TaskReplay taskReplay = replay.tasksById().get(task.getId());
            if (taskReplay == null) {
                throw new IllegalStateException("Replay did not return task '" + task.getKey() + "'.");
            }

            List<Worklog> taskWorklogs = new ArrayList<>();
            for (ReplayWorklog replayWorklog : taskReplay.worklogs()) {
                Worklog worklog = new Worklog();
                worklog.setId(UUID.randomUUID());
                worklog.setSprintId(sprint.getId());
                worklog.setTaskId(task.getId());
                worklog.setAuthorId(task.getResourceId());
                worklog.setStart(replayWorklog.start());
                worklog.setTimeSpent(replayWorklog.timeSpent());
                worklog.setTimeRemainingEstimate(replayWorklog.remainingEstimate());
                worklog.setComment(comment);
                taskWorklogs.add(worklog);
                replayedWorklogs.add(worklog);
            }
            task.setWorklogs(taskWorklogs);
            task.setTimeSpent(taskReplay.timeSpent());
            task.setRemainingEstimate(taskReplay.remainingEstimate());
            task.setProgress(taskReplay.progress());
        }
        sprint.getTasks().stream().filter(Task::isTask).forEach(task -> task.calculateStatus(false));

        replayedWorklogs.sort(Comparator.comparing(Worklog::getStart));
        sprint.getWorklogs().clear();
        sprint.getWorklogs().addAll(replayedWorklogs);
        sprint.getWorklogRemaining().clear();
        sprint.getTasks().forEach(sprint::addWorklogRemaining);
        sprint.recalculate(now);
    }

    /**
     * Restores the task, calendar, and sprint-level state captured before applying the replay.
     */
    @Override
    public void close() {
        // Restore task data and calendars first, then restore sprint-level aggregates derived from those tasks.
        originalTaskStates.forEach((task, state) -> {
            task.setWorklogs(state.worklogs());
            task.setTimeSpent(state.timeSpent());
            task.setRemainingEstimate(state.remainingEstimate());
            task.setProgress(state.progress());
            task.setTaskStatus(state.taskStatus());
        });
        originalCalendars.forEach(User::setCalendar);
        temporaryCalendars.forEach(calendar -> sprint.getProjectFile().getCalendars().remove(calendar));
        sprint.getWorklogs().clear();
        sprint.getWorklogs().addAll(originalSprintState.worklogs());
        sprint.getWorklogRemaining().clear();
        sprint.getWorklogRemaining().addAll(originalSprintState.worklogRemaining());
        sprint.setWorked(originalSprintState.worked());
        sprint.setRemaining(originalSprintState.remaining());
        sprint.setOriginalEstimation(originalSprintState.originalEstimation());
        sprint.setReleaseDate(originalSprintState.releaseDate());
        sprint.setStatus(originalSprintState.status());
    }

    /**
     * Applies a replay, restoring any partially changed state if application fails.
     *
     * @param sprint sprint to modify temporarily
     * @param replay replay state to apply
     * @param now reporting timestamp used to recalculate the sprint
     * @param removeSickLeave whether to use calendars with sick days removed
     * @param comment description assigned to generated worklogs
     * @return handle that restores the original sprint state when closed
     * @throws IllegalStateException if replay data is missing for a task
     */
    public static AppliedReplay create(Sprint sprint, ReplayResult replay, LocalDateTime now, boolean removeSickLeave, String comment) {
        AppliedReplay appliedReplay = new AppliedReplay(sprint);
        try {
            appliedReplay.apply(replay, now, removeSickLeave, comment);
            return appliedReplay;
        } catch (RuntimeException exception) {
            // Applying may fail partway through; close restores every state component already captured.
            appliedReplay.close();
            throw exception;
        }
    }
}
