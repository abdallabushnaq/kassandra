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
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Tests the names of places. */
class PlaceNameTest {

    private static String name(String country, String state) {
        Location location = new Location();
        location.setCountry(country);
        location.setState(state);
        return PlaceName.of(location);
    }

    @Test
    void namesCountryAndRegion() {
        assertEquals("Germany, North Rhine-Westphalia", name("DE", "nw"));
        assertEquals("United States, California", name("US", "ca"));
        assertEquals("Germany", name("DE", "DE"));
        assertEquals("Germany", name("DE", null));
        assertEquals("Germany", name("DE", "unknown"));
        assertEquals("", PlaceName.of(null));
    }
}
