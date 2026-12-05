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

package de.bushnaq.abdalla.kassandra.util;

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.profiler.Profiler;
import de.bushnaq.abdalla.profiler.SampleType;
import de.bushnaq.abdalla.util.TaskUtil;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
public class BurnDownUtil {
    private static final float MAX_DELAY_FACTOR = 0.6f;
    private static final long SECONDS_PER_WORKING_DAY = 75 * 6 * 60;

    /**
     * Generates worklogs for all sprints with the configured seeded workload and capacity policy.
     *
     * @param peg generator containing the sprints
     * @param randomCase simulation settings
     * @throws Exception if worklog generation fails
     */
    public static void generateWorkLogs(PersistingEntityGenerator peg, RandomCase randomCase) throws Exception {
        List<Sprint> sprints = new ArrayList<>(peg.getSprints());
        for (Sprint sprint : sprints) {
            float delay = peg.random.nextFloat() >= (1f - randomCase.getOverrunProbability())
                    ? peg.random.nextFloat() * MAX_DELAY_FACTOR : 0.0f;
            initializeWork(peg, sprint, delay, randomCase);
        }
        generateWorklogs(peg, sprints, ParameterOptions.getLocalNow(), randomCase.isResourceBottlenecks());
    }

    /**
     * Generates worklogs for a single sprint through the exclusive cutoff.
     *
     * @param peg generator used to persist worklogs
     * @param sprint sprint to simulate
     * @param delay overrun factor
     * @param now exclusive worklog cutoff
     */
    public static void generateWorklogs(PersistingEntityGenerator peg, Sprint sprint, float delay, LocalDateTime now) {
        initializeWork(peg, sprint, delay, null);
        generateWorklogs(peg, List.of(sprint), now, false);
    }

    private static void initializeWork(PersistingEntityGenerator peg, Sprint sprint, float delay, RandomCase randomCase) {
        if (delay <= 0f) {
            return;
        }
        for (Task task : sprint.getTasks()) {
            if (task.isTask() && task.isImpactOnCost()) {
                Duration maxEstimate = task.getMaxEstimate();
                if (maxEstimate != null && !maxEstimate.isZero()) {
                    long extraSeconds = (long) (delay * maxEstimate.getSeconds() * peg.random.nextFloat());
                    boolean capped = randomCase != null && randomCase.isCapOverrunAtMaximum();
                    Duration inflated = randomCase != null && randomCase.getMinimumEstimateTaskKeys().contains(task.getKey())
                            ? task.getMinEstimate() : capped ? maxEstimate : maxEstimate.plusSeconds(extraSeconds);
                    log.debug("Inflating task '{}': minEstimate={}, inflated remainingEstimate={} (delay={})",
                            task.getName(), task.getMinEstimate(), inflated, delay);
                    task.setRemainingEstimate(inflated);
                }
            }
        }
    }

    private static void generateWorklogs(PersistingEntityGenerator peg, List<Sprint> sprints, LocalDateTime now,
                                         boolean sharedCapacity) {
        try (Profiler ignored = new Profiler(SampleType.CPU)) {
            List<Sprint> ordered = sprints.stream()
                    .sorted(Comparator.comparing(Sprint::getStart))
                    .toList();
            if (!ordered.isEmpty()) {
                for (LocalDate day = ordered.getFirst().getStart().toLocalDate(); now.toLocalDate().isAfter(day);
                     day = day.plusDays(1)) {
                    if (ordered.stream().flatMap(sprint -> sprint.getTasks().stream())
                            .filter(task -> task.isTask() && task.isImpactOnCost())
                            .allMatch(task -> task.getRemainingEstimate().isZero())) {
                        break;
                    }
                    Map<UUID, Duration> sharedWork = new HashMap<>();
                    for (Sprint sprint : ordered) {
                        if (day.isBefore(sprint.getStart().toLocalDate())) {
                            continue;
                        }
                        Map<UUID, Duration> userWorkToday = sharedCapacity ? sharedWork : new HashMap<>();
                        for (Task task : sprint.getTasks()) {
                            if (!task.isTask() || !task.isImpactOnCost() || task.getRemainingEstimate().isZero()
                                    || day.isBefore(task.getStart().toLocalDate())
                                    || !task.getEffectiveCalendar().isWorkingDate(day)
                                    || !TaskUtil.areAllPredecessorsDone(task, sprint)) {
                                continue;
                            }
                            Duration maxWork = TaskUtil.getTaskWorkPerDay(sprint, day, task, true);
                            UUID userId = task.getResourceId();
                            // TODO use user calendar for working day length
                            Duration dailyLimit = Duration.ofSeconds((long) (SECONDS_PER_WORKING_DAY * task.getAvailability()));
                            Duration available = dailyLimit.minus(userWorkToday.getOrDefault(userId, Duration.ZERO));
                            Duration work = maxWork.compareTo(available) < 0 ? maxWork : available;
                            if (work.compareTo(task.getRemainingEstimate()) > 0) {
                                work = task.getRemainingEstimate();
                            }
                            if (work.isPositive()) {
                                // TODO use user calendar
                                LocalDateTime start = day.equals(task.getStart().toLocalDate())
                                        ? task.getStart() : day.atTime(8, 0);
                                peg.addWorklogToBuffer(task, task.getAssignedUser(), start, work, task.getName());
                                userWorkToday.merge(userId, work, Duration::plus);
                                task.calculateStatus(true);
                            }
                        }
                    }
                }
            }
            for (Sprint sprint : sprints) {
                sprint.recalculate(ParameterOptions.getLocalNow());
                peg.flushWorklogBuffer(sprint);
                peg.persistTasksAndSprint(sprint);
            }
        }
    }
}
