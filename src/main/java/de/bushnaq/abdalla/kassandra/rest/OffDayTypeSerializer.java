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

package de.bushnaq.abdalla.kassandra.rest;

import de.bushnaq.abdalla.kassandra.dao.OffDayDAO;
import de.bushnaq.abdalla.kassandra.dto.OffDayType;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/**
 * Hides the reason of an absence from colleagues, in every answer of the REST API. Only the person and administrators
 * get it. All others learn that somebody is away, and whether this was planned.
 */
public class OffDayTypeSerializer extends ValueSerializer<OffDayType> {

    private static boolean canSeeReason(Object absence) {
        return SecurityUtils.isAdmin() || absence instanceof OffDayDAO offDay && offDay.getUser() != null
                && SecurityUtils.isUserLoggedIn() && SecurityUtils.getUserEmail().equalsIgnoreCase(offDay.getUser().getEmail());
    }

    @Override
    public void serialize(OffDayType type, JsonGenerator generator, SerializationContext context) {
        generator.writeString((canSeeReason(generator.currentValue()) ? type : type.hideReason()).name());
    }
}
