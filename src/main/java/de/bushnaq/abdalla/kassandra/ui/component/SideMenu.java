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

package de.bushnaq.abdalla.kassandra.ui.component;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Nav;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.router.RouterLink;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.ui.MenuSection;
import de.bushnaq.abdalla.kassandra.ui.view.Backlog;
import de.bushnaq.abdalla.kassandra.ui.view.SprintOverview;
import de.bushnaq.abdalla.kassandra.ui.view.SprintListView;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Main menu at the left side: the sections, and below them the sprints that are not closed.
 */
public class SideMenu extends Nav {
    /** Prefix of the identifiers of the sections, followed by the lower case section name. */
    public static final  String                  ID_SECTION_PREFIX = "main-layout-menu-";
    /** Prefix of the identifiers of the sprints, followed by the sprint name. */
    public static final  String                  ID_SPRINT_PREFIX  = "main-layout-menu-sprint-";
    private static final int                     MAX_SPRINTS       = 8;
    private static final DateTimeFormatter       START_FORMAT      = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
    private              UUID                    currentSprintId;
    private final        Map<MenuSection, Span>  counters          = new EnumMap<>(MenuSection.class);
    private final        Map<MenuSection, RouterLink> sectionLinks = new EnumMap<>(MenuSection.class);
    private final        Map<UUID, RouterLink>   sprintLinks       = new HashMap<>();
    private final        Div                     sprints           = new Div();

    /**
     * Creates the menu without sprints.
     *
     * @param sections  the sections this user may open
     * @param userEmail the user whose absences are opened
     */
    public SideMenu(List<MenuSection> sections, String userEmail) {
        addClassName("side-menu");
        setAriaLabel("Main menu");
        for (MenuSection section : sections) {
            Class<? extends Component> view = section.getPages().getFirst().view();
            RouterLink link = section == MenuSection.ABSENCES
                    ? new RouterLink("", view, new RouteParameters("user-email", userEmail))
                    : new RouterLink("", view);
            link.setId(ID_SECTION_PREFIX + section.name().toLowerCase(Locale.ROOT));
            link.addClassName("side-menu-link");
            Span counter = new Span();
            counter.addClassName("side-menu-value");
            counters.put(section, counter);
            Component icon = section.getIcon().create();
            icon.getElement().setAttribute("aria-hidden", "true");
            link.add(icon, label(section.getTitle()), counter);
            sectionLinks.put(section, link);
            add(link);
        }
        add(sprints);
    }

    /**
     * Marks the current section and sprint.
     *
     * @param section  the section of the current page, or null
     * @param sprintId the sprint that the page shows, or null
     */
    public void setCurrent(MenuSection section, UUID sprintId) {
        currentSprintId = sprintId;
        boolean sprintInMenu = sprintId != null && sprintLinks.containsKey(sprintId);
        sectionLinks.forEach((key, link) -> mark(link, key == section && !sprintInMenu));
        sprintLinks.forEach((id, link) -> mark(link, id.equals(sprintId)));
    }

    /**
     * Sets the number behind a section.
     *
     * @param section the section
     * @param count   the number
     */
    public void setCount(MenuSection section, long count) {
        Span counter = counters.get(section);
        if (counter != null) {
            counter.setText(String.valueOf(count));
        }
    }

    /**
     * Shows the sprints that are not closed.
     *
     * @param allSprints all sprints that the user may see
     * @param now        the current time
     */
    public void setSprints(List<Sprint> allSprints, LocalDateTime now) {
        sprints.removeAll();
        sprintLinks.clear();
        Map<SprintMenuGroup, List<Sprint>> groups = new EnumMap<>(SprintMenuGroup.class);
        allSprints.forEach(sprint -> SprintMenuGroup.of(sprint, now)
                .ifPresent(group -> groups.computeIfAbsent(group, key -> new ArrayList<>()).add(sprint)));
        groups.forEach((group, members) -> {
            members.sort(Comparator.comparing(group == SprintMenuGroup.PLANNING ? Sprint::getStart : Sprint::getEnd,
                    Comparator.nullsLast(Comparator.naturalOrder())));
            Span title = new Span(group.getTitle());
            title.addClassName("side-menu-title");
            sprints.add(title);
            members.stream().limit(MAX_SPRINTS).forEach(sprint -> sprints.add(createSprintLink(sprint, group)));
            if (members.size() > MAX_SPRINTS) {
                RouterLink more = new RouterLink("", SprintListView.class);
                more.addClassNames("side-menu-link", "side-menu-more");
                more.add(label(members.size() - MAX_SPRINTS + " more"));
                sprints.add(more);
            }
        });
        sprintLinks.forEach((id, link) -> mark(link, id.equals(currentSprintId)));
    }

    private RouterLink createSprintLink(Sprint sprint, SprintMenuGroup group) {
        boolean    planning = group == SprintMenuGroup.PLANNING;
        RouterLink link     = new RouterLink("", planning ? Backlog.class : SprintOverview.class);
        link.setQueryParameters(QueryParameters.of("sprint", sprint.getId().toString()));
        link.setId(ID_SPRINT_PREFIX + sprint.getName());
        link.addClassName("side-menu-link");
        link.add(label(sprint.getName()));
        if (planning) {
            Span start = new Span(sprint.getStart() == null ? "" : START_FORMAT.format(sprint.getStart()));
            start.addClassName("side-menu-value");
            link.add(start);
        } else {
            long percent = Math.round(100 * SprintMenuGroup.progress(sprint));
            Div  bar     = new Div();
            bar.addClassName("side-menu-bar");
            bar.getElement().setAttribute("role", "img");
            bar.getElement().setAttribute("aria-label", percent + "% done");
            if (group == SprintMenuGroup.ATTENTION) {
                bar.addClassName("side-menu-bar-late");
            }
            Div done = new Div();
            done.setWidth(percent + "%");
            bar.add(done);
            link.add(bar);
        }
        sprintLinks.put(sprint.getId(), link);
        return link;
    }

    private static Span label(String text) {
        Span label = new Span(text);
        label.addClassName("side-menu-label");
        return label;
    }

    private static void mark(RouterLink link, boolean current) {
        link.setClassName("side-menu-current", current);
        if (current) {
            link.getElement().setAttribute("aria-current", "page");
        } else {
            link.getElement().removeAttribute("aria-current");
        }
    }
}
