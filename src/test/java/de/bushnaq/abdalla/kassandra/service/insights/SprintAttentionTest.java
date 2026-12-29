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

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class SprintAttentionTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 3, 23, 8, 0);

    private static Sprint sprint(String name, Status status, LocalDateTime start, LocalDateTime end, int worked, int remaining) {
        Sprint sprint = new Sprint();
        sprint.setName(name);
        sprint.setStatus(status);
        sprint.setStart(start);
        sprint.setEnd(end);
        sprint.setWorked(Duration.ofHours(worked));
        sprint.setRemaining(Duration.ofHours(remaining));
        return sprint;
    }

    @Test
    void tellsHowFarASprintIsBehindItsPlan() {
        Sprint rome = sprint("Rome", Status.STARTED, NOW.minusDays(26), NOW.plusDays(3), 86, 14);
        assertEquals(List.of(), SprintAttention.of(List.of(rome), NOW));
        rome.setPlanDelay(Duration.ofMinutes(10 * 450));
        rome.setPlanDelayFraction(10 / 22.0);
        assertEquals(List.of("10 days behind its plan, 14% of the work is open"),
                SprintAttention.of(List.of(rome), NOW).stream().map(SprintAttention::reason).toList());
    }

    @Test
    void tellsWhyASprintNeedsAttention() {
        LocalDateTime start = NOW.minusDays(27);
        Sprint        late  = sprint("Late", Status.STARTED, start, NOW.plusDays(3), 10, 90);
        late.setForecastDelayFraction(2.0);
        List<SprintAttention> found = SprintAttention.of(List.of(late,
                sprint("Over", Status.STARTED, start, NOW.minusDays(13), 88, 12),
                sprint("Yesterday", Status.STARTED, start, NOW.minusDays(1), 88, 12),
                sprint("Today", Status.STARTED, start, NOW.minusHours(1), 88, 12),
                sprint("Good", Status.STARTED, start, NOW.plusDays(3), 95, 5),
                sprint("Closed", Status.CLOSED, start, NOW.minusDays(13), 100, 0),
                sprint("Planned", Status.CREATED, start, NOW.minusDays(1), 0, 100)), NOW);

        assertEquals(List.of("Over", "Yesterday", "Today", "Late"), found.stream().map(item -> item.sprint().getName()).toList());
        assertEquals(List.of("Should have ended 13 days ago", "Should have ended 1 day ago", "Should have ended today",
                "3 days left, 90% of the work is open"), found.stream().map(SprintAttention::reason).toList());
    }
}
