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

package de.bushnaq.abdalla.kassandra.service.insights;

import java.time.LocalDate;
import java.util.*;

/**
 * Sick-leave observations and the resulting per-task and sprint-wide delays.
 *
 */
public record SprintImpact(int effortDelayDays, int scheduleDelayDays, List<LocalDate> sickDays,
                           Map<UUID, Integer> taskDelayDays) {
    /**
     * Freezes the observations derived from this sprint.
     *
     * @param sickDays          unique sick-leave dates detected on critical-path work
     * @param taskDelayDays     propagated delay per task ID, including zero-delay tasks
     * @param scheduleDelayDays sum of propagated delays for critical-path tasks
     * @param effortDelayDays   sum of propagated delays for all sprint tasks
     */
    public SprintImpact(List<LocalDate> sickDays, Map<UUID, Integer> taskDelayDays, int scheduleDelayDays, int effortDelayDays) {
        sickDays      = List.copyOf(sickDays);
        taskDelayDays = Collections.unmodifiableMap(new LinkedHashMap<>(taskDelayDays));
        this(effortDelayDays, scheduleDelayDays, sickDays, taskDelayDays);
    }

    @Override
    public String toString() {
        return "SprintImpact[" +
                "sickDays=" + sickDays + ", " +
                "taskDelayDays=" + taskDelayDays + ", " +
                "scheduleDelayDays=" + scheduleDelayDays + ", " +
                "effortDelayDays=" + effortDelayDays + ']';
    }

}
