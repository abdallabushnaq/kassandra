/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.service.insights;

import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.util.date.DateUtil;
import de.bushnaq.abdalla.util.date.ReportUtil;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * The four numbers that say how a sprint is doing. They use the same {@link SprintDelay} as the chart and all other
 * numbers of the sprint.
 */
public final class SprintKeyNumbers {
    private static final DateTimeFormatter DAY                 = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_AND_YEAR        = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH);
    private static final String            NONE                = "\u2013";
    private static final double            WORKING_DAY_SECONDS = 450 * 60;

    private SprintKeyNumbers() {
    }

    /**
     * Calculates the numbers.
     *
     * @param sprint sprint with a start, an end and calculated times
     * @param now    current time
     * @return delay, work left, finished part and planned end, in this order
     */
    public static List<KeyNumber> of(Sprint sprint, LocalDateTime now) {
        SprintDelay delay     = SprintDelay.of(sprint, now);
        Duration    remaining = sprint.getRemaining() == null ? Duration.ZERO : sprint.getRemaining();
        boolean     finished  = sprint.isClosed() || sprint.getRemaining() != null && remaining.isZero();
        return List.of(finished ? finished(sprint, delay, now) : delay(sprint, delay, remaining, now),
                workLeft(delay, remaining, finished), done(sprint, remaining), end(sprint, finished, now));
    }

    private static KeyNumber delay(Sprint sprint, SprintDelay delay, Duration remaining, LocalDateTime now) {
        if (delay.schedule() == null) {
            return new KeyNumber("Behind the plan", NONE,
                    now.isBefore(sprint.getStart()) ? "Starts on " + formatDay(sprint.getStart(), now) : "", false);
        }
        // The same rounding as the line in the chart
        long days = toDays(delay.schedule());
        if (days < 0) {
            return new KeyNumber("Ahead of the plan", formatDays(-days), "", false);
        }
        if (days == 0) {
            return new KeyNumber("Behind the plan", "0 days", "The sprint follows its plan", false);
        }
        String note = "";
        if (delay.planReached() != null) {
            // More work than in the whole plan counts from the first day, but the plan never had it
            note = delay.planReached().toLocalDate().isAfter(sprint.getStart().toLocalDate())
                    ? "The plan had " + formatHours(remaining) + " on " + formatDay(delay.planReached(), now)
                    : "Counted from the start of the sprint";
        }
        return new KeyNumber("Behind the plan", formatDays(days), note, true);
    }

    private static KeyNumber finished(Sprint sprint, SprintDelay delay, LocalDateTime now) {
        String note = sprint.getReleaseDate() == null ? "" : "Last work on " + formatDay(sprint.getReleaseDate(), now);
        if (delay.schedule() == null) {
            return new KeyNumber("Finished", NONE, note, false);
        }
        long days = toDays(delay.schedule());
        return days == 0 ? new KeyNumber("Finished", "On time", note, false)
                : new KeyNumber(days > 0 ? "Finished late" : "Finished early", formatDays(Math.abs(days)), note, days > 0);
    }

    private static KeyNumber workLeft(SprintDelay delay, Duration remaining, boolean finished) {
        String note = "";
        if (!finished && delay.effort() != null) {
            Duration planned = remaining.minus(delay.effort());
            note = "The plan has " + formatHours(planned.isNegative() ? Duration.ZERO : planned) + " left";
        }
        return new KeyNumber("Work left", formatHours(remaining), note, false);
    }

    private static KeyNumber done(Sprint sprint, Duration remaining) {
        Duration worked   = sprint.getWorked() == null ? Duration.ZERO : sprint.getWorked();
        Duration estimate = DateUtil.add(worked, remaining);
        double   progress = estimate.isZero() ? 0 : ReportUtil.calculateProgress(worked, estimate);
        return new KeyNumber("Done", String.format(Locale.ROOT, "%.0f%%", 100 * progress),
                formatHours(worked) + " of " + formatHours(estimate), false);
    }

    private static KeyNumber end(Sprint sprint, boolean finished, LocalDateTime now) {
        String  note = "";
        boolean late = !finished && now.isAfter(sprint.getEnd());
        if (!finished && sprint.getReleaseDate() != null && !now.isBefore(sprint.getStart())) {
            // The planned end is the end of the delivery buffer
            boolean bufferIsUsed = sprint.getReleaseDate().toLocalDate().isAfter(sprint.getEnd().toLocalDate());
            note = "Forecast " + formatDay(sprint.getReleaseDate(), now) + (bufferIsUsed ? ", the buffer is not enough" : "");
            late = late || bufferIsUsed;
        } else if (!finished && sprint.getForecastProblem() != null && !now.isBefore(sprint.getStart())) {
            note = "No forecast: " + sprint.getForecastProblem();
        }
        return new KeyNumber("Planned end", formatDay(sprint.getEnd(), now), note, late);
    }

    /**
     * Writes a day, with the year only if it is not the current one.
     *
     * @param time the day
     * @param now  current time
     * @return for example {@code April 8}
     */
    public static String formatDay(LocalDateTime time, LocalDateTime now) {
        LocalDate day = time.toLocalDate();
        return (day.getYear() == now.getYear() ? DAY : DAY_AND_YEAR).format(day);
    }

    /** Rounds working time to days. */
    static long toDays(Duration time) {
        return Math.round(time.toSeconds() / WORKING_DAY_SECONDS);
    }

    private static String formatDays(long days) {
        return days + (days == 1 ? " day" : " days");
    }

    /**
     * Writes a duration in hours, less than one hour in minutes.
     *
     * @param duration a duration that is not negative
     * @return for example {@code 112h}
     */
    public static String formatHours(Duration duration) {
        long minutes = Math.round(duration.toSeconds() / 60.0);
        return minutes > 0 && minutes < 60 ? minutes + "m" : Math.round(minutes / 60.0) + "h";
    }

    /**
     * One number of the overview.
     *
     * @param label what the number says
     * @param value the number with its unit
     * @param note  one short explanation, may be empty
     * @param late  {@code true} if the number needs attention
     */
    public record KeyNumber(String label, String value, String note, boolean late) {
    }
}
