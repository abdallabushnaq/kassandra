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

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.dto.*;
import net.sf.mpxj.TimeUnit;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Compares the work that is planned for a person in a sprint with the time that this person has until its end.
 *
 * @param user          the person
 * @param planned       open work in the sprint
 * @param available     working time until the end of the sprint. Holidays and absences are subtracted, and a person who
 *                      only has a part of the time counts with this part
 * @param openElsewhere open work in other sprints
 * @param otherSprints  names of these sprints, the one with the most work first
 */
public record PersonHours(User user, Duration planned, Duration available, Duration openElsewhere, List<String> otherSprints) {

    /**
     * Calculates the hours of all people who have open work in a sprint.
     *
     * @param sprint   the sprint with its tasks, users and calculated dates
     * @param sprints  all sprints. Closed ones, the backlog and sprints that start later do not count
     * @param allTasks the tasks of these sprints
     * @param backlog  the sprint of the global backlog, or null
     * @param now      current time. Time that is over is not available
     * @return one entry for each person, ordered by name. Empty if the sprint has no dates
     */
    public static List<PersonHours> of(Sprint sprint, Collection<Sprint> sprints, Collection<Task> allTasks, UUID backlog,
                                       LocalDateTime now) {
        if (sprint.getStart() == null || sprint.getEnd() == null) {
            return List.of();
        }
        Map<UUID, Duration> planned = new HashMap<>();
        sprint.getTasks().forEach(task -> addOpenWork(planned, task.getResourceId(), task));

        Map<UUID, String> others = new HashMap<>();
        for (Sprint other : sprints) {
            boolean overlaps = other.getStatus() == Status.STARTED || other.getStatus() == Status.CREATED
                    && other.getStart() != null && other.getStart().isBefore(sprint.getEnd());
            if (overlaps && !other.getId().equals(sprint.getId()) && !other.getId().equals(backlog)) {
                others.put(other.getId(), other.getName());
            }
        }
        Map<UUID, Map<UUID, Duration>> elsewhere = new HashMap<>();
        for (Task task : allTasks) {
            if (others.containsKey(task.getSprintId()) && planned.containsKey(task.getResourceId())) {
                addOpenWork(elsewhere.computeIfAbsent(task.getResourceId(), id -> new HashMap<>()), task.getSprintId(), task);
            }
        }

        LocalDateTime     from   = now.isAfter(sprint.getStart()) ? now : sprint.getStart();
        List<PersonHours> result = new ArrayList<>();
        planned.forEach((userId, hours) -> {
            User user = sprint.getUserMap().get(userId);
            if (user != null) {
                Map<UUID, Duration> open  = elsewhere.getOrDefault(userId, Map.of());
                List<String>        names = open.entrySet().stream().sorted(Map.Entry.<UUID, Duration>comparingByValue().reversed())
                        .map(entry -> others.get(entry.getKey())).toList();
                result.add(new PersonHours(user, hours, availableTime(user, from, sprint.getEnd()),
                        open.values().stream().reduce(Duration.ZERO, Duration::plus), names));
            }
        });
        result.sort(Comparator.comparing(entry -> entry.user.getName(), String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private static void addOpenWork(Map<UUID, Duration> sums, UUID key, Task task) {
        Duration work = task.getRemainingEstimate();
        if (key != null && work != null && !work.isZero() && !task.isMilestone() && !task.isDeliveryBufferTask()
                && task.getTaskStatus() != TaskStatus.DONE) {
            sums.merge(key, work, Duration::plus);
        }
    }

    private static Duration availableTime(User user, LocalDateTime from, LocalDateTime to) {
        if (!from.isBefore(to)) {
            return Duration.ZERO;
        }
        double minutes = user.getCalendar().getWork(from, to, TimeUnit.MINUTES).getDuration();
        // The same part of the time as in the calculation of the dates
        double part = user.getAvailabilities().isEmpty() ? 1 : user.getAvailabilities().getLast().getAvailability();
        return Duration.ofMinutes(Math.round(minutes * part));
    }

    /**
     * Describes the free time or the reason why it is not enough.
     *
     * @return for example "68h free", "12h too much" or "Still has 112h open in London"
     */
    public String describe() {
        if (!openElsewhere.isZero()) {
            int more = otherSprints.size() - 1;
            return "Still has " + SprintKeyNumbers.formatHours(openElsewhere) + " open in " + otherSprints.getFirst()
                    + (more == 0 ? "" : " and " + more + (more == 1 ? " other sprint" : " other sprints"));
        }
        Duration free = available.minus(planned);
        return free.isNegative() ? SprintKeyNumbers.formatHours(free.negated()) + " too much" : SprintKeyNumbers.formatHours(free) + " free";
    }

    /**
     * Tells if a person has more open work than time. The work in other sprints counts too.
     *
     * @return true if the user should look at this person
     */
    public boolean isTooMuch() {
        return planned.plus(openElsewhere).compareTo(available) > 0;
    }
}
