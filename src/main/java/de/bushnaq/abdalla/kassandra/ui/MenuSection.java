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

package de.bushnaq.abdalla.kassandra.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.router.Route;
import de.bushnaq.abdalla.kassandra.ui.view.*;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Entries of the side menu. The pages of an entry are shown as tabs at the top of the page.
 */
public enum MenuSection {
    SPRINTS("All sprints", VaadinIcon.LINES, List.of(
            new Page("Sprints", SprintListView.class),
            new Page("Quality Board", QualityBoard.class),
            new Page("Active Sprints", ActiveSprints.class),
            new Page("Backlog", Backlog.class),
            new Page("Insights", InsightsView.class))),
    PRODUCTS("Products", VaadinIcon.CUBE, List.of(
            new Page("Products", ProductListView.class),
            new Page("Versions", VersionListView.class),
            new Page("Features", FeatureListView.class))),
    /** Only for administrators. */
    PEOPLE("People", VaadinIcon.USERS, List.of(
            new Page("Users", UserListView.class),
            new Page("User Groups", UserGroupListView.class),
            new Page("Work Weeks", WorkWeekListView.class))),
    ABSENCES("Absences", VaadinIcon.CALENDAR_USER, List.of(
            new Page("Off Days", OffDayListView.class),
            new Page("Availability", AvailabilityListView.class),
            new Page("Location", LocationListView.class),
            new Page("Work Week", UserWorkWeekListView.class)));

    @Getter
    private final VaadinIcon icon;
    @Getter
    private final List<Page> pages;
    @Getter
    private final String     title;

    MenuSection(String title, VaadinIcon icon, List<Page> pages) {
        this.title = title;
        this.icon  = icon;
        this.pages = pages;
    }

    /**
     * Finds the section that contains a page.
     *
     * @param view the page
     * @return the section, or empty for pages of the user menu
     */
    public static Optional<MenuSection> of(Class<?> view) {
        return Arrays.stream(values())
                .filter(section -> section.pages.stream().anyMatch(page -> page.view().equals(view)))
                .findFirst();
    }

    /**
     * One page of a section.
     *
     * @param title text of the tab
     * @param view  the page
     */
    public record Page(String title, Class<? extends Component> view) {

        /**
         * Reads the route of the page without its parameters.
         *
         * @return the route, for example {@code sprint-list}
         */
        public String route() {
            return view.getAnnotation(Route.class).value().split("/:")[0];
        }
    }
}
