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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Immutable results for all tasks processed by a worklog replay.
 *
 * <p>Task IDs refer to the observed sprint; independently generated reference snapshots must instead be matched by
 * stable task key. The replay is a counterfactual calculation and is not written back to the database.
 *
 * @param tasksById task replay data indexed by task ID
 */
public record ReplayResult(Map<UUID, TaskReplay> tasksById) {
    /**
     * Copies the result map to prevent callers from changing the replay output.
     *
     * @param tasksById task replay data indexed by task ID
     */
    public ReplayResult {
        tasksById = Collections.unmodifiableMap(new LinkedHashMap<>(tasksById));
    }
}
