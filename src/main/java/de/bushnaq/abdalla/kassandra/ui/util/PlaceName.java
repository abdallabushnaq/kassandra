/*
 *
 * Copyright (C) 2025-2025 Abdalla Bushnaq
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

package de.bushnaq.abdalla.kassandra.ui.util;

import de.bushnaq.abdalla.kassandra.dto.Location;
import de.focus_shift.jollyday.core.HolidayManager;
import de.focus_shift.jollyday.core.ManagerParameters;

import java.util.Locale;

/**
 * Names the place where somebody works.
 */
public final class PlaceName {

    private PlaceName() {
    }

    /**
     * Names the country of a place.
     *
     * @param location the place, or null
     * @return for example "Germany", or an empty text
     */
    public static String getCountry(Location location) {
        return location == null || location.getCountry() == null ? "" : Locale.of("", location.getCountry()).getDisplayCountry(Locale.ENGLISH);
    }

    /**
     * Names the region of a place.
     *
     * @param location the place, or null
     * @return for example "Bavaria", or an empty text for the whole country or if the region has no name
     */
    public static String getRegion(Location location) {
        String region = location == null ? null : location.getState();
        if (getCountry(location).isEmpty() || region == null || region.isBlank() || region.equalsIgnoreCase(location.getCountry())) {
            return "";
        }
        try {
            String name = HolidayManager.getInstance(ManagerParameters.create(location.getCountry())).getCalendarHierarchy()
                    .getChildren().get(region).getDescription(Locale.ENGLISH);
            return name == null || name.isBlank() ? "" : name;
        } catch (RuntimeException e) {
            return ""; // no holidays are known for this region
        }
    }

    /**
     * Names a place with its country and region.
     *
     * @param location the place, or null
     * @return for example "Germany, Bavaria", or only the country if the region has no name
     */
    public static String of(Location location) {
        String region = getRegion(location);
        return region.isEmpty() ? getCountry(location) : getCountry(location) + ", " + region;
    }
}
