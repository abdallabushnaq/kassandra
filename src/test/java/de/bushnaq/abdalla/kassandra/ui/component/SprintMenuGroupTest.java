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

import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.config.KassandraProperties;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Checks in which group of the side menu a sprint appears.
 */
@Tag("UnitTest")
class SprintMenuGroupTest {
    /** A Monday. The sprints of the tests start two weeks earlier and end two weeks later. */
    private static final LocalDateTime NOW = LocalDateTime.parse("2026-03-23T08:00:00");

    private static Sprint createSprint(Status status, int workedHours, int remainingHours) {
        Sprint sprint = new Sprint();
        sprint.setName("Test sprint");
        sprint.setStatus(status);
        sprint.setStart(NOW.minusWeeks(2));
        sprint.setEnd(NOW.plusWeeks(2));
        sprint.setWorked(Duration.ofHours(workedHours));
        sprint.setRemaining(Duration.ofHours(remainingHours));
        return sprint;
    }

    @Test
    void closedSprintsAndTheInternalBacklogAreNotInTheMenu() {
        assertEquals(Optional.empty(), SprintMenuGroup.of(createSprint(Status.CLOSED, 40, 0), NOW));
        Sprint backlog = createSprint(Status.CREATED, 0, 0);
        backlog.setName(DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME);
        assertEquals(Optional.empty(), SprintMenuGroup.of(backlog, NOW));
    }

    @Test
    void sprintsThatDidNotStartAreInPlanning() {
        assertEquals(Optional.of(SprintMenuGroup.PLANNING), SprintMenuGroup.of(createSprint(Status.CREATED, 0, 40), NOW));
        Sprint future = createSprint(Status.STARTED, 0, 40);
        future.setStart(NOW.plusDays(1));
        assertEquals(Optional.of(SprintMenuGroup.PLANNING), SprintMenuGroup.of(future, NOW));
        future.setStart(null);
        assertEquals(Optional.of(SprintMenuGroup.PLANNING), SprintMenuGroup.of(future, NOW));
    }

    @Test
    void sprintOnTimeIsRunning() {
        assertEquals(Optional.of(SprintMenuGroup.RUNNING), SprintMenuGroup.of(createSprint(Status.STARTED, 60, 40), NOW));
        assertEquals(Optional.of(SprintMenuGroup.RUNNING), SprintMenuGroup.of(createSprint(Status.STARTED, 0, 40), NOW));
    }

    @Test
    void lateForecastNeedsAttention() {
        Sprint sprint = createSprint(Status.STARTED, 60, 40);
        sprint.setForecastDelayFraction(0.2);
        assertEquals(Optional.of(SprintMenuGroup.RUNNING), SprintMenuGroup.of(sprint, NOW));
        sprint.setForecastDelayFraction(0.21);
        assertEquals(Optional.of(SprintMenuGroup.ATTENTION), SprintMenuGroup.of(sprint, NOW));
    }

    @Test
    void delayOverTheLimitNeedsAttention() {
        Sprint sprint = createSprint(Status.STARTED, 60, 40);
        sprint.setPlanDelayFraction(0.2);
        assertEquals(Optional.of(SprintMenuGroup.RUNNING), SprintMenuGroup.of(sprint, NOW));
        sprint.setPlanDelayFraction(0.21);
        assertEquals(Optional.of(SprintMenuGroup.ATTENTION), SprintMenuGroup.of(sprint, NOW));
        try {
            KassandraProperties.setAttentionDelayPercent(30);
            assertEquals(Optional.of(SprintMenuGroup.RUNNING), SprintMenuGroup.of(sprint, NOW));
        } finally {
            KassandraProperties.setAttentionDelayPercent(20);
        }
    }

    @Test
    void savedReleaseDateIsIgnored() {
        Sprint sprint = createSprint(Status.STARTED, 60, 40);
        sprint.setReleaseDate(NOW.plusWeeks(20));
        assertEquals(Optional.of(SprintMenuGroup.RUNNING), SprintMenuGroup.of(sprint, NOW));
    }

    @Test
    void openSprintAfterItsEndNeedsAttention() {
        Sprint sprint = createSprint(Status.STARTED, 100, 0);
        sprint.setEnd(NOW.minusDays(1));
        assertEquals(Optional.of(SprintMenuGroup.ATTENTION), SprintMenuGroup.of(sprint, NOW));
    }

    @Test
    void progressIsWorkedTimeOfAllTime() {
        assertEquals(0.25, SprintMenuGroup.progress(createSprint(Status.STARTED, 10, 30)));
        assertEquals(0, SprintMenuGroup.progress(createSprint(Status.STARTED, 0, 0)));
        assertEquals(0, SprintMenuGroup.progress(new Sprint()));
    }
}
