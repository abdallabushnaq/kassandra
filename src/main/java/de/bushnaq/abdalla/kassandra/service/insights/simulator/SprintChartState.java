/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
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

package de.bushnaq.abdalla.kassandra.service.insights.simulator;

import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.Worklog;
import de.bushnaq.abdalla.kassandra.report.dao.WorklogRemaining;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Sprint-level aggregates saved before temporarily applying replay worklogs for reporting.
 *
 * <p>These are restored after task and calendar state so the caller sees the exact pre-application sprint state.
 *
 * @param worklogs original sprint worklogs
 * @param worklogRemaining original remaining-effort history
 * @param worked original spent effort
 * @param remaining original remaining effort
 * @param originalEstimation original sprint estimation
 * @param releaseDate original actual or extrapolated release date
 * @param status original sprint status
 */
record SprintChartState(List<Worklog> worklogs, List<WorklogRemaining> worklogRemaining,
                        Duration worked, Duration remaining, Duration originalEstimation,
                        LocalDateTime releaseDate, Status status) {
}
