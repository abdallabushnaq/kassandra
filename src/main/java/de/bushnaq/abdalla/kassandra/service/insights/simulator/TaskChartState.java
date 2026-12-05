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

import de.bushnaq.abdalla.kassandra.dto.TaskStatus;
import de.bushnaq.abdalla.kassandra.dto.Worklog;

import java.time.Duration;
import java.util.List;

/**
 * Original task data replaced while a replay is applied for metrics or chart generation.
 *
 * @param worklogs original task worklog list
 * @param timeSpent original spent effort
 * @param remainingEstimate original remaining estimate
 * @param progress original task progress
 * @param taskStatus original derived task status
 */
record TaskChartState(List<Worklog> worklogs, Duration timeSpent, Duration remainingEstimate,
                      Float progress, TaskStatus taskStatus) {
}
