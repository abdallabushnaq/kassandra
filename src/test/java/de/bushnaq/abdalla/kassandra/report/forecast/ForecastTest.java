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

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Compares the forecast of the release date with the real end, on each day of the sprints in {@link ForecastScenarios}.
 *
 * <p>The table with all results is written to {@code test-results/forecast/forecast.txt}.
 */
@Tag("UnitTest")
class ForecastTest {
    private static final int EVENING = 17;
    private static final int MORNING = 8;

    /** A way to forecast the last day of a sprint. */
    @FunctionalInterface
    private interface Forecast {
        LocalDate lastDay(Sprint sprint, LocalDateTime now);
    }

    /** The forecast that Kassandra used before: one line from the start to today, and on to the end. */
    private static final Forecast STRAIGHT_LINE = (sprint, now) -> {
        sprint.propagateTimeTracking();
        long worked = sprint.getWorked().toMinutes();
        if (worked == 0) {
            return null;
        }
        LocalDate start    = sprint.getStart().toLocalDate();
        int       past     = workingDaysBetween(start.minusDays(1), now.toLocalDate());
        long      expected = Math.ceilDiv((worked + sprint.getRemaining().toMinutes()) * past, worked);
        LocalDate day      = start.minusDays(1);
        for (int count = 0; count < expected; count += ForecastScenario.isWeekday(day) ? 1 : 0) {
            day = day.plusDays(1);
        }
        return day;
    };

    /** The forecast that Kassandra shows. */
    private static final Forecast FORECAST = (sprint, now) -> ReleaseForecaster.forecast(sprint, now).lastDay();

    /**
     * Results of one sprint.
     *
     * @param errors  working days between forecast and real end for each day, positive if the forecast is too late
     * @param missing number of days without a forecast
     */
    private record Result(List<Integer> errors, int missing) {
        double average() {
            return errors.stream().mapToInt(Math::abs).average().orElse(Double.NaN);
        }

        int biggestJump() {
            int jump = 0;
            for (int i = 1; i < errors.size(); i++) {
                jump = Math.max(jump, Math.abs(errors.get(i) - errors.get(i - 1)));
            }
            return jump;
        }
    }

    private static Result evaluate(ForecastScenario scenario, Forecast forecast, int hour) {
        List<Integer> errors  = new ArrayList<>();
        int           missing = 0;
        LocalDate     end     = scenario.realEnd();
        for (int number = 1; !scenario.day(number).isAfter(end); number++) {
            LocalDateTime now = scenario.day(number).atTime(hour, 0);
            if (scenario.isDone(now)) {
                break;
            }
            LocalDate lastDay = forecast.lastDay(scenario.at(now), now);
            if (lastDay == null) {
                missing++;
            } else {
                errors.add(workingDaysBetween(end, lastDay));
            }
        }
        return new Result(errors, missing);
    }

    private static int workingDaysBetween(LocalDate from, LocalDate to) {
        int       count = 0;
        boolean   later = to.isAfter(from);
        LocalDate day   = later ? from : to;
        LocalDate last  = later ? to : from;
        while (day.isBefore(last)) {
            day = day.plusDays(1);
            count += ForecastScenario.isWeekday(day) ? 1 : 0;
        }
        return later ? count : -count;
    }

    /** With one person and no surprises, the straight line is right. The new forecast must give the same day. */
    @Test
    void onePersonGivesTheSameDayAsTheStraightLine() {
        for (ForecastScenario scenario : ForecastScenarios.steadyOnePerson()) {
            for (int number = 1; scenario.day(number).isBefore(scenario.realEnd()); number++) {
                LocalDateTime now = scenario.day(number).atTime(EVENING, 0);
                assertEquals(STRAIGHT_LINE.lastDay(scenario.at(now), now), FORECAST.lastDay(scenario.at(now), now), scenario.name + " " + now);
            }
        }
    }

    @Test
    void theTimeOfDayDoesNotChangeASteadyForecast() {
        ForecastScenario scenario = ForecastScenarios.steadyOnePerson().getFirst();
        for (int hour : new int[]{0, 8, 12, 16, 17, 23}) {
            LocalDateTime now = scenario.day(5).atTime(hour, 0);
            assertEquals(scenario.realEnd(), FORECAST.lastDay(scenario.at(now), now), now.toString());
        }
    }

    /** The people finish at different times or wait for each other, but nothing unknown happens. */
    @Test
    void teamsAreForecastExactlyFromTheFirstDay() {
        for (ForecastScenario scenario : ForecastScenarios.teams()) {
            for (int hour : new int[]{MORNING, EVENING}) {
                assertEquals(0, evaluate(scenario, FORECAST, hour).average(), scenario.name + " at " + hour);
            }
        }
    }

    /** The others finish, and only the sick person has open work. The logged work of the last days is zero. */
    @Test
    void aSickPersonIsExpectedBack() {
        ForecastScenario scenario = ForecastScenarios.teamsWithAbsences().getFirst();
        for (int number = 3; scenario.day(number).isBefore(scenario.realEnd()); number++) {
            LocalDateTime now = scenario.day(number).atTime(EVENING, 0);
            assertEquals(scenario.realEnd(), FORECAST.lastDay(scenario.at(now), now), "day " + number);
        }
    }

    @Test
    void beforeTheStartThePlanIsTheForecast() {
        for (ForecastScenario scenario : ForecastScenarios.teams()) {
            LocalDateTime now = scenario.start.minusDays(10).atTime(MORNING, 0);
            assertEquals(scenario.realEnd(), FORECAST.lastDay(scenario.at(now), now), scenario.name);
        }
    }

    /** Long after the planned end, open work can only be finished in the future. */
    @Test
    void afterThePlannedEndTheForecastIsNotInThePast() {
        ForecastScenario scenario = new ForecastScenario("late", LocalDate.of(2026, 3, 2)).person("Ann").task("A", "Ann", 5).silent("Ann", 4, 40);
        LocalDateTime    now      = scenario.day(30).atTime(MORNING, 0);
        assertEquals(scenario.day(31), FORECAST.lastDay(scenario.at(now), now));
    }

    @Test
    void theLastWorkIsTheEndWhenAllWorkIsDone() {
        for (ForecastScenario scenario : ForecastScenarios.all()) {
            LocalDateTime   now      = scenario.realEnd().plusDays(7).atTime(EVENING, 0); // some people log only on Fridays
            ReleaseForecast forecast = ReleaseForecaster.forecast(scenario.at(now), now);
            assertEquals(scenario.realEnd(), forecast.lastDay(), scenario.name);
            assertTrue(forecast.remaining().isEmpty(), scenario.name);
        }
    }

    @Test
    void knownCalendarsAreForecastExactly() {
        for (ForecastScenario scenario : ForecastScenarios.calendars()) {
            for (int hour : new int[]{MORNING, EVENING}) {
                assertEquals(0, evaluate(scenario, FORECAST, hour).average(), scenario.name + " at " + hour);
            }
        }
    }

    /** People who wait have days with only little work. This makes the learned pace a little too slow. */
    @Test
    void plansWithWaitingPeopleAreForecastWell() {
        for (ForecastScenario scenario : ForecastScenarios.plans()) {
            for (int hour : new int[]{MORNING, EVENING}) {
                Result result = evaluate(scenario, FORECAST, hour);
                assertEquals(0, result.missing(), scenario.name + " at " + hour);
                assertTrue(result.errors().isEmpty() || result.average() <= 0.5, scenario.name + " at " + hour + ": " + result.errors());
            }
        }
    }

    /**
     * Finds the cases that nobody has thought of. The pace is learned from whole days, so a forecast can be a little wrong
     * after a day with only little work.
     */
    @Test
    void randomSprintsWithoutSurprisesAreForecastWell() {
        int          count = 0;
        int          close = 0;
        List<String> none  = new ArrayList<>();
        for (long seed = 1; seed <= 400; seed++) {
            ForecastScenario scenario = ForecastScenarios.random(seed);
            for (LocalDate day = scenario.start.minusDays(2); day.isBefore(scenario.realEnd()); day = day.plusDays(1)) {
                LocalDateTime now      = day.atTime(EVENING, 0);
                LocalDate     forecast = FORECAST.lastDay(scenario.at(now), now);
                count++;
                if (forecast == null) {
                    none.add(seed + " at " + now);
                } else if (Math.abs(workingDaysBetween(scenario.realEnd(), forecast)) <= 1) {
                    close++;
                }
            }
        }
        System.out.println("Random sprints: " + close + " of " + count + " forecasts at most one day wrong");
        assertTrue(none.isEmpty(), "no forecast: " + none);
        assertTrue(close > 0.9 * count, close + " of " + count);
    }

    /** Before the start, the plan is the forecast, and it must be exact. */
    @Test
    void randomSprintsAreExactBeforeTheStart() {
        for (long seed = 1; seed <= 400; seed++) {
            ForecastScenario scenario = ForecastScenarios.random(seed);
            LocalDateTime    now      = scenario.start.minusDays(2).atTime(EVENING, 0);
            assertEquals(scenario.realEnd(), FORECAST.lastDay(scenario.at(now), now), scenario.name);
        }
    }

    /** Who takes over a task is a decision for people. */
    @Test
    void aTaskWithoutAPersonHasNoForecast() {
        ForecastScenario scenario = new ForecastScenario("nobody", LocalDate.of(2026, 3, 2)).person("Ann").person("Ben").task("A", "Ann", 5)
                .task("B", null, 5).handOver("B", 4, "Ben");
        assertNull(FORECAST.lastDay(scenario.at(scenario.day(3).atTime(EVENING, 0)), scenario.day(3).atTime(EVENING, 0)));
        assertEquals(scenario.realEnd(), FORECAST.lastDay(scenario.at(scenario.day(4).atTime(MORNING, 0)), scenario.day(4).atTime(MORNING, 0)));
    }

    @Test
    void anEndThatIsTooFarAwayIsNotForecast() {
        ForecastScenario scenario = new ForecastScenario("far", LocalDate.of(2026, 3, 2)).person("Ann", 0.1f, 1).task("A", "Ann", 40);
        LocalDateTime    now      = scenario.start.atTime(MORNING, 0);
        assertNull(FORECAST.lastDay(scenario.at(now), now));
    }

    @Test
    void aCircleOfTasksHasNoEnd() {
        Sprint sprint = new ForecastScenario("circle", LocalDate.of(2026, 3, 2)).person("Ann").task("A", "Ann", 1).task("B", "Ann", 1, "A")
                .at(LocalDateTime.of(2026, 3, 2, MORNING, 0));
        sprint.getTaskByName("A").addPredecessor(sprint.getTaskByName("B"), true);
        assertNull(FORECAST.lastDay(sprint, LocalDateTime.of(2026, 3, 2, MORNING, 0)));
    }

    @Test
    void workThatNobodyCanDoHasNoEnd() {
        Sprint sprint = new ForecastScenario("empty", LocalDate.of(2026, 3, 2)).person("Ann").task("A", "Ann", 1)
                .at(LocalDateTime.of(2026, 3, 2, MORNING, 0));
        sprint.getUserMap().clear();
        assertNull(FORECAST.lastDay(sprint, LocalDateTime.of(2026, 3, 2, MORNING, 0)));
    }

    @Test
    void tasksWithoutAnEstimateAreLeftOut() {
        ForecastScenario scenario = new ForecastScenario("no estimate", LocalDate.of(2026, 3, 2)).person("Ann").task("A", "Ann", 3).task("B", "Ann", 1);
        LocalDateTime    now      = scenario.start.atTime(MORNING, 0);
        Sprint           sprint   = scenario.at(now);
        sprint.getTaskByName("B").setMinEstimate(null);
        sprint.getTaskByName("B").setRemainingEstimate(null);
        assertEquals(scenario.day(3), FORECAST.lastDay(sprint, now));
    }

    @Test
    void aBigSprintIsFastEnough() {
        ForecastScenario scenario = new ForecastScenario("big", LocalDate.of(2026, 3, 2));
        for (int i = 0; i < 20; i++) {
            scenario.person("P" + i);
        }
        for (int i = 0; i < 400; i++) {
            String[] before = i < 40 ? new String[0] : new String[]{"T" + (i - 37)};
            scenario.task("T" + i, "P" + i % 20, 2, before);
        }
        LocalDateTime now    = scenario.day(10).atTime(MORNING, 0);
        Sprint        sprint = scenario.at(now);
        long          start  = System.nanoTime();
        assertEquals(scenario.realEnd(), FORECAST.lastDay(sprint, now));
        long milliseconds = (System.nanoTime() - start) / 1_000_000;
        assertTrue(milliseconds < 2000, milliseconds + " ms for 400 tasks");
        System.out.println("Forecast of 400 tasks: " + milliseconds + " ms");
    }

    @Test
    void theSprintIsNotChanged() {
        ForecastScenario scenario = ForecastScenarios.teamsWithAbsences().getFirst();
        LocalDateTime    now      = scenario.day(4).atTime(MORNING, 0);
        Sprint           sprint   = scenario.at(now);
        List<String>     before   = describe(sprint);
        FORECAST.lastDay(sprint, now);
        assertEquals(before, describe(sprint));
    }

    private static List<String> describe(Sprint sprint) {
        return sprint.getTasks().stream().map(task -> task.getName() + task.getStart() + task.getFinish() + task.getTimeSpent()
                + task.getRemainingEstimate() + task.getResourceId() + task.getTaskStatus()).toList();
    }

    @Test
    void writesTheTable() throws Exception {
        StringBuilder text = new StringBuilder();
        for (int hour : new int[]{MORNING, EVENING}) {
            text.append(String.format(Locale.ROOT, "%n%-42s %4s | %-19s | %-19s | wrong by so many working days, for each day at %d:00%n%-42s %4s | %7s %5s %5s | %7s %5s %5s |%n",
                    "", "", "straight line", "forecast", hour, "scenario", "days", "average", "jump", "none", "average", "jump", "none"));
            for (ForecastScenario scenario : ForecastScenarios.all()) {
                Result current = evaluate(scenario, STRAIGHT_LINE, hour);
                Result planned = evaluate(scenario, FORECAST, hour);
                text.append(String.format(Locale.ROOT, "%-42s %4d | %7.1f %5d %5d | %7.1f %5d %5d | %s%n%s%s%n", scenario.name,
                        workingDaysBetween(scenario.start, scenario.realEnd()) + 1, current.average(), current.biggestJump(), current.missing(),
                        planned.average(), planned.biggestJump(), planned.missing(), current.errors().stream().limit(20).toList(),
                        " ".repeat(94), planned.errors().stream().limit(20).toList()));
            }
        }
        Path file = Path.of("test-results", "forecast", "forecast.txt");
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
        assertTrue(text.length() > 0);
    }

    /** Three people work, then the first one is sick. Later nobody can work, and then only the first one works. */
    @Test
    void theLineHasAKinkWhenNobodyCanWork() {
        ForecastScenario scenario = ForecastScenarios.teamsWithAbsences().getFirst();
        LocalDateTime    now      = scenario.day(3).atTime(EVENING, 0);
        ReleaseForecast  forecast = ReleaseForecaster.forecast(scenario.at(now), now);
        assertEquals(scenario.day(3), forecast.startDay());
        assertEquals(scenario.day(18), forecast.lastDay());
        // March 4 is a Wednesday: two people for three days, a weekend, then nobody until March 17, then one person
        assertEquals(List.of(12, 10, 8, 8, 8, 6, 6, 6, 6, 6, 6, 6, 6, 6, 5, 4, 3, 3, 3, 2, 1, 0),
                forecast.remaining().stream().map(work -> (int) (work.toMinutes() / 450)).toList());
    }

    @Test
    void theLineStartsWithTheOpenWork() {
        for (ForecastScenario scenario : ForecastScenarios.all()) {
            LocalDateTime   now      = scenario.day(2).atTime(EVENING, 0);
            Sprint          sprint   = scenario.at(now);
            ReleaseForecast forecast = ReleaseForecaster.forecast(sprint, now);
            if (!forecast.remaining().isEmpty()) {
                sprint.propagateTimeTracking();
                assertEquals(sprint.getRemaining().toMinutes(), forecast.remaining().getFirst().toMinutes(), 1, scenario.name);
                assertEquals(0, forecast.remaining().getLast().toMinutes(), scenario.name);
                assertEquals(forecast.lastDay(), forecast.startDay().plusDays(forecast.remaining().size() - 1), scenario.name);
            }
        }
    }

    /** The slider shows what the team has seen on each day, so a sick leave is not known before it starts. */
    @Test
    void theReplayShowsWhatWasKnownOnEachDay() {
        List<ForecastScenario> scenarios = new ArrayList<>(ForecastScenarios.teamsWithAbsences());
        scenarios.addAll(ForecastScenarios.teams());
        scenarios.addAll(ForecastScenarios.calendars());
        for (ForecastScenario scenario : scenarios) {
            if (scenario.name.contains("another person")) {
                continue; // the replay does not know who had the task before
            }
            LocalDate             last   = scenario.realEnd();
            List<ReleaseForecast> replay = ReleaseForecaster.replay(scenario.at(last.atTime(EVENING, 0)), scenario.start, last);
            for (int i = 0; i < replay.size(); i++) {
                LocalDateTime now = scenario.start.plusDays(i).atTime(EVENING, 0);
                assertEquals(ReleaseForecaster.forecast(scenario.at(now), now), replay.get(i), scenario.name + " " + now);
            }
        }
    }

    @Test
    void theReplayOfABigSprintIsFastEnough() {
        ForecastScenario scenario = new ForecastScenario("replay", LocalDate.of(2026, 3, 2));
        for (int i = 0; i < 10; i++) {
            scenario.person("P" + i);
        }
        for (int i = 0; i < 100; i++) {
            scenario.task("T" + i, "P" + i % 10, 4, i < 20 ? new String[0] : new String[]{"T" + (i - 17)});
        }
        LocalDate last   = scenario.realEnd();
        Sprint    sprint = scenario.at(last.atTime(EVENING, 0));
        long      start  = System.nanoTime();
        int       days   = ReleaseForecaster.replay(sprint, scenario.start, last).size();
        long      time   = (System.nanoTime() - start) / 1_000_000;
        System.out.println("Replay of " + days + " days with 100 tasks: " + time + " ms");
        assertTrue(time < 2000, time + " ms");
    }
}
