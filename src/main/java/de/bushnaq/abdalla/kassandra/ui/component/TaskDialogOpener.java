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

import com.vaadin.flow.component.UI;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.rest.api.SprintApi;
import de.bushnaq.abdalla.kassandra.rest.api.TaskApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.rest.api.WorklogApi;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.service.insights.SprintPlan;
import de.bushnaq.abdalla.kassandra.ui.dialog.TaskDialog;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Opens a task on top of any page.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TaskDialogOpener {
    private final SprintApi  sprintApi;
    private final TaskApi    taskApi;
    private final UserApi    userApi;
    private final WorklogApi worklogApi;

    /**
     * Opens the task dialog. If something was changed, the page is loaded again when the dialog closes.
     *
     * @param sprintId the sprint of the task
     * @param taskId   the task
     */
    public void open(UUID sprintId, UUID taskId) {
        // The dialog shows the state of a story, so it needs the tasks and worklogs of the whole sprint
        List<User> users  = userApi.getAll();
        Sprint     sprint = sprintApi.getById(sprintId);
        sprint.initialize();
        sprint.initUserMap(users);
        sprint.initTaskMap(taskApi.getAll(sprintId), worklogApi.getAll(sprintId));
        sprint.recalculate(ParameterOptions.getLocalNow());
        try {
            SprintPlan.markCriticalTasks(sprint, ParameterOptions.getLocalNow());
        } catch (Exception e) {
            log.warn("Cannot calculate the critical path of sprint {}", sprint.getName(), e); // the task can be opened without it
        }
        Task task = sprint.getTasks().stream().filter(candidate -> candidate.getId().equals(taskId)).findFirst().orElseThrow();

        Map<UUID, User> userMap     = users.stream().collect(Collectors.toMap(User::getId, Function.identity()));
        UUID            currentUser = users.stream().filter(user -> user.getEmail().equalsIgnoreCase(SecurityUtils.getUserEmail()))
                .map(User::getId).findFirst().orElse(null);
        AtomicBoolean   changed     = new AtomicBoolean();
        TaskDialog      dialog      = new TaskDialog(task, taskApi, worklogApi, userMap, currentUser, () -> changed.set(true));
        dialog.addOpenedChangeListener(event -> {
            if (!event.isOpened() && changed.get()) {
                UI.getCurrent().getPage().reload();
            }
        });
        dialog.open();
    }
}
