/*
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0
 */

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers.KeyNumber;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks the four numbers of the overview.
 */
@Tag("UnitTest")
class SprintKeyNumbersTest extends AbstractSmallSprintTest {
    private List<KeyNumber> numbers(String now) {
        return SprintKeyNumbers.of(sprint, at(now));
    }

    @Test
    void behindThePlan() {
        setTimes(2, 6);
        List<KeyNumber> numbers = numbers("2026-03-10T08:00");
        assertEquals(new KeyNumber("Behind the plan", "5 days", "The plan had 45h on March 3", true), numbers.get(0));
        assertEquals(new KeyNumber("Work left", "45h", "The plan has 30h left", false), numbers.get(1));
        assertEquals(new KeyNumber("Done", "25%", "15h of 60h", false), numbers.get(2));
        assertEquals("Planned end", numbers.get(3).label());
        assertFalse(numbers.get(3).late());
    }

    @Test
    void moreWorkThanInThePlan() {
        setTimes(2, 10);
        assertEquals(new KeyNumber("Behind the plan", "6 days", "Counted from the start of the sprint", true), numbers("2026-03-10T08:00").getFirst());
    }

    @Test
    void theForecastSaysIfTheBufferIsNotEnough() {
        setTimes(2, 6);
        sprint.setReleaseDate(at("2026-03-16T12:00"));
        assertEquals(new KeyNumber("Planned end", "March 17", "Forecast March 16", false), numbers("2026-03-10T08:00").get(3));
        sprint.setReleaseDate(at("2026-03-19T12:00"));
        assertEquals(new KeyNumber("Planned end", "March 17", "Forecast March 19, the buffer is not enough", true), numbers("2026-03-10T08:00").get(3));
    }

    @Test
    void aheadOrOnThePlan() {
        setTimes(4, 3);
        assertEquals(new KeyNumber("Ahead of the plan", "1 day", "", false), numbers("2026-03-10T08:00").getFirst());
        setTimes(2, 5);
        assertEquals(new KeyNumber("Behind the plan", "0 days", "The sprint follows its plan", false), numbers("2026-03-09T08:00").getFirst());
    }

    @Test
    void beforeTheStart() {
        setTimes(0, 7);
        assertEquals(new KeyNumber("Behind the plan", "\u2013", "Starts on March 2", false), numbers("2026-02-20T08:00").getFirst());
        assertEquals("", numbers("2026-02-20T08:00").get(3).note());
    }

    @Test
    void afterThePlannedEndTheDateNeedsAttention() {
        setTimes(6, 1);
        assertTrue(SprintKeyNumbers.of(sprint, sprint.getEnd().plusDays(7)).get(3).late());
    }

    @Test
    void finishedSprintHasNoForecast() {
        setTimes(7, 0);
        sprint.setReleaseDate(sprint.getEnd().minusDays(1));
        List<KeyNumber> numbers = SprintKeyNumbers.of(sprint, sprint.getEnd().plusDays(30));
        assertTrue(numbers.getFirst().label().startsWith("Finished"), numbers.getFirst().label());
        assertTrue(numbers.getFirst().note().startsWith("Last work on March "), numbers.getFirst().note());
        assertEquals(new KeyNumber("Work left", "0h", "", false), numbers.get(1));
        assertEquals("100%", numbers.get(2).value());
        assertEquals("", numbers.get(3).note());
        assertFalse(numbers.get(3).late());
    }

    @Test
    void hoursAndDaysAreShort() {
        assertEquals("0h", SprintKeyNumbers.formatHours(Duration.ZERO));
        assertEquals("30m", SprintKeyNumbers.formatHours(Duration.ofMinutes(30)));
        assertEquals("112h", SprintKeyNumbers.formatHours(Duration.ofMinutes(112 * 60 + 12)));
        assertEquals("April 8", SprintKeyNumbers.formatDay(at("2026-04-08T08:00"), at("2026-03-23T08:00")));
        assertEquals("April 8, 2025", SprintKeyNumbers.formatDay(at("2025-04-08T08:00"), at("2026-03-23T08:00")));
    }
}
