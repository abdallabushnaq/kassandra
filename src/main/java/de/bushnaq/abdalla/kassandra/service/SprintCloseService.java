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

package de.bushnaq.abdalla.kassandra.service;

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dao.RelationDAO;
import de.bushnaq.abdalla.kassandra.dao.SprintDAO;
import de.bushnaq.abdalla.kassandra.dao.TaskDAO;
import de.bushnaq.abdalla.kassandra.dao.WorklogDAO;
import de.bushnaq.abdalla.kassandra.dto.CloseSprintRequest;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;
import de.bushnaq.abdalla.kassandra.repository.SprintRepository;
import de.bushnaq.abdalla.kassandra.repository.TaskRepository;
import de.bushnaq.abdalla.kassandra.repository.WorklogRepository;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Closes sprints and opens them again.
 *
 * <p>The closed sprint is a record. It keeps every open task with its plan and its logged work, so its burndown chart does
 * not change. The other sprint gets a new task with the same key that only has the rest of the work, so its chart starts
 * with the work that it really has. {@link TaskDAO#getMovedTo()} leads from the old task to the new one.
 */
@Service
@RequiredArgsConstructor
public class SprintCloseService {
    private final EntityManager         entityManager;
    private final PlanningChangeService planningChangeService;
    private final SprintRepository      sprintRepository;
    private final TaskRepository        taskRepository;
    private final WorklogRepository     worklogRepository;

    /**
     * Closes a running sprint and moves its open tasks. All of it is one step in the history.
     *
     * @param sprintId the sprint
     * @param request  where the open tasks go, and the result
     * @return the closed sprint
     * @throws ResponseStatusException if the sprint is not running, or its open tasks cannot go to the given sprint
     */
    @Transactional
    public SprintDAO close(UUID sprintId, CloseSprintRequest request) {
        SprintDAO sprint = lock(sprintId);
        if (isBacklog(sprint) || sprint.getStatus() != Status.STARTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only a running sprint can be closed");
        }
        List<TaskDAO>       tasks    = taskRepository.findBySprintIdOrderByOrderIdAsc(sprintId);
        List<WorklogDAO>    worklogs = worklogRepository.findBySprintId(sprintId);
        Map<UUID, Duration> rest     = findRest(tasks, worklogs);
        Set<UUID>           parents  = tasks.stream().map(TaskDAO::getParentTaskId).filter(Objects::nonNull).collect(Collectors.toSet());
        // A story without tasks is work that nobody has planned yet
        List<TaskDAO> open = tasks.stream().filter(task -> task.getMovedTo() == null && task.getTaskStatus() != TaskStatus.DONE)
                .filter(task -> isWork(task) ? rest.get(task.getId()).isPositive()
                        : isStory(task) && task.isImpactOnCost() && !parents.contains(task.getId())).toList();
        List<TaskDAO> finished = tasks.stream().filter(task -> isWork(task) && task.getMovedTo() == null
                && task.getTaskStatus() != TaskStatus.DONE && !rest.get(task.getId()).isPositive()).toList();

        Move move = open.isEmpty() ? null : new Move(tasks, rest, findTarget(sprint, request.targetSprintId()),
                planningChangeService.resolveProductId(sprint));
        open.forEach(task -> move.moveTask(task));
        if (move != null) {
            move.connect();
        }

        Set<TaskDAO> changed = new LinkedHashSet<>(finished);
        if (move != null) {
            changed.addAll(move.next.keySet());
        }
        planningChangeService.changeSprint(sprint, changed, move == null ? List.of() : move.created, List.of(), "Closed sprint", () -> {
            finished.forEach(task -> {
                task.setTaskStatus(TaskStatus.DONE);
                task.setRemainingEstimate(Duration.ZERO);
            });
            if (move != null) {
                move.next.forEach((task, next) -> task.setMovedTo(next));
            }
            List<TaskDAO> work = tasks.stream().filter(TaskDAO::isImpactOnCost).toList();
            Set<UUID>     ids  = work.stream().map(TaskDAO::getId).collect(Collectors.toSet());
            // Only the times of running sprints are calculated later
            sprint.setWorked(worklogs.stream().filter(worklog -> ids.contains(worklog.getTaskId())).map(WorklogDAO::getTimeSpent)
                    .filter(Objects::nonNull).reduce(Duration.ZERO, Duration::plus));
            sprint.setRemaining(work.stream().map(task -> rest.get(task.getId())).reduce(Duration.ZERO, Duration::plus));
            sprint.setOriginalEstimation(work.stream().map(task -> orZero(task.getMinEstimate())).reduce(Duration.ZERO, Duration::plus));
            sprint.setReleaseDate(worklogs.stream().map(WorklogDAO::getStart).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null));
            if (request.start() != null && request.end() != null) {
                sprint.setStart(request.start());
                sprint.setEnd(request.end());
            }
            sprint.setStatus(Status.CLOSED);
            sprint.setClosedAt(ParameterOptions.getLocalNow());
            sprint.setClosingResult(request.result());
        });
        return sprint;
    }

    /**
     * Opens a closed sprint again. Moved tasks stay in the other sprint. The part that was done here stays here and is done.
     *
     * @param sprintId the sprint
     * @return the running sprint
     * @throws ResponseStatusException if the sprint is not closed
     */
    @Transactional
    public SprintDAO reopen(UUID sprintId) {
        SprintDAO sprint = lock(sprintId);
        if (sprint.getStatus() != Status.CLOSED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only a closed sprint can be opened again");
        }
        List<TaskDAO> tasks   = taskRepository.findBySprintIdOrderByOrderIdAsc(sprintId);
        Set<UUID>     worked  = worklogRepository.findBySprintId(sprintId).stream().map(WorklogDAO::getTaskId).collect(Collectors.toSet());
        Set<TaskDAO>  removed = tasks.stream().filter(task -> isWork(task) && task.getMovedTo() != null && !worked.contains(task.getId()))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        // A story goes when all its tasks have gone
        boolean found = true;
        while (found) {
            Set<UUID> parents = tasks.stream().filter(task -> !removed.contains(task)).map(TaskDAO::getParentTaskId).collect(Collectors.toSet());
            found = removed.addAll(tasks.stream().filter(task -> !isWork(task) && task.getMovedTo() != null && !parents.contains(task.getId())).toList());
        }
        Set<UUID>     removedIds = removed.stream().map(TaskDAO::getId).collect(Collectors.toSet());
        List<TaskDAO> done       = tasks.stream().filter(task -> isWork(task) && task.getMovedTo() != null && !removed.contains(task)).toList();
        Set<TaskDAO>  changed    = new LinkedHashSet<>(done);
        tasks.stream().filter(task -> !removed.contains(task) && task.getPredecessors().stream()
                .anyMatch(relation -> removedIds.contains(relation.getPredecessorId()))).forEach(changed::add);
        planningChangeService.changeSprint(sprint, changed, List.of(), removed, "Opened sprint again", () -> {
            changed.forEach(task -> task.getPredecessors().removeIf(relation -> removedIds.contains(relation.getPredecessorId())));
            done.forEach(task -> task.setTaskStatus(TaskStatus.DONE));
            sprint.setStatus(Status.STARTED);
            sprint.setClosedAt(null);
            sprint.setClosingResult(null);
        });
        return sprint;
    }

    /** Two users can close the same sprint at the same time. The second one waits here and then sees the new status. */
    private SprintDAO lock(UUID sprintId) {
        SprintDAO sprint = sprintRepository.findById(sprintId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sprint not found"));
        planningChangeService.lockProduct(planningChangeService.resolveProductId(sprint));
        entityManager.refresh(sprint);
        return sprint;
    }

    private SprintDAO findTarget(SprintDAO sprint, UUID targetId) {
        if (targetId == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The sprint has open tasks. Choose where they go");
        }
        SprintDAO target = sprintRepository.findById(targetId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "The sprint for the open tasks does not exist"));
        if (target.getId().equals(sprint.getId()) || target.getStatus() == Status.CLOSED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The open tasks need a sprint that is not closed");
        }
        // Also makes sure that the user may see it
        if (!isBacklog(target) && !planningChangeService.resolveProductId(target).equals(planningChangeService.resolveProductId(sprint))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The open tasks must stay in the same product");
        }
        return target;
    }

    /** The newest work log of a task says how much is left. */
    private static Map<UUID, Duration> findRest(List<TaskDAO> tasks, List<WorklogDAO> worklogs) {
        Map<UUID, WorklogDAO> newest = new HashMap<>();
        for (WorklogDAO worklog : worklogs) {
            newest.merge(worklog.getTaskId(), worklog, (first, second) -> second.getStart().isAfter(first.getStart()) ? second : first);
        }
        Map<UUID, Duration> rest = new HashMap<>();
        for (TaskDAO task : tasks) {
            WorklogDAO last = newest.get(task.getId());
            rest.put(task.getId(), last != null && last.getTimeRemainingEstimate() != null ? last.getTimeRemainingEstimate()
                    : orZero(task.getMinEstimate()));
        }
        return rest;
    }

    private static boolean isBacklog(SprintDAO sprint) {
        return DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME.equals(sprint.getName());
    }

    private static boolean isStory(TaskDAO task) {
        return !task.isMilestone() && orZero(task.getMinEstimate()).isZero();
    }

    /** A task with an estimate. The delivery buffer is no work. */
    private static boolean isWork(TaskDAO task) {
        return !task.isMilestone() && task.isImpactOnCost() && !orZero(task.getMinEstimate()).isZero();
    }

    private static Duration orZero(Duration duration) {
        return duration == null ? Duration.ZERO : duration;
    }

    /** Creates the tasks in the other sprint. Nothing is changed in the database yet. */
    private final class Move {
        private final List<TaskDAO>          created = new ArrayList<>();
        /** The new task of each old one. */
        private final Map<TaskDAO, UUID>     next    = new LinkedHashMap<>();
        private       int                    orderId;
        private final Map<UUID, Duration>    rest;
        private final boolean                sameProduct;
        private final SprintDAO              target;
        private final Map<UUID, TaskDAO>     tasks;

        private Move(List<TaskDAO> tasks, Map<UUID, Duration> rest, SprintDAO target, UUID productId) {
            this.tasks       = tasks.stream().collect(Collectors.toMap(TaskDAO::getId, Function.identity()));
            this.rest        = rest;
            this.target      = target;
            this.sameProduct = planningChangeService.resolveProductId(target).equals(productId);
            this.orderId     = taskRepository.findMaxOrderId(target.getId()) + 1;
        }

        private UUID moveTask(TaskDAO task) {
            if (next.containsKey(task)) {
                return next.get(task);
            }
            TaskDAO story  = task.getParentTaskId() == null ? null : tasks.get(task.getParentTaskId());
            UUID    parent = story == null ? null : moveTask(story);
            if (task.getMovedTo() != null) {
                // This sprint was closed before, so the story can already be there
                Optional<TaskDAO> known = taskRepository.findById(task.getMovedTo()).filter(found -> found.getSprintId().equals(target.getId()));
                if (known.isPresent()) {
                    next.put(task, known.get().getId());
                    return known.get().getId();
                }
            }
            TaskDAO copy = new TaskDAO();
            BeanUtils.copyProperties(task, copy, "id", "key", "predecessors", "movedTo", "critical", "start", "finish", "duration", "timeSpent", "progress");
            copy.setSprintId(target.getId());
            copy.setParentTaskId(parent);
            copy.setOrderId(orderId++);
            copy.setProgress(0f);
            if (!sameProduct) {
                copy.setTaskNumber(null); // the backlog has its own numbers
            }
            Duration min  = orZero(task.getMinEstimate());
            Duration left = rest.get(task.getId());
            if (!min.isZero() && !left.equals(min)) {
                copy.setMinEstimate(left);
                copy.setMaxEstimate(Duration.ofSeconds(Math.round((double) orZero(task.getMaxEstimate()).toSeconds() * left.toSeconds() / min.toSeconds())));
            }
            copy.setRemainingEstimate(copy.getMinEstimate());
            created.add(copy);
            next.put(task, copy.getId());
            return copy.getId();
        }

        /** What came before a task and is also moved, still comes before it. Everything else is done. */
        private void connect() {
            Map<UUID, UUID>    ids    = new HashMap<>();
            Map<UUID, TaskDAO> copies = created.stream().collect(Collectors.toMap(TaskDAO::getId, Function.identity()));
            next.forEach((task, id) -> ids.put(task.getId(), id));
            next.forEach((task, id) -> {
                if (copies.containsKey(id)) {
                    task.getPredecessors().stream().filter(relation -> ids.containsKey(relation.getPredecessorId())).forEach(relation -> {
                        RelationDAO copy = new RelationDAO();
                        copy.setPredecessorId(ids.get(relation.getPredecessorId()));
                        copy.setVisible(relation.getVisible());
                        copies.get(id).getPredecessors().add(copy);
                    });
                }
            });
        }
    }
}
