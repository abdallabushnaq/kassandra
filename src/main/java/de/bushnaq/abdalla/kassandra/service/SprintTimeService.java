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
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.repository.TaskRepository;
import de.bushnaq.abdalla.kassandra.repository.WorklogRepository;
import de.bushnaq.abdalla.kassandra.service.insights.SprintDataLoader;
import de.bushnaq.abdalla.kassandra.service.insights.SprintDelay;
import de.bushnaq.abdalla.util.date.ReportUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Calculates the worked and remaining time of sprints without loading their tasks completely.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SprintTimeService {
    /** Absences of people are not part of {@link PlanState}, so a delay is calculated again after some time. */
    private static final Duration              MAX_AGE = Duration.ofMinutes(10);
    private final        Map<UUID, KnownDelay> delays  = new ConcurrentHashMap<>();
    private final SprintDataLoader  sprintDataLoader;
    private final TaskRepository    taskRepository;
    private final WorklogRepository worklogRepository;

    /**
     * Replaces the saved times of the started sprints by the logged times, like the sprint overview does. The saved
     * times can be old, because they are not updated when somebody logs work. Also sets the forecast, and how far the
     * sprints are behind their plan.
     *
     * @param sprints sprints that the user may see; they are changed, but not saved
     */
    public void refreshTimes(List<Sprint> sprints) {
        Map<UUID, Sprint> started = sprints.stream().filter(sprint -> sprint.getStatus() == Status.STARTED)
                .collect(Collectors.toMap(Sprint::getId, Function.identity()));
        if (started.isEmpty()) {
            return;
        }
        started.values().forEach(sprint -> {
            sprint.setWorked(Duration.ZERO);
            sprint.setRemaining(Duration.ZERO);
            sprint.setReleaseDate(null);
        });
        Map<UUID, Duration> worked    = new HashMap<>();
        Map<UUID, Duration> remaining = new HashMap<>();
        for (WorklogRepository.LoggedTime time : worklogRepository.findTimesBySprintIdIn(started.keySet())) {
            worked.merge(time.getTaskId(), time.getTimeSpent(), Duration::plus);
            remaining.put(time.getTaskId(), time.getRemaining()); // the newest work log is the last one
        }
        Map<UUID, Integer> plans = new HashMap<>();
        for (TaskRepository.TaskEstimate task : taskRepository.findEstimatesBySprintIdIn(started.keySet())) {
            Sprint   sprint  = started.get(task.getSprintId());
            Duration planned = task.getMinEstimate() == null ? Duration.ZERO : task.getMinEstimate();
            sprint.setWorked(sprint.getWorked().plus(worked.getOrDefault(task.getId(), Duration.ZERO)));
            sprint.setRemaining(sprint.getRemaining().plus(task.getMovedTo() != null ? Duration.ZERO // the rest is in another sprint
                    : remaining.getOrDefault(task.getId(), planned)));
            // The order of the tasks does not matter
            plans.merge(task.getSprintId(), Objects.hash(task.getId(), planned, task.getStart(), task.getFinish(), task.getResourceId()),
                    Integer::sum);
        }
        LocalDateTime now = ParameterOptions.getLocalNow();
        started.values().forEach(sprint -> setPlanDelay(sprint, plans.getOrDefault(sprint.getId(), 0), now));
    }

    /**
     * Sets the same delay and forecast that the page of the sprint shows. This needs the complete sprint, so it is only calculated
     * again when something has changed.
     */
    private void setPlanDelay(Sprint sprint, int plan, LocalDateTime now) {
        if (sprint.getStart() == null || sprint.getEnd() == null) {
            return;
        }
        PlanState  state = new PlanState(now.toLocalDate(), sprint.getStart(), sprint.getEnd(), sprint.getWorked(), sprint.getRemaining(), plan);
        KnownDelay known = delays.get(sprint.getId());
        if (known == null || !known.state().equals(state) || System.nanoTime() - known.calculated() > MAX_AGE.toNanos()) {
            try {
                Sprint      loaded = sprintDataLoader.load(sprint.getId(), now);
                SprintDelay delay  = SprintDelay.of(loaded, now);
                known = new KnownDelay(state, System.nanoTime(), delay.schedule(), delay.scheduleFraction(),
                        ReportUtil.calculateReleaseScheduleDelayFraction(loaded.getStart(), loaded.getEnd(), loaded.getReleaseDate()),
                        loaded.getReleaseDate(), loaded.getForecastProblem());
                delays.put(sprint.getId(), known);
            } catch (Exception e) {
                log.warn("Cannot calculate how far sprint {} is behind its plan", sprint.getName(), e);
                return;
            }
        }
        sprint.setPlanDelay(known.delay());
        sprint.setPlanDelayFraction(known.fraction());
        sprint.setForecastDelayFraction(known.forecastFraction());
        sprint.setReleaseDate(known.releaseDate());
        sprint.setForecastProblem(known.forecastProblem());
    }

    /** Everything that changes the delay. */
    private record PlanState(LocalDate day, LocalDateTime start, LocalDateTime end, Duration worked, Duration remaining, int plan) {
    }

    private record KnownDelay(PlanState state, long calculated, Duration delay, Double fraction, Double forecastFraction,
                              LocalDateTime releaseDate, String forecastProblem) {
    }
}
