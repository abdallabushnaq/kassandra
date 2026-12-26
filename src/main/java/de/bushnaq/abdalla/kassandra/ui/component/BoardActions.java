/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.ui.component;

import de.bushnaq.abdalla.kassandra.dto.Task;
import de.bushnaq.abdalla.kassandra.dto.TaskStatus;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * What the user can do with the cards of a board.
 *
 * @param changeStatus moves a task to another column
 * @param logWork      records work, called for a click on the card or on its clock
 * @param open         opens the task, called for a click on its name
 * @param canChange    decides if a task can be moved
 * @param canLogWork   decides if a card shows the clock
 */
public record BoardActions(BiConsumer<Task, TaskStatus> changeStatus, Consumer<Task> logWork, Consumer<Task> open,
                           Predicate<Task> canChange, Predicate<Task> canLogWork) {
}
