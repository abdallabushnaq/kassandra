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

package de.bushnaq.abdalla.kassandra.ui.view;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.shared.Registration;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.ai.insights.SentenceWriter;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.rest.dto.overview.SprintOverviewDto;
import de.bushnaq.abdalla.kassandra.service.SprintsOverviewService;
import de.bushnaq.abdalla.kassandra.service.insights.SprintAttention;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;
import de.bushnaq.abdalla.kassandra.service.insights.SprintSentence;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.ChartScript;
import de.bushnaq.abdalla.kassandra.ui.component.SentencePanel;
import de.bushnaq.abdalla.kassandra.ui.component.ThemeChangedEvent;
import jakarta.annotation.security.PermitAll;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * All sprints on a timeline, and below it the sprints that need attention with the reason.
 */
@Route(value = AllSprintsTimeline.ROUTE, layout = MainLayout.class)
@PageTitle("All sprints")
@PermitAll
@Slf4j
public class AllSprintsTimeline extends AbstractSprintsPage {
    /** Prefix of the link to a sprint that needs attention. */
    public static final String                 ATTENTION_LINK_PREFIX = "attention-sprint-";
    /** The table of the sprints that need attention. */
    public static final String                 ATTENTION_TABLE       = "attention-table";
    /** Identifier of the container of the timeline. */
    public static final String                 OVERVIEW_CONTAINER_ID = "sprints-overview-chart-container";
    public static final String                 ROUTE                 = "all-sprints";
    /** Names the sprints that are not in the timeline. */
    public static final String                 UNDATED_ID            = "sprints-undated";
    private final       Div                    attention             = new Div();
    private final       Div                    chart                 = new Div();
    private final       JsonMapper             jsonMapper;
    /** Why a sprint needs attention. */
    private final       Map<UUID, String>      reasons               = new HashMap<>();
    /** The most important fact about the shown sprints. */
    private final       Div                    sentence              = new Div();
    @Autowired
    private             SentenceWriter         sentenceWriter;
    private             List<Sprint>           shownSprints          = List.of();
    private final       SprintsOverviewService sprintsOverviewService;
    private             Registration           themeRegistration;
    /** The sprints without dates. */
    private final       Paragraph              undated               = new Paragraph();

    public AllSprintsTimeline(Clock clock, JsonMapper jsonMapper, SprintsOverviewService sprintsOverviewService) {
        super(clock, "the timeline of all sprints");
        this.jsonMapper             = jsonMapper;
        this.sprintsOverviewService = sprintsOverviewService;
        chart.setId(OVERVIEW_CONTAINER_ID);
        chart.addClassName("sprints-timeline");
        attention.addClassName("sprints-attention");
        attention.add(new H3("Needs attention"), getGridPanelWrapper());
        sentence.setWidthFull();
        undated.setId(UNDATED_ID);
        undated.addClassName("sprints-undated");
        add(sentence, chart, undated, attention);
    }

    /**
     * Draws the timeline. The data comes from here, so the browser only gets the sprints that the user may see.
     */
    private void drawTimeline() {
        getUI().ifPresent(ui -> {
            try {
                SprintOverviewDto data = sprintsOverviewService.getOverview(ParameterOptions.getLocalNow(), null,
                        ui.getElement().getThemeList().contains(Lumo.DARK), shownSprints.stream().map(Sprint::getId).collect(Collectors.toSet()));
                ui.getPage().executeJs(
                        ChartScript.draw("sprints-overview/sprints-overview-bundle.js", "window.mountSprintsOverviewChart($0, JSON.parse($1))"),
                        OVERVIEW_CONTAINER_ID, jsonMapper.writeValueAsString(data));
            } catch (Exception e) {
                log.error("Failed to draw the timeline of the sprints", e);
            }
        });
    }

    @Override
    protected void initGrid(Clock clock) {
        Grid<Sprint> grid = getGrid();
        grid.setId(ATTENTION_TABLE);
        grid.addClassName("list-table");
        grid.addThemeVariants(GridVariant.LUMO_NO_BORDER);
        grid.addItemClickListener(event -> openSprint(event.getItem()));
        grid.addComponentColumn(sprint -> {
            RouterLink link = new RouterLink(sprint.getName(), SprintOverview.class);
            link.setQueryParameters(QueryParameters.of("sprint", sprint.getId().toString()));
            link.setId(ATTENTION_LINK_PREFIX + sprint.getName());
            return link;
        }).setHeader("Sprint").setWidth("120px").setFlexGrow(0);
        grid.addComponentColumn(sprint -> new Span(reasons.get(sprint.getId()))).setHeader("Why").setWidth("200px").setFlexGrow(1);
        grid.addColumn(sprint -> SprintKeyNumbers.formatDay(sprint.getEnd(), ParameterOptions.getLocalNow())).setHeader("Planned end")
                .setWidth("130px").setFlexGrow(0);
        grid.addComponentColumn(AbstractSprintsPage::createDoneBar).setHeader("Done").setWidth("150px").setFlexGrow(0);
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        themeRegistration = ComponentUtil.addListener(event.getUI(), ThemeChangedEvent.class, change -> {
            if (chart.isVisible()) {
                drawTimeline();
            }
        });
    }

    @Override
    protected void onDetach(DetachEvent event) {
        if (themeRegistration != null) {
            themeRegistration.remove();
            themeRegistration = null;
        }
        super.onDetach(event);
    }

    @Override
    protected void showSprints(List<Sprint> sprints) {
        shownSprints = sprints;
        List<Sprint> withoutDates = sprints.stream().filter(sprint -> sprint.getStart() == null && sprint.getEnd() == null).toList();
        showUndated(withoutDates);
        // The calendar alone does not help
        chart.setVisible(!getAllSprints().isEmpty() && (sprints.isEmpty() || withoutDates.size() < sprints.size()));
        List<SprintAttention> late = SprintAttention.of(sprints, ParameterOptions.getLocalNow());
        reasons.clear();
        late.forEach(entry -> reasons.put(entry.sprint().getId(), entry.reason()));
        getDataProvider().getItems().clear();
        late.forEach(entry -> getDataProvider().getItems().add(entry.sprint()));
        getDataProvider().refreshAll();
        attention.setVisible(!late.isEmpty());
        sentence.removeAll();
        SprintSentence.ofAll(sprints, ParameterOptions.getLocalNow()).ifPresent(fact -> sentence.add(
                new SentencePanel(fact, late.isEmpty() ? "" : late.getFirst().sprint().getName(), List.of(), sentenceWriter)));
        if (chart.isVisible()) {
            drawTimeline();
        }
    }

    /**
     * Names the sprints that the timeline cannot show, with links to their plans.
     */
    private void showUndated(List<Sprint> sprints) {
        undated.removeAll();
        undated.setVisible(!sprints.isEmpty());
        undated.add(sprints.size() == 1 ? "This sprint has no dates yet, they come from its tasks: " : "These sprints have no dates yet, they come from their tasks: ");
        for (Sprint sprint : sprints) {
            if (sprint != sprints.getFirst()) {
                undated.add(", ");
            }
            RouterLink link = new RouterLink(sprint.getName(), SprintPlan.class);
            link.setQueryParameters(QueryParameters.of("sprint", sprint.getId().toString()));
            undated.add(link);
        }
    }
}
