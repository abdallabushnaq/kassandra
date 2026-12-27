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
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.*;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import com.vaadin.flow.shared.Registration;
import com.vaadin.flow.theme.lumo.Lumo;
import com.vaadin.flow.theme.lumo.LumoUtility;
import de.bushnaq.abdalla.kassandra.Context;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.report.gantt.GanttUtil;
import de.bushnaq.abdalla.kassandra.report.html.util.HtmlUtil;
import de.bushnaq.abdalla.kassandra.rest.api.*;
import de.bushnaq.abdalla.kassandra.rest.dto.gantt.GanttBurndownChartDto;
import de.bushnaq.abdalla.kassandra.ai.insights.SentenceWriter;
import de.bushnaq.abdalla.kassandra.service.GanttBurndownChartService;
import de.bushnaq.abdalla.kassandra.service.GanttBurndownExcelExportService;
import de.bushnaq.abdalla.kassandra.service.SprintExportService;
import de.bushnaq.abdalla.kassandra.service.insights.QualityBoardUtil;
import de.bushnaq.abdalla.kassandra.service.insights.SprintKeyNumbers;
import de.bushnaq.abdalla.kassandra.service.insights.SprintResult;
import de.bushnaq.abdalla.kassandra.service.insights.SprintSentence;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.ChartScript;
import de.bushnaq.abdalla.kassandra.ui.component.CloseSprintDialogOpener;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.SentencePanel;
import de.bushnaq.abdalla.kassandra.ui.component.SmartHeader;
import de.bushnaq.abdalla.kassandra.ui.component.TaskDialogOpener;
import de.bushnaq.abdalla.kassandra.ui.component.ThemeChangedEvent;
import de.bushnaq.abdalla.kassandra.ui.component.UserSessionState;
import de.bushnaq.abdalla.util.GanttErrorHandler;
import jakarta.annotation.security.PermitAll;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * First tab of the sprint page. It shows how the sprint is doing: four numbers, the chart and the open tasks. All other
 * numbers and the exports are in a part that is closed at first.
 */
@Route(value = "sprint-overview", layout = MainLayout.class)
@RouteAlias(value = "quality-board", layout = MainLayout.class) // the address of this page in old links
@PageTitle("Sprint")
@PermitAll // When security is enabled, allow all authenticated users
@Slf4j
public class SprintOverview extends Main implements AfterNavigationObserver {
    /**
     * Identifier of the part with all numbers and the exports.
     */
    public static final String                          ALL_NUMBERS_ID                      = "sprint-overview-all-numbers";
    /**
     * Identifier of the button that closes the sprint.
     */
    public static final String                          CLOSE_SPRINT_BUTTON_ID              = "sprint-overview-close-sprint";
    /**
     * Identifier of the four numbers of a closed sprint.
     */
    public static final String                          CLOSED_NUMBERS_ID                   = "closed-sprint-numbers";
    /**
     * Identifier of the comparison of the estimates with the worked hours.
     */
    public static final String                          ESTIMATES_ID                        = "sprint-overview-estimates";
    /**
     * Identifier of the JSON export button.
     */
    public static final String                          EXPORT_JSON_BUTTON_ID               = "sprint-overview-export-json";
    /**
     * Identifier of the Excel export button.
     */
    public static final String                          EXPORT_XLSX_BUTTON_ID               = "sprint-overview-export-xlsx";
    /**
     * Identifier of the XML export button.
     */
    public static final String                          EXPORT_XML_BUTTON_ID                = "sprint-overview-export-xml";
    public static final String                          GANTT_BURNDOWN_CONTAINER_ID         = "sprint-overview-gantt-burndown-container";
    /**
     * Identifier of the page help button.
     */
    public static final String                          HELP_BUTTON_ID                      = "sprint-overview-help-button";
    /**
     * Identifier of the four important numbers.
     */
    public static final String                          KEY_NUMBERS_ID                      = "sprint-overview-key-numbers";
    /**
     * Identifier of the table with the tasks that were moved when the sprint was closed.
     */
    public static final String                          MOVED_TASKS_ID                      = "sprint-overview-moved-tasks";
    /**
     * Identifier of the button that opens a closed sprint again.
     */
    public static final String                          REOPEN_SPRINT_BUTTON_ID             = "sprint-overview-reopen-sprint";
    public static final String                          MENU_ITEM_ID                        = MainLayout.ID_TAB_BASE + "sprint-overview";
    /**
     * Identifier of the control that opens the Gantt and burndown chart in a separate browser tab.
     */
    public static final String                          OPEN_GANTT_BURNDOWN_CHART_BUTTON_ID = "open-gantt-burndown-chart-button";
    /**
     * Identifier of the table with the open tasks.
     */
    public static final String                          OPEN_TASKS_ID                       = "sprint-overview-open-tasks";
    /**
     * Prefix of the identifiers of the open tasks, followed by the key of the task.
     */
    public static final String                          OPEN_TASK_ID_PREFIX                 = "sprint-overview-open-task-";
    private static final DateTimeFormatter              TASK_DAY                            = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
    private final       Button                          closeButton                         = new Button("Close sprint");
    @Autowired
    private             CloseSprintDialogOpener         closeSprintDialogOpener;
    @Autowired
    protected           Context                         context;
    private final       GanttErrorHandler               eh                                  = new GanttErrorHandler();
    private final       FeatureApi                      featureApi;
    private             Div                             ganttBurndownChartContainer;
    @Autowired
    private             GanttBurndownChartService       ganttBurndownChartService;
    @Autowired
    private             GanttBurndownExcelExportService ganttBurndownExcelExportService;
    private final       SmartHeader                     header;
    @Autowired
    private             SentenceWriter                  sentenceWriter;
    private final       HtmlUtil                        htmlUtil                            = new HtmlUtil();
    private final       JsonMapper                      jsonMapper;
    private final       LocalDateTime                   now;
    private final       VerticalLayout                  pageContent;
    private final       ProductApi                      productApi;
    private final       Button                          reopenButton                        = new Button("Open again", VaadinIcon.ARROW_BACKWARD.create());
    private             Sprint                          sprint;
    private final       SprintApi                       sprintApi;
    /**
     * First and last day of the sprint, next to its name.
     */
    private final       Span                            sprintDates                         = new Span();
    @Autowired
    private             SprintExportService             sprintExportService;
    private             UUID                            sprintId;
    private final       TaskApi                         taskApi;
    @Autowired
    private             TaskDialogOpener                taskDialogOpener;
    /**
     * Registration for the {@link ThemeChangedEvent} listener; removed in {@link #onDetach}.
     */
    private             Registration                    themeChangedRegistration;
    private final       UserApi                         userApi;
    @Autowired
    private             UserSessionState                userSessionState;
    private final       VersionApi                      versionApi;
    private final       WorklogApi                      worklogApi;

    public SprintOverview(WorklogApi worklogApi, TaskApi taskApi, SprintApi sprintApi, ProductApi productApi,
                          VersionApi versionApi, FeatureApi featureApi, UserApi userApi, JsonMapper jsonMapper) {
        this.worklogApi = worklogApi;
        this.taskApi    = taskApi;
        this.sprintApi  = sprintApi;
        this.productApi = productApi;
        this.versionApi = versionApi;
        this.featureApi = featureApi;
        this.userApi    = userApi;
        this.jsonMapper = jsonMapper;
        this.now        = ParameterOptions.getLocalNow();

        setSizeFull();
        addClassNames("sprint-overview", LumoUtility.BoxSizing.BORDER, LumoUtility.Display.FLEX, LumoUtility.FlexDirection.COLUMN);

        header = new SmartHeader("Sprint", null, null);
        header.setId("page-header");
        sprintDates.addClassName("sprint-overview-dates");
        header.setSummary(sprintDates);
        closeButton.setId(CLOSE_SPRINT_BUTTON_ID);
        closeButton.addThemeVariants(ButtonVariant.LUMO_SMALL);
        closeButton.addClickListener(event -> closeSprintDialogOpener.open(sprintId, this::openThisSprint));
        reopenButton.setId(REOPEN_SPRINT_BUTTON_ID);
        reopenButton.addThemeVariants(ButtonVariant.LUMO_SMALL);
        reopenButton.addClickListener(event -> closeSprintDialogOpener.confirmReopen(sprint, this::openThisSprint));
        header.addActions(closeButton, reopenButton);
        HelpDrawer helpDrawer = new HelpDrawer("Sprint Overview", "help/sprint-overview.md", true);
        header.setHelpButton(helpDrawer.createToggleButton(HELP_BUTTON_ID));

        pageContent = new VerticalLayout();
        pageContent.setId("page-content");
        pageContent.setPadding(false);
        pageContent.setSpacing(false);
        pageContent.setWidthFull();
        pageContent.getStyle().set("min-height", "0");
        pageContent.add(header);

        Scroller pageScroller = new Scroller(pageContent);
        pageScroller.setId("page-scroller");
        pageScroller.setScrollDirection(Scroller.ScrollDirection.VERTICAL);
        pageScroller.setSizeFull();
        pageScroller.getStyle().set("min-height", "0");
        add(pageScroller, helpDrawer);
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        sprintId = event.getLocation().getQueryParameters().getSingleParameter("sprint").map(UUID::fromString)
                .orElseGet(this::findSprint);
        userSessionState.setLastSelectedSprintId(sprintId);
        loadData();
        updateMainLayout();
        createContent();
        if (sprintId != null) {
            // A reload shows the same sprint again
            event.getLocationChangeEvent().getUI().getPage().getHistory().replaceState(null, "sprint-overview?sprint=" + sprintId);
        }
    }

    /**
     * Without a sprint in the address, the page shows the last one the user has seen, or else a running one.
     */
    private UUID findSprint() {
        List<Sprint> sprints = sprintApi.getAll().stream()
                .filter(candidate -> !DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME.equals(candidate.getName())).toList();
        UUID last = userSessionState.getLastSelectedSprintId();
        return sprints.stream()
                .min(Comparator.comparing((Sprint candidate) -> !candidate.getId().equals(last))
                        .thenComparing(candidate -> candidate.getStatus() != Status.STARTED)
                        .thenComparing(Sprint::getStart, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(Sprint::getId).orElse(null);
    }

    private void createContent() {
        // The menu opens another sprint in the same page
        pageContent.getChildren().filter(component -> component != header).toList().forEach(pageContent::remove);
        sprintDates.setText("");
        closeButton.setVisible(sprint != null && sprint.getStatus() == Status.STARTED);
        reopenButton.setVisible(sprint != null && sprint.isClosed());
        if (sprint == null || sprint.getStart() == null || sprint.getEnd() == null) {
            createEmptyContent();
            return;
        }
        if (sprint.isClosed()) {
            createClosedContent();
            return;
        }
        sprintDates.setText(SprintKeyNumbers.formatDay(sprint.getStart(), now) + " to " + SprintKeyNumbers.formatDay(sprint.getEnd(), now));
        // The strong color suggests to close the sprint when nothing is left to do
        closeButton.setThemeVariant(ButtonVariant.LUMO_PRIMARY, findOpenTasks().isEmpty() && sprint.getWorked() != null && sprint.getWorked().isPositive());
        SprintSentence.of(sprint, now).ifPresent(sentence -> pageContent.add(new SentencePanel(sentence, sprint.getName(),
                sprint.getUserMap().values().stream().map(User::getName).toList(), sentenceWriter)));
        createKeyNumbers();
        createGanttBurndownChart();
        createOpenTasks();
        createAllNumbers();
        refreshCharts();
    }

    private void createAllNumbers() {
        Details details = new Details("All numbers and export", createSprintDetailsLayout(), createDownloadToolbar());
        details.setId(ALL_NUMBERS_ID);
        pageContent.add(details);
    }

    /**
     * A closed sprint shows its result.
     */
    private void createClosedContent() {
        SprintResult        result = SprintResult.of(sprint);
        Map<Task, NewPlace> places = findNewPlaces(result.open());
        sprintDates.setText(SprintKeyNumbers.formatDay(sprint.getStart(), now) + " to "
                + SprintKeyNumbers.formatDay(result.ended() == null ? sprint.getEnd() : result.ended(), now) + ", closed");
        if (sprint.getClosingResult() != null && sprint.getClosedAt() != null) {
            pageContent.add(new SentencePanel(sprint.getClosingResult(), "Written when the sprint was closed, on "
                    + SprintKeyNumbers.formatDay(sprint.getClosedAt(), now) + "."));
        } else {
            // Closed by an old version, or by an import
            pageContent.add(new SentencePanel(result.describe(sprint.getName()), "Kassandra calculated this from the plan and the logged work."));
        }
        createNumbers(CLOSED_NUMBERS_ID, result.numbers(sprint, describePlaces(places), now));
        createEstimates(result);
        createMovedTasks(places);
        createGanttBurndownChart();
        createAllNumbers();
        refreshCharts();
    }

    /** Where a moved task is now. */
    private record NewPlace(Task task, Sprint sprint) {
    }

    /**
     * A moved task can move again later, so its place is looked up. A deleted task has none.
     */
    private Map<Task, NewPlace> findNewPlaces(List<Task> moved) {
        Map<Task, NewPlace> places  = new LinkedHashMap<>();
        Map<UUID, Sprint>   sprints = new HashMap<>();
        for (Task task : moved) {
            NewPlace place = null;
            try {
                Task next = taskApi.getById(task.getMovedTo());
                if (next != null) {
                    place = new NewPlace(next, sprints.computeIfAbsent(next.getSprintId(), sprintApi::getById));
                }
            } catch (Exception e) {
                log.info("Task {} was moved, but it cannot be read any more", task.getKey(), e);
            }
            places.put(task, place);
        }
        return places;
    }

    /** For example "T-19 and T-22 are now in Zurich". */
    private static String describePlaces(Map<Task, NewPlace> places) {
        List<String> names = places.values().stream().filter(Objects::nonNull).map(place -> place.sprint().getName()).distinct().toList();
        if (names.isEmpty()) {
            return "";
        }
        String subject = switch (places.size()) {
            case 1 -> places.keySet().iterator().next().getKey() + " is";
            case 2 -> String.join(" and ", places.keySet().stream().map(Task::getKey).toList()) + " are";
            default -> "They are";
        };
        return subject + " now in " + (names.size() == 1 ? names.getFirst() : names.size() + " sprints");
    }

    /**
     * Compares the estimates of each story with the worked hours.
     */
    private void createEstimates(SprintResult result) {
        if (result.stories().isEmpty()) {
            return;
        }
        H3   title   = new H3("How good were the estimates?");
        Span planned = new Span("Planned, minimum to maximum");
        planned.addClassName("sprint-estimates-planned-legend");
        Span worked = new Span("Worked");
        worked.addClassName("sprint-estimates-worked-legend");
        Div legend = new Div(planned, worked);
        legend.addClassName("sprint-estimates-legend");
        Div head = new Div(title, legend);
        head.addClassName("sprint-estimates-head");
        Div rows = new Div(head);
        rows.setId(ESTIMATES_ID);
        rows.addClassName("sprint-estimates");
        double longest = result.stories().stream().mapToLong(story -> Math.max(story.worked().toSeconds(), story.maximum().toSeconds())).max().orElse(1);
        for (SprintResult.StoryResult story : result.stories()) {
            Div plan = new Div();
            plan.addClassName("sprint-estimates-planned");
            plan.getStyle().set("left", toPercent(story.minimum(), longest)).set("width", toPercent(story.maximum().minus(story.minimum()), longest));
            Div work = new Div();
            work.addClassName("sprint-estimates-worked");
            work.setWidth(toPercent(story.worked(), longest));
            Div bar = new Div(plan, work);
            bar.addClassName("sprint-estimates-bar");
            bar.getElement().setAttribute("aria-hidden", "true"); // the text has the same numbers
            Span name = new Span(story.name());
            name.addClassName("sprint-estimates-name");
            Span hours = new Span(SprintKeyNumbers.formatHours(story.worked()));
            hours.addClassName("sprint-estimates-hours");
            Div row = new Div(name, bar, new Div(hours, new Span(" worked, " + story.plan())));
            row.addClassName("sprint-estimates-row");
            if (story.isOver()) {
                row.addClassName("sprint-estimates-over");
            }
            rows.add(row);
        }
        pageContent.add(rows);
    }

    private static String toPercent(java.time.Duration part, double longest) {
        return String.format(Locale.ROOT, "%.2f%%", longest == 0 ? 0 : 100 * part.toSeconds() / longest);
    }

    private void createMovedTasks(Map<Task, NewPlace> places) {
        if (places.isEmpty()) {
            return;
        }
        H3 title = new H3("Moved tasks (" + places.size() + ")");
        title.addClassName("sprint-overview-title");
        Grid<Task> grid = createTaskTable(MOVED_TASKS_ID, List.copyOf(places.keySet()));
        grid.addColumn(Task::getKey).setHeader("Key").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(task -> places.get(task) == null ? new Span(task.getName()) : createTaskLink(places.get(task).task()))
                .setHeader("Task").setFlexGrow(3).setWidth("200px");
        grid.addColumn(task -> {
            NewPlace place = places.get(task);
            return place == null ? "Deleted" : place.sprint().getName() + (place.task().getKey().equals(task.getKey()) ? "" : ", as " + place.task().getKey());
        }).setHeader("Now in").setFlexGrow(1).setWidth("170px");
        grid.addColumn(task -> SprintKeyNumbers.formatHours(task.getTimeSpent())).setHeader("Worked here").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(task -> SprintKeyNumbers.formatHours(task.getRemainingEstimate())).setHeader("Moved").setAutoWidth(true).setFlexGrow(0);
        pageContent.add(title, grid);
    }

    /**
     * Loads the sprint again, with its new status in the menu and in the history.
     */
    private void openThisSprint() {
        getUI().ifPresent(ui -> ui.navigate(SprintOverview.class, QueryParameters.of("sprint", sprintId.toString())));
    }

    private void createEmptyContent() {
        Div message = new Div();
        message.addClassName("sprint-overview-empty");
        if (sprint == null) {
            message.add(new Paragraph("There is no sprint to show."), new RouterLink("Go to all sprints", AllSprints.class));
        } else {
            RouterLink plan = new RouterLink("Plan the sprint", Backlog.class);
            plan.setQueryParameters(QueryParameters.of("sprint", sprintId.toString()));
            message.add(new Paragraph("This sprint has no dates yet. They come from its tasks."), plan);
        }
        pageContent.add(message);
    }

    private void createKeyNumbers() {
        createNumbers(KEY_NUMBERS_ID, SprintKeyNumbers.of(sprint, now));
    }

    private void createNumbers(String id, List<SprintKeyNumbers.KeyNumber> keyNumbers) {
        Div numbers = new Div();
        numbers.setId(id);
        numbers.addClassName("sprint-overview-numbers");
        for (SprintKeyNumbers.KeyNumber number : keyNumbers) {
            Div value = new Div(number.value());
            value.addClassName("sprint-overview-value");
            if (number.late()) {
                value.addClassName("sprint-overview-late");
            }
            Div note = new Div(number.note());
            note.addClassName("sprint-overview-note");
            Div label = new Div(number.label());
            label.addClassName("sprint-overview-label");
            numbers.add(new Div(label, value, note));
        }
        pageContent.add(numbers);
    }

    private List<Task> findOpenTasks() {
        return sprint.getTasks().stream()
                .filter(task -> task.isTask() && task.isImpactOnCost() && task.getTaskStatus() != TaskStatus.DONE)
                .sorted(Comparator.comparing(Task::getStart, Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(Task::getOrderId))
                .toList();
    }

    private static Grid<Task> createTaskTable(String id, List<Task> tasks) {
        Grid<Task> grid = new Grid<>();
        grid.setId(id);
        grid.addClassName("sprint-overview-tasks");
        grid.addThemeVariants(GridVariant.LUMO_NO_BORDER);
        grid.setSelectionMode(Grid.SelectionMode.NONE);
        grid.setAllRowsVisible(true);
        grid.setItems(tasks);
        return grid;
    }

    private void createOpenTasks() {
        List<Task> tasks = findOpenTasks();
        H3 title = new H3(tasks.isEmpty() ? "No open tasks" : "Open tasks (" + tasks.size() + ")");
        title.addClassName("sprint-overview-title");
        pageContent.add(title);
        if (tasks.isEmpty()) {
            return;
        }
        Grid<Task> grid = createTaskTable(OPEN_TASKS_ID, tasks);
        grid.addColumn(Task::getKey).setHeader("Key").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(this::createTaskLink).setHeader("Open task").setFlexGrow(3).setWidth("200px");
        grid.addColumn(task -> task.getResourceId() == null ? "" : task.getAssignedUser().getName()).setHeader("Person").setFlexGrow(1).setWidth("140px");
        grid.addColumn(this::formatPlan).setHeader("Planned").setFlexGrow(1).setWidth("170px");
        grid.addColumn(task -> SprintKeyNumbers.formatHours(task.getRemainingEstimate())).setHeader("Left").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(task -> Math.round(100 * task.getProgress().floatValue()) + "%").setHeader("Done").setAutoWidth(true).setFlexGrow(0);
        pageContent.add(grid);
    }

    private Button createTaskLink(Task task) {
        Button link = new Button(task.getName(), event -> taskDialogOpener.open(task.getSprintId(), task.getId()));
        link.setId(OPEN_TASK_ID_PREFIX + task.getKey());
        link.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        return link;
    }

    private String formatPlan(Task task) {
        return task.getStart() == null || task.getFinish() == null ? ""
                : TASK_DAY.format(task.getStart()) + " to " + TASK_DAY.format(task.getFinish());
    }

    /**
     * Builds the buttons for the exports. A file is created when the user asks for it.
     */
    private HorizontalLayout createDownloadToolbar() {
        Sprint exported = sprint;
        return new HorizontalLayout(
                createDownload(EXPORT_JSON_BUTTON_ID, "JSON", "Download sprint data as JSON", ".json", "application/json",
                        () -> sprintExportService.exportToJson(exported)),
                createDownload(EXPORT_XML_BUTTON_ID, "XML", "Download sprint data as Microsoft Project XML (MSPDI)", ".xml", "application/xml",
                        () -> sprintExportService.exportToMspdiXml(exported)),
                createDownload(EXPORT_XLSX_BUTTON_ID, "XLSX", "Download burndown values as an Excel workbook", "-burndown.xlsx",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        () -> ganttBurndownExcelExportService.export(ganttBurndownChartService.build(exported, now, isDark()))));
    }

    private Anchor createDownload(String id, String text, String title, String fileEnd, String contentType, Callable<byte[]> export) {
        String name = sprint.getName();
        Anchor anchor = new Anchor(DownloadHandler.fromInputStream(event -> {
            try {
                byte[] data = export.call();
                return new DownloadResponse(new ByteArrayInputStream(data), name + fileEnd, contentType, data.length);
            } catch (Exception e) {
                log.error("Error generating {} export for sprint {}", text, name, e);
                return DownloadResponse.error(500, "Failed to generate " + text + " export", e);
            }
        }), "");
        anchor.getElement().setAttribute("download", true);
        Button button = new Button(text, new Icon(VaadinIcon.DOWNLOAD));
        button.setId(id);
        button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        button.getElement().setAttribute("title", title);
        anchor.add(button);
        return anchor;
    }

    private Div createFieldDisplay(String label, String value, String status) {
        Div container = new Div();
        container.getStyle()
                .set("display", "flex")
                .set("flex-direction", "column")
                .set("padding", "var(--lumo-space-s)")
                .set("background", "var(--lumo-base-color)");

        // Create a wrapper div for the value part that doesn't stretch
        Div valueWrapper = new Div();
        valueWrapper.getStyle()
                .set("display", "flex") // Use flex to allow inner content to determine size
                .set("width", "auto");  // Don't stretch to full width

        // Value part (top)
        Span valueSpan = new Span(value);
        if (label != null) {
            try {
                valueSpan.setTitle(htmlUtil.getHtmlTipSnippet(label));
            } catch (Exception e) {
                log.warn(e.getMessage(), e);
            }
        }
        // Apply status-based styling if status is provided
        if (status != null) {
            valueSpan.setClassName("cell-text " + status.toLowerCase()); // Add a class for potential CSS styling
        } else {
            valueSpan.setClassName("cell-text");
        }
        valueWrapper.add(valueSpan);
        // Name part with HTML support for special characters
        Span nameSpan = new Span();
        nameSpan.getElement().setProperty("innerHTML", label);
        nameSpan.setClassName("cell-name");
        container.add(valueWrapper, nameSpan);
        return container;
    }

    // Overload for backward compatibility
    private Div createFieldDisplay(String label, String value) {
        return createFieldDisplay(label, value, null);
    }

    private void createGanttBurndownChart() {
        Button openGanttBurndownChartButton = new Button("Open chart in new window", VaadinIcon.EXTERNAL_LINK.create());
        openGanttBurndownChartButton.setId(OPEN_GANTT_BURNDOWN_CHART_BUTTON_ID);
        openGanttBurndownChartButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        openGanttBurndownChartButton.setTooltipText("Open the Gantt and burndown chart in a separate browser window");
        openGanttBurndownChartButton.getElement().executeJs(
                "this.addEventListener('click', () => window.detachKassandraChart($0));",
                GANTT_BURNDOWN_CONTAINER_ID);
        HorizontalLayout chartActionLayout = new HorizontalLayout(openGanttBurndownChartButton);
        chartActionLayout.setPadding(false);
        chartActionLayout.setSpacing(false);
        chartActionLayout.setWidthFull();
        chartActionLayout.setJustifyContentMode(FlexComponent.JustifyContentMode.START);
        pageContent.add(chartActionLayout);

        ganttBurndownChartContainer = new Div();
        ganttBurndownChartContainer.setId(GANTT_BURNDOWN_CONTAINER_ID);
        ganttBurndownChartContainer.getStyle()
                .set("width", "100%")
                .set("overflow-x", "hidden")
                .set("height", "100%")
                .set("margin-top", "var(--lumo-space-xs)");
        pageContent.add(ganttBurndownChartContainer);
    }

    private Div createSprintDetailsLayout() {
        QualityBoardUtil.SprintDetails details = QualityBoardUtil.calculateSprintDetails(sprint, now);

        // Create a container with CSS Grid layout
        Div gridContainer = new Div();
        gridContainer.getStyle()
                .set("display", "grid")
                .set("grid-template-columns", "repeat(4, 1fr) repeat(2, 1fr)")  // 4 columns left, 2 right
                .set("grid-template-rows", "auto auto auto auto")  // 4 rows
                .set("gap", "var(--lumo-space-m)")  // spacing between cells
                .set("width", "100%")
                .set("height", "auto");

        // First row
        gridContainer.add(createFieldDisplay("Sprint Name", details.sprintName()));//column 1
        gridContainer.add(createFieldDisplay("Sprint Start Date", details.sprintStartDate()));//column 2
        gridContainer.add(createFieldDisplay("Total Work Days", details.totalWorkDays()));//column 3
        gridContainer.add(createFieldDisplay("Remaining Work Days", details.remainingWorkDays()));//column 4
        gridContainer.add(createFieldDisplay("Current Effort Delay", details.currentEffortDelay(), details.status()));//column 6
        gridContainer.add(createFieldDisplay("&Sigma; Effort Spent", details.effortSpent()));//column 7

        // Second row
        gridContainer.add(createFieldDisplay("Feature", details.featureName()));//column 1
        gridContainer.add(createFieldDisplay("Sprint End Date", details.sprintEndDate()));//column 2
        gridContainer.add(createFieldDisplay("Expected Progress", details.expectedProgress()));//column 3
        gridContainer.add(createFieldDisplay("Progress", details.progress(), details.status()));//column 4
        gridContainer.add(createFieldDisplay("Current Schedule Delay", details.currentScheduleDelay(), details.scheduleStatus()));//column 6
        gridContainer.add(createFieldDisplay("&Sigma; Effort Estimate", details.effortEstimate()));//column 7


        // Third row
        gridContainer.add(createFieldDisplay("Version", details.versionName()));//column 1
        gridContainer.add(createFieldDisplay(details.releaseDateLabel(), details.releaseDate(), details.releaseDateStatus()));//column 2
        gridContainer.add(createFieldDisplay("Optimal Efficiency", details.optimalEfficiency()));//column 3
        gridContainer.add(createFieldDisplay("Efficiency", details.efficiency(), details.releaseDateStatus()));//column 4
        gridContainer.add(createFieldDisplay("Extrapolated Schedule Delay", details.extrapolatedScheduleDelay(), details.extrapolatedStatus()));//column 6
        gridContainer.add(createFieldDisplay("&Sigma; Remaining Effort Estimate", details.remainingEffortEstimate()));//column 7

        // Fourth row, below the delays
        Div bufferUsed = createFieldDisplay("Buffer Used", details.bufferUsed(), details.bufferStatus());
        bufferUsed.getStyle().set("grid-column", "5");
        gridContainer.add(bufferUsed);
        return gridContainer;
    }

    /**
     * Builds the combined Gantt/burndown DTO server-side and pushes it to the browser so
     * {@code gantt-burndown-bundle.js} can render the interactive client-side chart.
     */
    private void generateGanttBurndownChart() {
        getUI().ifPresent(ui -> {
            try {
                GanttBurndownChartDto dto  = ganttBurndownChartService.build(sprint, now, isDark());
                String                json = jsonMapper.writeValueAsString(dto);
                log.info("BurnDown Chart data size = {}", json.length());
                ganttBurndownChartContainer.removeAll();
                ui.getPage().executeJs(
                        ChartScript.draw("burndown/gantt-burndown-bundle.js", "window.mountGanttBurndownChart($0, JSON.parse($1), $2)"),
                        GANTT_BURNDOWN_CONTAINER_ID, json, sprint.getName() + " - Gantt and burndown chart"
                );
                log.debug("Gantt burndown chart DTO pushed to client for sprint '{}'", sprint.getName());
            } catch (Exception e) {
                log.error("Failed to build Gantt burndown chart data for sprint '{}'", sprint.getName(), e);
                ganttBurndownChartContainer.removeAll();
                ganttBurndownChartContainer.add(new Paragraph("Error generating gantt burndown chart: " + e.getMessage()));
                ui.getPage().executeJs("window.clearKassandraChart && window.clearKassandraChart();");
            }
        });
    }

    private boolean isDark() {
        return getUI().map(ui -> ui.getElement().getThemeList().contains(Lumo.DARK)).orElse(false);
    }

    /**
     * Runs a request to the server in another thread, with the rights of the current user.
     */
    private static <T> CompletableFuture<T> loadAsync(Supplier<T> request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return CompletableFuture.supplyAsync(() -> {
            SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
            securityContext.setAuthentication(authentication);
            SecurityContextHolder.setContext(securityContext);
            try {
                return request.get();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }

    private void loadData() {
        sprint = null;
        if (sprintId == null) {
            return;
        }
        CompletableFuture<Sprint>        sprintFuture   = loadAsync(() -> sprintApi.getById(sprintId));
        CompletableFuture<List<User>>    usersFuture    = loadAsync(() -> userApi.getAll(sprintId));
        CompletableFuture<List<Task>>    tasksFuture    = loadAsync(() -> taskApi.getAll(sprintId));
        CompletableFuture<List<Worklog>> worklogsFuture = loadAsync(() -> worklogApi.getAll(sprintId));
        try {
            Sprint        loaded   = sprintFuture.join();
            LocalDateTime savedEnd = loaded.getEnd();
            loaded.initialize();
            Feature feature = featureApi.getById(loaded.getFeatureId());
            Version version = versionApi.getById(feature.getVersionId());
            version.setProduct(productApi.getById(version.getProductId()));
            feature.setVersion(version);
            loaded.setFeature(feature);
            loaded.initUserMap(usersFuture.join());
            loaded.initTaskMap(tasksFuture.join(), worklogsFuture.join());
            if (loaded.getStart() != null) {
                loaded.recalculate(now);
            }
            new GanttUtil().levelResources(eh, loaded, "", now, false);
            if (loaded.getClosedAt() != null && savedEnd != null) {
                // The plan at the end of the sprint counts, not today's calendar
                loaded.setEnd(savedEnd);
            }
            sprint = loaded;
        } catch (Exception e) {
            // For example a link to a deleted sprint, or to one the user must not see
            log.error("Error loading sprint {}", sprintId, e);
        }
    }

    /**
     * Subscribes to {@link ThemeChangedEvent} so the Gantt and burndown charts are re-generated
     * in the new theme whenever the user toggles the theme.
     *
     * @param attachEvent the attach event
     */
    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        themeChangedRegistration = ComponentUtil.addListener(attachEvent.getUI(), ThemeChangedEvent.class, e -> {
            if (ganttBurndownChartContainer != null) {
                refreshCharts();
            }
        });
    }

    /**
     * Removes the {@link ThemeChangedEvent} subscription to prevent memory leaks.
     *
     * @param detachEvent the detach event
     */
    @Override
    protected void onDetach(DetachEvent detachEvent) {
        detachEvent.getUI().getPage().executeJs(
                "window.releaseKassandraChart && window.releaseKassandraChart($0);",
                GANTT_BURNDOWN_CONTAINER_ID);
        if (themeChangedRegistration != null) {
            themeChangedRegistration.remove();
            themeChangedRegistration = null;
        }
        super.onDetach(detachEvent);
    }

    /**
     * Draws the chart with the current theme.
     */
    private void refreshCharts() {
        context.syncTheme();
        generateGanttBurndownChart();
    }

    /**
     * Shows the sprint in the title, the path, the menu, the undo history and the context of the agent.
     */
    private void updateMainLayout() {
        MainLayout mainLayout = MainLayout.findParent(this).map(MainLayout.class::cast).orElse(null);
        if (sprint == null) {
            if (mainLayout != null) {
                mainLayout.setCurrentSprint(null);
                mainLayout.setViewContext("The user is viewing the overview of a sprint with no sprint selected.");
            }
            return;
        }
        header.setTitle(sprint.getName());
        if (mainLayout == null) {
            return;
        }
        Feature feature = sprint.getFeature();
        Version version = feature.getVersion();
        Product product = version.getProduct();
        mainLayout.setCurrentSprint(sprint.getId());
        mainLayout.setActiveProductId(product.getId());
        mainLayout.showSprintPath(product, version, feature, sprint, "Overview", SprintOverview.class, Map.of("sprint", sprint.getId().toString()));
        mainLayout.setViewContext("The user is viewing the overview of sprint '" + sprint.getName() + "' (sprintId=" + sprint.getId()
                + ") of feature '" + feature.getName() + "' (featureId=" + feature.getId() + ") of version '" + version.getName()
                + "' (versionId=" + version.getId() + ") of product '" + product.getName() + "' (productId=" + product.getId() + ").");
    }
}
