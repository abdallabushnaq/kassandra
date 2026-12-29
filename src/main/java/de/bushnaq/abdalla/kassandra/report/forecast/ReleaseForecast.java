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

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

/**
 * The expected end of a sprint, and the way to it.
 *
 * @param lastDay   the last working day; if all work is done, the day of the last logged work; {@code null} if there is no forecast
 * @param startDay  the forecast begins at the end of this day
 * @param remaining open work at the end of {@code startDay} and of each day after it, until {@code lastDay}; empty if there
 *                  is no open work or no forecast
 * @param problem   why there is no forecast, or {@code null}
 */
public record ReleaseForecast(LocalDate lastDay, LocalDate startDay, List<Duration> remaining, String problem) {

    static ReleaseForecast none(String problem) {
        return new ReleaseForecast(null, null, List.of(), problem);
    }

    /**
     * There is nothing left to forecast.
     *
     * @param lastWork the day of the last logged work, or {@code null}
     * @return a forecast without open work
     */
    public static ReleaseForecast finished(LocalDate lastWork) {
        return new ReleaseForecast(lastWork, null, List.of(), null);
    }
}
