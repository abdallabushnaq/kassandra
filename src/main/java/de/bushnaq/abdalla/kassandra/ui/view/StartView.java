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

package de.bushnaq.abdalla.kassandra.ui.view;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import de.bushnaq.abdalla.kassandra.rest.api.TaskApi;
import jakarta.annotation.security.PermitAll;
import lombok.extern.slf4j.Slf4j;

/**
 * Start address after the login. It has no content and opens the first page: people with open tasks see them, everybody
 * else sees all sprints.
 */
@Route("")
@PermitAll
@Slf4j
public class StartView extends Div implements BeforeEnterObserver {
    private final TaskApi taskApi;

    public StartView(TaskApi taskApi) {
        this.taskApi = taskApi;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        event.forwardTo(hasOpenTasks() ? MyWork.class : AllSprintsTimeline.class);
    }

    private boolean hasOpenTasks() {
        try {
            return !taskApi.getMine().isEmpty();
        } catch (Exception e) {
            log.warn("Cannot look for open tasks, the start page is All sprints", e); // must not block the login
            return false;
        }
    }
}
