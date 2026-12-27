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

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.dto.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Tests the numbers and the sentence of a closed sprint. */
@Tag("UnitTest")
class SprintResultTest {
    private static final LocalDateTime END      = LocalDateTime.parse("2026-03-12T16:30:00"); // a Thursday
    private static final LocalDateTime NOW      = LocalDateTime.parse("2026-03-23T12:00:00");
    private              Sprint        sprint;
    private final        List<Worklog> worklogs = new ArrayList<>();

    @BeforeEach
    void createSprint() {
        sprint = new Sprint();
        sprint.setName("Sydney");
        sprint.setStatus(Status.STARTED);
        sprint.setStart(LocalDateTime.parse("2026-02-10T08:00:00"));
        sprint.setEnd(END);
        sprint.setWorklogs(worklogs);
    }

    private Task addStory(String name) {
        Task story = new Task();
        story.setName(name);
        story.setOrderId(sprint.getNextOrderId());
        sprint.addTask(story);
        return story;
    }

    private Task addTask(Task story, int minimum, int maximum, int worked, int rest) {
        Task task = new Task();
        task.setName("Task");
        task.setOrderId(sprint.getNextOrderId());
        task.setMinEstimate(Duration.ofHours(minimum));
        task.setMaxEstimate(Duration.ofHours(maximum));
        task.setTimeSpent(Duration.ofHours(worked));
        task.setRemainingEstimate(Duration.ofHours(rest));
        task.setTaskStatus(rest == 0 ? TaskStatus.DONE : TaskStatus.IN_PROGRESS);
        if (story != null) {
            story.addChildTask(task);
        }
        sprint.addTask(task);
        return task;
    }

    private void logLastWork(LocalDateTime time) {
        Worklog worklog = new Worklog();
        worklog.setStart(time);
        worklogs.add(worklog);
    }

    @Test
    void aLateSprintNamesTheStoryThatNeededMoreTime() {
        addTask(addStory("Offline Mode"), 64, 86, 90, 0);
        Task voice = addStory("Voice Command");
        addTask(voice, 20, 30, 50, 0);
        addTask(voice, 32, 40, 38, 5);
        logLastWork(LocalDateTime.parse("2026-03-19T08:00:00"));
        SprintResult result = SprintResult.of(sprint);
        assertEquals(5, result.lateDays(), "from Friday to Thursday");
        assertEquals("Sydney ended 5 days late with 1 open task. Voice Command needed more time than planned.", result.describe("Sydney"));
        assertEquals(List.of("Offline Mode", "Voice Command"), result.stories().stream().map(SprintResult.StoryResult::name).toList());
        assertEquals(Duration.ofHours(88), result.stories().getLast().worked());
        assertEquals("52h to 70h planned", result.stories().getLast().plan());
    }

    @Test
    void theNumbersOfAClosedSprintOnlyCountMovedTasksAsOpen() {
        Task story = addStory("Story");
        addTask(story, 10, 20, 15, 0).setAddedAfterStart(true);
        addTask(story, 10, 10, 5, 5).setMovedTo(UUID.randomUUID());
        addTask(story, 5, 5, 0, 5).setTaskStatus(TaskStatus.DONE);
        logLastWork(LocalDateTime.parse("2026-03-10T08:00:00"));
        sprint.setStatus(Status.CLOSED);
        SprintResult                     result  = SprintResult.of(sprint);
        List<SprintKeyNumbers.KeyNumber> numbers = result.numbers(sprint, "T-2 is now in Zurich", NOW);
        assertEquals(List.of("March 10", "20h", "67%", "1 task"), numbers.stream().map(SprintKeyNumbers.KeyNumber::value).toList());
        assertEquals(List.of("Planned for March 12", "25h to 35h planned", "2 of 3 tasks, 1 added after the start", "T-2 is now in Zurich"),
                numbers.stream().map(SprintKeyNumbers.KeyNumber::note).toList());
        assertFalse(numbers.getFirst().late());
        assertEquals("Sydney ended on time with 1 open task.", result.describe("Sydney"));
    }

    @Test
    void thePartOfAMovedTaskThatStayedIsNotOpenAfterTheSprintWasOpenedAgain() {
        Task stayed = addTask(addStory("Story"), 10, 10, 5, 0);
        stayed.setMovedTo(UUID.randomUUID());
        logLastWork(END.minusDays(1));
        assertTrue(SprintResult.of(sprint).open().isEmpty(), "running again");
        sprint.setStatus(Status.CLOSED);
        assertTrue(SprintResult.of(sprint).open().isEmpty(), "closed again");
        stayed.setTaskStatus(TaskStatus.IN_PROGRESS);
        assertEquals(List.of(stayed), SprintResult.of(sprint).open(), "closed once");
    }

    @Test
    void aSprintCanBeOnTimeOrWithoutWork() {
        assertEquals("Sydney was closed without any work.", SprintResult.of(sprint).describe("Sydney"));
        addTask(null, 10, 0, 10, 0);
        logLastWork(END.minusDays(1));
        SprintResult result = SprintResult.of(sprint);
        assertEquals("Sydney ended on time. All work was done.", result.describe("Sydney"));
        assertEquals(SprintResult.NO_STORY, result.stories().getFirst().name());
        assertEquals("10h planned", result.stories().getFirst().plan(), "without a maximum the minimum counts");
    }
}
