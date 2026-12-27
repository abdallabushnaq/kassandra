/*
 *
 * Copyright (C) 2026-2026 Abdalla Bushnaq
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

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.User;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Says in one or two sentences who is away. Unplanned absences come first, because the plan does not know them.
 */
public final class AbsenceSentence {
    private static final int MAX_NAMES = 3;
    private static final int NEXT_DAYS = 14;

    private AbsenceSentence() {
    }

    private record Away(String name, Absence absence) {
    }

    /**
     * Describes the absences of today and of the next two weeks.
     *
     * @param people the people with a calendar
     * @param today  the current day
     * @return for example "Opal Hill is away until March 24, unplanned. Next: Christopher Paul from March 30."
     */
    public static String of(List<User> people, LocalDate today) {
        List<Away> all = people.stream().flatMap(person -> Absence.of(person).stream().map(absence -> new Away(person.getName(), absence))).toList();
        List<Away> now = all.stream().filter(away -> away.absence().contains(today))
                .sorted(Comparator.comparing((Away away) -> !away.absence().type().isUnplanned()).thenComparing(away -> away.absence().lastDay())).toList();
        List<Away> next = all.stream().filter(away -> away.absence().firstDay().isAfter(today) && !away.absence().firstDay().isAfter(today.plusDays(NEXT_DAYS)))
                .sorted(Comparator.comparing(away -> away.absence().firstDay())).toList();
        StringBuilder text = new StringBuilder();
        if (now.isEmpty()) {
            text.append("Nobody is away today.");
        } else if (now.size() > MAX_NAMES) {
            long unplanned = now.stream().filter(away -> away.absence().type().isUnplanned()).count();
            text.append(now.size()).append(" people are away today").append(unplanned == 0 ? "." : ", " + unplanned + " of them unplanned.");
        } else {
            List<String> parts = new ArrayList<>();
            for (Away away : now) {
                parts.add(away.name() + " is away " + (away.absence().lastDay().equals(today) ? "today" : "until " + format(away.absence().lastDay()))
                        + (away.absence().type().isUnplanned() ? ", unplanned" : ""));
            }
            text.append(String.join(". ", parts)).append(".");
        }
        if (!next.isEmpty()) {
            text.append(" Next: ").append(next.getFirst().name()).append(" from ").append(format(next.getFirst().absence().firstDay())).append(".");
        }
        return text.toString();
    }

    private static String format(LocalDate day) {
        return SprintKeyNumbers.formatDay(day.atStartOfDay(), ParameterOptions.getLocalNow());
    }
}
