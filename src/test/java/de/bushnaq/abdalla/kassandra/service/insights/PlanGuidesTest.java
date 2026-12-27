/*
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0
 */

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.dto.Task;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanGuidesTest extends AbstractSmallSprintTest {
    @Test
    void markingTheCriticalPathKeepsTheDates() throws Exception {
        List<LocalDateTime> starts   = sprint.getTasks().stream().map(Task::getStart).toList();
        List<LocalDateTime> finishes = sprint.getTasks().stream().map(Task::getFinish).toList();
        LocalDateTime       end      = sprint.getEnd();
        PlanGuides.markCriticalTasks(sprint, at("2026-03-10T08:00"));
        assertTrue(sprint.getTasks().stream().filter(task -> "Work".equals(task.getName())).findFirst().orElseThrow().isCritical());
        assertEquals(starts, sprint.getTasks().stream().map(Task::getStart).toList());
        assertEquals(finishes, sprint.getTasks().stream().map(Task::getFinish).toList());
        assertEquals(end, sprint.getEnd());
    }
}
