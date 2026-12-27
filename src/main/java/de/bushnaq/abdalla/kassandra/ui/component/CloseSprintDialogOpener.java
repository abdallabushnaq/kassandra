/*
 *
 * Copyright (C) 2026 Abdalla Bushnaq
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

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.Version;
import de.bushnaq.abdalla.kassandra.report.gantt.GanttUtil;
import de.bushnaq.abdalla.kassandra.rest.api.FeatureApi;
import de.bushnaq.abdalla.kassandra.rest.api.SprintApi;
import de.bushnaq.abdalla.kassandra.rest.api.TaskApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.rest.api.VersionApi;
import de.bushnaq.abdalla.kassandra.rest.api.WorklogApi;
import de.bushnaq.abdalla.kassandra.ui.dialog.CloseSprintDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.ConfirmDialog;
import de.bushnaq.abdalla.util.GanttErrorHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Closes a sprint or opens it again, from any page.
 */
@Component
@RequiredArgsConstructor
public class CloseSprintDialogOpener {
    private final FeatureApi featureApi;
    private final SprintApi  sprintApi;
    private final TaskApi    taskApi;
    private final UserApi    userApi;
    private final VersionApi versionApi;
    private final WorklogApi worklogApi;

    /**
     * Asks where the open tasks go. The dialog always shows all of them, also those that a filter of the page hides.
     *
     * @param sprintId the running sprint
     * @param onClosed is called after the sprint was closed
     */
    public void open(UUID sprintId, Runnable onClosed) {
        LocalDateTime now    = ParameterOptions.getLocalNow();
        Sprint        sprint = sprintApi.getById(sprintId);
        sprint.initialize();
        sprint.initUserMap(userApi.getAll(sprintId));
        sprint.initTaskMap(taskApi.getAll(sprintId), worklogApi.getAll(sprintId));
        sprint.recalculate(now);
        // The planned end is the one that the pages show
        new GanttUtil().levelResources(new GanttErrorHandler(), sprint, "", now, false);
        new CloseSprintDialog(sprint, findTargets(sprint), sprintApi.getBacklogSprint(), sprintApi, onClosed).open();
    }

    /**
     * Asks before a closed sprint is opened again.
     *
     * @param sprint   the closed sprint
     * @param onOpened is called after the sprint was opened
     */
    public void confirmReopen(Sprint sprint, Runnable onOpened) {
        ConfirmDialog dialog = new ConfirmDialog("Open " + sprint.getName() + " again?", "The sprint is running again. Tasks that were moved stay "
                + "where they are now. The result is written again when you close the sprint. To take back everything, use undo instead.",
                "Open again", () -> {
            sprintApi.reopen(sprint.getId());
            onOpened.run();
        });
        dialog.open();
    }

    /** Sprints of the same product. The next one is the first: in planning, close to this sprint, and early. */
    private List<Sprint> findTargets(Sprint sprint) {
        LocalDateTime       now      = ParameterOptions.getLocalNow();
        Feature             feature  = featureApi.getById(sprint.getFeatureId());
        UUID                product  = versionApi.getById(feature.getVersionId()).getProductId();
        Map<UUID, Version>  versions = versionApi.getAll(product).stream().collect(Collectors.toMap(Version::getId, Function.identity()));
        Map<UUID, Feature>  features = featureApi.getAll().stream().filter(other -> versions.containsKey(other.getVersionId()))
                .collect(Collectors.toMap(Feature::getId, Function.identity()));
        return sprintApi.getAll().stream()
                .filter(other -> !other.getId().equals(sprint.getId()) && other.getStatus() != Status.CLOSED && features.containsKey(other.getFeatureId())
                        && !DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME.equals(other.getName()))
                .sorted(Comparator.comparing((Sprint other) -> other.getStatus() == Status.STARTED && other.getStart() != null && !other.getStart().isAfter(now))
                        .thenComparing(other -> !other.getFeatureId().equals(sprint.getFeatureId()))
                        .thenComparing(other -> !features.get(other.getFeatureId()).getVersionId().equals(feature.getVersionId()))
                        .thenComparing(Sprint::getStart, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Sprint::getName))
                .toList();
    }
}
