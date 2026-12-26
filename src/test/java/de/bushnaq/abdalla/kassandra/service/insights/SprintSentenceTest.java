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
import de.bushnaq.abdalla.kassandra.dto.Task;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the calculated sentence of a sprint.
 */
@Tag("UnitTest")
class SprintSentenceTest extends AbstractSmallSprintTest {
    private SprintSentence sentence(String now) {
        return SprintSentence.of(sprint, at(now)).orElseThrow();
    }

    @Test
    void beforeAndAfterTheStart() {
        setTimes(0, 7);
        assertEquals("Delay starts on March 2.", sentence("2026-02-20T08:00").text());
        sprint.setStatus(Status.CREATED);
        assertEquals("Delay should have started on March 2.", sentence("2026-03-05T08:00").text());
        sprint.setEnd(null);
        assertTrue(SprintSentence.of(sprint, at("2026-03-05T08:00")).isEmpty());
    }

    @Test
    void behindThePlan() {
        setTimes(2, 6);
        SprintSentence sentence = sentence("2026-03-10T08:00");
        assertEquals("Delay is 5 days behind its plan.", sentence.text());
        assertEquals("1 open task, 1 person", sentence.reasons().getFirst().title());
        assertFalse(sentence.text().contains("Planner"), "only the reasons name people");

        // A second open task of the same person
        Task more = new Task();
        more.setId(UUID.randomUUID());
        more.setName("More");
        more.setSprint(sprint);
        more.setResourceId(sprint.getTasks().get(1).getResourceId());
        more.setMinEstimate(DAY);
        sprint.addTask(more);
        assertTrue(sentence("2026-03-10T08:00").text().endsWith(" behind its plan, and all the open work is with one person."));
    }

    @Test
    void onOrAheadOfThePlan() {
        setTimes(2, 5);
        assertEquals("Delay follows its plan. 38h of work are left until March 17.", sentence("2026-03-09T08:00").text());
        assertTrue(sentence("2026-03-09T08:00").reasons().isEmpty());
        setTimes(4, 3);
        assertEquals("Delay is 1 day ahead of its plan. 23h of work are left until March 17.", sentence("2026-03-10T08:00").text());
    }

    @Test
    void afterThePlannedEnd() {
        setTimes(6, 1);
        assertEquals("Delay should have ended 3 days ago, and 8h of work are open.", sentence("2026-03-20T08:00").text());
    }

    @Test
    void absencesAreAReason() {
        // The person has a vacation from March 4 to 6
        setTimes(0, 7);
        assertEquals("Planner is away from March 4 until March 6.", absence("2026-03-02T08:00"));
        assertEquals("Planner is away until March 6.", absence("2026-03-05T08:00"));
        assertEquals("", absence("2026-03-09T08:00"));
    }

    private String absence(String now) {
        return sentence(now).reasons().stream().filter(reason -> reason.title().equals("Not everybody is here"))
                .map(SprintSentence.Reason::text).findFirst().orElse("");
    }

    @Test
    void allSprintsTogether() {
        setTimes(2, 6);
        List<Sprint> sprints = List.of(sprint);
        assertTrue(SprintSentence.ofAll(List.of(), at("2026-03-10T08:00")).isEmpty());
        assertTrue(SprintSentence.ofAll(sprints, at("2026-02-20T08:00")).isEmpty(), "no sprint is running yet");
        assertEquals("The only running sprint needs attention: Delay.", SprintSentence.ofAll(sprints, at("2026-03-20T08:00")).orElseThrow().text());
        Sprint other = new Sprint();
        other.setName("Other");
        other.setStatus(Status.STARTED);
        other.setStart(at("2026-03-19T08:00"));
        assertEquals("One of 2 running sprints needs attention: Delay.",
                SprintSentence.ofAll(List.of(other, sprint), at("2026-03-20T08:00")).orElseThrow().text());
        assertEquals("One sprint is running, and it does not need attention.",
                SprintSentence.ofAll(List.of(other), at("2026-03-20T08:00")).orElseThrow().text());
        other.setEnd(at("2026-03-19T16:30"));
        assertEquals("2 of 2 running sprints need attention, first of all Delay.",
                SprintSentence.ofAll(List.of(other, sprint), at("2026-03-20T08:00")).orElseThrow().text());
    }

    @Test
    void finishedAndClosed() {
        setTimes(7, 0);
        sprint.setReleaseDate(sprint.getEnd());
        assertTrue(sentence("2026-03-20T08:00").text().startsWith("Delay is finished"), sentence("2026-03-20T08:00").text());
        sprint.setStatus(Status.CLOSED);
        assertTrue(sentence("2026-03-20T08:00").text().startsWith("Delay is closed. All work was done"));
        setTimes(6, 1);
        assertEquals("Delay is closed. 8h of work were not done.", sentence("2026-03-20T08:00").text());
    }
}
