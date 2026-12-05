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

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * One worklog returned by a replay for a task.
 *
 * <p>Rescheduled rows aggregate work by date. When overrun capping changes no task, the replay instead retains the
 * original rows unchanged. In either case these values describe an in-memory result, not a persisted update.
 *
 * @param start             timestamp assigned to the replayed work
 * @param timeSpent         effort scheduled for that worklog
 * @param remainingEstimate task estimate remaining after that worklog
 */
public record ReplayWorklog(LocalDateTime start, Duration timeSpent, Duration remainingEstimate) {
}
