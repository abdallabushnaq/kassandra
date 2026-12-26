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

package de.bushnaq.abdalla.kassandra.rest.dto.overview;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class SprintDto {
    @Deprecated
    public String        color; // hex rgba string like #rrggbbaa
    public Boolean       delay;
    public LocalDateTime end;
    public List<String>  exceptions = new ArrayList<>();
    public Boolean       hasGantt;
    public UUID          id;
    public String        jiraUrl;
    public String        key;
    public String        name;
    /** True if the planned end has passed, or the forecast is far behind it, like in the side menu. */
    public boolean       needsAttention;
    /** Work progress as a fraction of total estimated effort, or {@code null} when unavailable. */
    public Double        progress;
    public LocalDateTime start;
    public String        status;
}
