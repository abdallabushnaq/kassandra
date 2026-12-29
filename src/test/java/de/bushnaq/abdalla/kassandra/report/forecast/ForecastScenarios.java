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
package de.bushnaq.abdalla.kassandra.report.forecast;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

/**
 * All situations that a forecast must handle. The names of the groups are the first word of the scenario.
 */
final class ForecastScenarios {
    /** A Monday without public holidays in the next weeks. */
    private static final LocalDate MONDAY = LocalDate.of(2026, 3, 2);

    private ForecastScenarios() {
    }

    private static ForecastScenario scenario(String name) {
        return new ForecastScenario(name, MONDAY);
    }

    /** One person, and nothing special happens. A straight line is right here. */
    static List<ForecastScenario> steadyOnePerson() {
        return List.of(
                scenario("one: steady").person("Ann").task("A", "Ann", 4).task("B", "Ann", 6),
                scenario("one: part-time").person("Ann", 0.5f, 1).task("A", "Ann", 2).task("B", "Ann", 3),
                scenario("one: logs only 60%").person("Ann", 1f, 0.6).task("A", "Ann", 3).task("B", "Ann", 3),
                new ForecastScenario("one: starts on a Thursday", MONDAY.plusDays(3)).person("Ann").task("A", "Ann", 7));
    }

    /** One person, but the days are not all the same. */
    static List<ForecastScenario> onePersonWithChanges() {
        return List.of(
                scenario("one: two days").person("Ann").task("A", "Ann", 2),
                scenario("one: vacation ahead").person("Ann").task("A", "Ann", 10).vacation("Ann", 6, 10),
                scenario("one: sick for a week").person("Ann").task("A", "Ann", 10).sick("Ann", 4, 8),
                scenario("one: away, nobody knows why").person("Ann").task("A", "Ann", 10).silent("Ann", 4, 8),
                scenario("one: tasks take 50% longer").person("Ann").task("A", "Ann", 2, 3).task("B", "Ann", 2, 3).task("C", "Ann", 2, 3).task("D", "Ann", 2, 3),
                scenario("one: tasks are done faster").person("Ann").task("A", "Ann", 4, 2).task("B", "Ann", 4, 2).task("C", "Ann", 4, 2),
                scenario("one: works every second day").person("Ann").task("A", "Ann", 6).silent("Ann", 2, 2).silent("Ann", 4, 4)
                        .silent("Ann", 6, 6).silent("Ann", 8, 8).silent("Ann", 10, 10),
                scenario("one: starts a week late").person("Ann").task("A", "Ann", 8).silent("Ann", 1, 5));
    }

    /** Several people. The number of people who still have work changes. */
    static List<ForecastScenario> teams() {
        return List.of(
                team("team: all work until the end", 3).task("A", "P1", 10).task("B", "P2", 10).task("C", "P3", 10),
                team("team: five people, then one", 5).task("A", "P1", 5).task("B", "P2", 5).task("C", "P3", 5).task("D", "P4", 5)
                        .task("E", "P5", 5).task("F", "P1", 10, "A", "B", "C", "D", "E"),
                team("team: one person, then five", 5).task("A", "P1", 5).task("B", "P1", 5, "A").task("C", "P2", 5, "A")
                        .task("D", "P3", 5, "A").task("E", "P4", 5, "A").task("F", "P5", 5, "A"),
                team("team: one has much more work", 3).task("A", "P1", 15).task("B", "P2", 4).task("C", "P3", 4),
                team("team: full time and part-time", 1).person("Half", 0.5f, 1).task("A", "P1", 5).task("B", "Half", 5),
                team("team: wait for each other", 2).task("A", "P1", 3).task("B", "P2", 3, "A").task("C", "P1", 3, "B").task("D", "P2", 3, "C"));
    }

    /** Several people, and somebody stops working. */
    static List<ForecastScenario> teamsWithAbsences() {
        return List.of(
                sickPerson("sick: the others finish").sick("P1", 3, 12),
                sickPerson("sick: from the first day").sick("P1", 1, 10),
                sickPerson("sick: entered three days late").sick("P1", 3, 12, 6),
                sickPerson("sick: nobody enters it").silent("P1", 3, 12),
                sickPerson("sick: comes back part of the time").sick("P1", 3, 7).sick("P1", 10, 14),
                sickPerson("sick: another person takes over").sick("P1", 3, 30).handOver("A", 8, "P2"),
                sickPerson("vacation: at the end of the sprint").vacation("P1", 7, 16),
                team("vacation: all people", 3).task("A", "P1", 8).task("B", "P2", 8).task("C", "P3", 8)
                        .vacation("P1", 5, 9).vacation("P2", 5, 9).vacation("P3", 5, 9));
    }

    /** Plans with gaps, and other rare cases. */
    static List<ForecastScenario> gaps() {
        return List.of(
                team("gap: task without a person", 2).task("A", "P1", 5).task("B", null, 5).handOver("B", 6, "P2"),
                team("gap: one person never logs work", 2).task("A", "P1", 5).task("B", "P2", 5).silent("P2", 1, 10),
                team("gap: long pause of everybody", 2).task("A", "P1", 6).task("B", "P2", 6).silent("P1", 4, 18).silent("P2", 4, 18),
                scenario("gap: very long sprint").person("Ann", 0.1f, 1).task("A", "Ann", 32));
    }

    /** Everything about the calendar that Kassandra knows from the beginning. */
    static List<ForecastScenario> calendars() {
        return List.of(
                new ForecastScenario("calendar: starts on a Saturday", LocalDate.of(2026, 3, 7)).person("Ann").task("A", "Ann", 5),
                new ForecastScenario("calendar: over Easter", LocalDate.of(2026, 3, 30)).person("Ann").livesIn("Ann", "de", "nw").task("A", "Ann", 8),
                new ForecastScenario("calendar: Christmas and new year", LocalDate.of(2026, 12, 21)).person("Ann").livesIn("Ann", "de", "nw")
                        .vacation("Ann", 4, 9).task("A", "Ann", 8),
                new ForecastScenario("calendar: two countries", LocalDate.of(2026, 6, 29)).person("Ann").livesIn("Ann", "us", "ca")
                        .person("Ben").livesIn("Ben", "de", "nw").task("A", "Ann", 5).task("B", "Ben", 5, "A"),
                scenario("calendar: four-day week").person("Ann").workWeek("Ann", DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY)
                        .task("A", "Ann", 10),
                scenario("calendar: works Sunday to Thursday").person("Ann").workWeek("Ann", DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
                        DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY).task("A", "Ann", 10),
                scenario("calendar: part-time from day 6").person("Ann").availability("Ann", 6, 0.5f).task("A", "Ann", 10),
                scenario("calendar: full time from day 6").person("Ann", 0.5f, 1).availability("Ann", 6, 1f).task("A", "Ann", 10),
                team("calendar: vacation, others wait", 2).task("A", "P1", 6).task("B", "P2", 4, "A").vacation("P1", 3, 7));
    }

    /** The plan has fixed dates or stories. */
    static List<ForecastScenario> plans() {
        return List.of(
                team("plan: fixed start in the future", 2).task("A", "P1", 3).task("B", "P2", 3).fixedStart("B", 8),
                team("plan: stories one after the other", 2).task("A", "P1", 3).task("B", "P2", 5).task("C", "P1", 4).task("D", "P2", 2)
                        .story("First", List.of("A", "B")).story("Second", List.of("C", "D"), "First"),
                team("plan: long chain and short tasks", 3).task("A", "P1", 0.25).task("B", "P2", 0.25, "A").task("C", "P3", 0.25, "B")
                        .task("D", "P1", 0.25, "C").task("E", "P2", 0.25, "D").task("F", "P3", 0.25, "E"),
                team("plan: half days without a task", 2).task("A", "P1", 1.5).task("B", "P2", 2.5, "A").task("C", "P1", 1.5, "B").task("D", "P2", 2.5, "C"),
                scenario("plan: one hour of work").person("Ann").task("A", "Ann", 1 / 7.5),
                team("plan: one of three has no task", 3).task("A", "P1", 6).task("B", "P2", 6));
    }

    /** The plan changes after the start. */
    static List<ForecastScenario> changes() {
        return List.of(
                team("change: new task for one person", 2).task("A", "P1", 8).task("B", "P2", 8).task("C", "P2", 5).added("C", 5),
                team("change: new tasks each week", 2).task("A", "P1", 5).task("B", "P2", 5).task("C", "P1", 3).added("C", 4)
                        .task("D", "P2", 3).added("D", 4).task("E", "P1", 3).added("E", 8).task("F", "P2", 3).added("F", 8),
                scenario("change: estimate corrected to double").person("Ann").task("A", "Ann", 5, 10).corrected("A", 3),
                scenario("change: estimate corrected to half").person("Ann").task("A", "Ann", 10, 5).corrected("A", 3),
                team("change: a second person joins late", 2).task("A", "P1", 6).task("B", "P2", 6).silent("P2", 1, 5),
                team("change: one leaves, two take over", 3).task("A", "P1", 4).task("B", "P1", 4).task("C", "P2", 5).task("D", "P3", 5)
                        .silent("P1", 3, 100).handOver("A", 6, "P2").handOver("B", 6, "P3"));
    }

    /** The logged work is not regular. */
    static List<ForecastScenario> logging() {
        return List.of(
                scenario("log: only on Fridays").person("Ann").logsOnFridays("Ann").task("A", "Ann", 12),
                scenario("log: works on one Saturday").person("Ann").works("Ann", MONDAY.plusDays(5), 7).task("A", "Ann", 10),
                scenario("log: long days in the first week").person("Ann").works("Ann", MONDAY, 11).works("Ann", MONDAY.plusDays(1), 11)
                        .works("Ann", MONDAY.plusDays(2), 11).task("A", "Ann", 12),
                scenario("log: slow start, then full speed").person("Ann").works("Ann", MONDAY, 1).works("Ann", MONDAY.plusDays(1), 2)
                        .works("Ann", MONDAY.plusDays(2), 3).works("Ann", MONDAY.plusDays(3), 5).task("A", "Ann", 10),
                team("log: a colleague helps for three days", 2).task("A", "P1", 12).task("B", "P2", 3).helps("P2", "A", 4, 6),
                team("log: different speeds", 3).person("Slow", 1f, 0.5).person("Fast", 1f, 1.2).task("A", "Slow", 5).task("B", "Fast", 9).task("C", "P1", 7));
    }

    static List<ForecastScenario> all() {
        return java.util.stream.Stream.of(steadyOnePerson(), onePersonWithChanges(), teams(), teamsWithAbsences(), gaps(), calendars(), plans(),
                        changes(), logging())
                .flatMap(List::stream).toList();
    }

    private static ForecastScenario team(String name, int size) {
        ForecastScenario scenario = scenario(name);
        for (int i = 1; i <= size; i++) {
            scenario.person("P" + i);
        }
        return scenario;
    }

    /** Three people start. P1 has the most work, the others finish after six days. */
    private static ForecastScenario sickPerson(String name) {
        return team(name, 3).task("A", "P1", 8).task("B", "P2", 6).task("C", "P3", 6);
    }

    /**
     * A random sprint in which nothing unknown happens: the estimates are right, and all absences are entered.
     *
     * @param seed the same number always gives the same sprint
     */
    static ForecastScenario random(long seed) {
        Random           random   = new Random(seed);
        ForecastScenario scenario = new ForecastScenario("random " + seed, LocalDate.of(2026, 1, 1).plusDays(random.nextInt(360)));
        int              people   = 1 + random.nextInt(5);
        for (int i = 0; i < people; i++) {
            String name = "P" + i;
            scenario.person(name, List.of(1f, 1f, 0.8f, 0.5f).get(random.nextInt(4)), 1);
            if (random.nextInt(3) == 0) {
                scenario.livesIn(name, "de", "nw");
            }
            if (random.nextInt(4) == 0) {
                int first = 1 + random.nextInt(15);
                scenario.vacation(name, first, first + random.nextInt(10));
            }
            if (random.nextInt(5) == 0) {
                scenario.availability(name, 2 + random.nextInt(10), 0.5f);
            }
        }
        int tasks = 1 + random.nextInt(12);
        for (int i = 0; i < tasks; i++) {
            Set<String> before = new TreeSet<>();
            for (int j = 0; i > 0 && j < random.nextInt(3); j++) {
                before.add("T" + random.nextInt(i));
            }
            scenario.task("T" + i, "P" + random.nextInt(people), (1 + random.nextInt(10)) / 2.0, before.toArray(String[]::new));
            if (random.nextInt(8) == 0) {
                scenario.fixedStart("T" + i, 1 + random.nextInt(12));
            }
        }
        return scenario;
    }
}
