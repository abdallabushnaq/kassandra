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

package de.bushnaq.abdalla.kassandra.ui.component;

/**
 * Creates the script that draws a chart in the browser.
 */
public final class ChartScript {

    private ChartScript() {
    }

    /**
     * Loads the code of a chart and draws it. A page can ask for the same chart twice in a short time, for example when it
     * restores the dark theme. The browser may then finish the first request last, so only the newest one is drawn.
     *
     * @param bundle the file with the code of the chart, below /js/generated
     * @param call   draws the chart. The first parameter $0 of the script must be the id of the container
     * @return the script
     */
    public static String draw(String bundle, String call) {
        return """
                const container = document.getElementById($0);
                if (!container) return;
                const request = (container.chartRequest || 0) + 1;
                container.chartRequest = request;
                import('/js/generated/%s').then(() => {
                    if (container.chartRequest === request) {
                        %s;
                    }
                });
                """.formatted(bundle, call);
    }
}
