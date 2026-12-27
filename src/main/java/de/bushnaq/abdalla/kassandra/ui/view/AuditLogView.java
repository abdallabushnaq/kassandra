/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *   Unless required by applicable law or agreed to in writing, software
 *   distributed under the License is distributed on an "AS IS" BASIS,
 *   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *   See the License for the specific language governing permissions and
 *   limitations under the License.
 *
 */
package de.bushnaq.abdalla.kassandra.ui.view;

import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import de.bushnaq.abdalla.kassandra.dto.AuditEvent;
import de.bushnaq.abdalla.kassandra.dto.AuditPage;
import de.bushnaq.abdalla.kassandra.rest.api.AuditLogApi;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.SmartHeader;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.PageNavigation;
import jakarta.annotation.security.RolesAllowed;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Read-only administrator audit history with database-backed filtering and pagination.
 */
@Route(value = AuditLogView.ROUTE, layout = MainLayout.class)
@PageTitle("Audit")
@RolesAllowed("ADMIN")
public class AuditLogView extends Main {
    /** Identifier of the page help button. */
    public static final String HELP_BUTTON_ID = "audit-help-button";
    /**
     * Identifier of the audit page title.
     */
    public static final  String PAGE_TITLE_ID      = "audit-page-title";
    /**
     * Identifier of the actor filter.
     */
    public static final  String USER_FILTER_ID     = "audit-user-filter";
    /**
     * Identifier of the inclusive start-time filter.
     */
    public static final  String FROM_FILTER_ID     = "audit-from-filter";
    /**
     * Identifier of the exclusive end-time filter.
     */
    public static final  String TO_FILTER_ID       = "audit-to-filter";
    /**
     * Identifier of the audit grid.
     */
    public static final  String GRID_ID            = "audit-grid";
    /** Identifier of the page numbers below the list. */
    public static final  String NAVIGATION_ID      = "audit-navigation";
    /**
     * Identifier of the audit search field.
     */
    public static final  String SEARCH_FIELD_ID    = "audit-search-field";
    /**
     * Identifier of the action filter.
     */
    public static final  String ACTION_FILTER_ID   = "audit-action-filter";
    /**
     * Prefix for an event label, followed by its revision and entity ID.
     */
    public static final  String EVENT_ID_PREFIX    = "audit-event-";
    /**
     * Prefix for expanded event details, followed by its revision and entity ID.
     */
    public static final  String DETAILS_ID_PREFIX  = "audit-details-";
    /**
     * Route for administrator audit history.
     */
    public static final  String ROUTE              = "audit";
    private static final int    PAGE_SIZE          = 50;

    private static final String ALL                = "All actions";

    private final Select<String>   action     = new Select<>();
    private final AuditLogApi      auditLogApi;
    private final Span             count      = new Span();
    private final DateTimePicker   from       = new DateTimePicker();
    private final Grid<AuditEvent> grid       = new Grid<>(AuditEvent.class, false);
    private final PageNavigation   navigation = new PageNavigation("Pages of the audit log", this::openPage);
    private       AuditEvent       openDetails;
    private       int              page;
    private       long             pageCount  = 1;
    private final TextField        search     = new TextField();
    private final DateTimePicker   to         = new DateTimePicker();
    private final TextField        user       = new TextField();

    /**
     * Creates the admin audit page.
     *
     * @param auditLogApi authenticated audit REST client
     */
    public AuditLogView(AuditLogApi auditLogApi) {
        this.auditLogApi = auditLogApi;
        addClassNames("list-page", "audit-page");
        HelpDrawer  helpDrawer = new HelpDrawer("Audit", "help/audit-log.md", true);
        SmartHeader header     = new SmartHeader("Audit", PAGE_TITLE_ID, null);
        header.setId("page-header");
        count.addClassName("personal-soft");
        header.setSummary(count);
        header.setHelpButton(helpDrawer.createToggleButton(HELP_BUTTON_ID));

        search.setId(SEARCH_FIELD_ID);
        search.setPlaceholder("Name, action or date");
        search.setAriaLabel("Search");
        search.setPrefixComponent(VaadinIcon.SEARCH.create());
        user.setId(USER_FILTER_ID);
        user.setPlaceholder("Who");
        user.setAriaLabel("User name or email");
        for (TextField field : List.of(search, user)) {
            field.setClearButtonVisible(true);
            field.setValueChangeMode(ValueChangeMode.LAZY);
            field.addValueChangeListener(event -> openPage(0));
        }
        action.setId(ACTION_FILTER_ID);
        action.setAriaLabel("Action");
        action.setItems(ALL, "CREATE", "UPDATE", "DELETE");
        action.setValue(ALL);
        action.addValueChangeListener(event -> openPage(0));
        from.setId(FROM_FILTER_ID);
        from.setDatePlaceholder("From");
        from.setAriaLabel("From");
        to.setId(TO_FILTER_ID);
        to.setDatePlaceholder("Before");
        to.setAriaLabel("Before");
        from.addValueChangeListener(event -> openPage(0));
        to.addValueChangeListener(event -> openPage(0));
        Div filters = new Div(search, user, action, from, to);
        filters.addClassName("audit-filters");

        navigation.setId(NAVIGATION_ID);
        initGrid();
        add(header, filters, grid, navigation, helpDrawer);
        refresh();
    }

    private void initGrid() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);
        grid.setId(GRID_ID);
        grid.addClassNames("audit-log-grid", "list-table");
        grid.addThemeVariants(GridVariant.LUMO_NO_BORDER, GridVariant.LUMO_NO_ROW_BORDERS);
        grid.setAllRowsVisible(true);
        grid.addColumn(event -> formatter.format(event.timestamp())).setHeader("When (UTC)").setWidth("170px").setFlexGrow(0);
        grid.addColumn(AuditEvent::actor).setHeader("Who").setWidth("180px").setTooltipGenerator(AuditEvent::actor).setPartNameGenerator(event -> "soft");
        grid.addColumn(AuditEvent::action).setHeader("Action").setWidth("100px").setFlexGrow(0);
        grid.addColumn(AuditEvent::entityType).setHeader("Type").setWidth("140px").setFlexGrow(0);
        grid.addComponentColumn(event -> {
            Span label = new Span(getLabel(event));
            label.setId(EVENT_ID_PREFIX + event.revision() + "-" + event.entityId());
            return label;
        }).setHeader("What").setWidth("200px").setFlexGrow(2).setTooltipGenerator(AuditLogView::getLabel);
        grid.addColumn(event -> event.replay() ? "Undo/redo" : "Change").setHeader("Origin").setWidth("110px").setFlexGrow(0);
        grid.setItemDetailsRenderer(new ComponentRenderer<>(AuditLogView::createDetails));
        grid.setDetailsVisibleOnClick(false);
        grid.addItemClickListener(event -> {
            AuditEvent selected = event.getItem();
            if (selected == null) {
                return; // the list was refreshed between the click and its arrival
            }
            if (openDetails != null) {
                grid.setDetailsVisible(openDetails, false);
            }
            boolean expand = "UPDATE".equals(selected.action()) && !selected.equals(openDetails);
            grid.setDetailsVisible(selected, expand);
            openDetails = expand ? selected : null;
            updateAgentContext();
        });
    }

    private static Div createDetails(AuditEvent event) {
        Div details = new Div();
        details.setId(DETAILS_ID_PREFIX + event.revision() + "-" + event.entityId());
        details.addClassName("audit-details");
        if (event.fieldChanges().isEmpty()) {
            details.add(new Div("No changed fields available."));
        }
        event.fieldChanges().forEach(change -> details.add(new Div(change)));
        return details;
    }

    private static String getLabel(AuditEvent event) {
        return event.label() == null ? event.entityId() : event.label();
    }

    private void openPage(int newPage) {
        page = newPage;
        refresh();
    }

    private void refresh() {
        if (from.getValue() != null && to.getValue() != null && !from.getValue().isBefore(to.getValue())) {
            Notification.show("The end of the timeframe must be after its start", 5000, Notification.Position.BOTTOM_END);
            return;
        }
        ZoneId zone = ZoneId.systemDefault();
        AuditPage result = auditLogApi.getPage(user.getValue(), ALL.equals(action.getValue()) ? null : action.getValue(),
                search.getValue(), from.getValue() == null ? null : from.getValue().atZone(zone).toInstant(),
                to.getValue() == null ? null : to.getValue().atZone(zone).toInstant(), page, PAGE_SIZE);
        if (openDetails != null) {
            grid.setDetailsVisible(openDetails, false);
        }
        openDetails = null;
        grid.setItems(result.items());
        pageCount = Math.max(1, (result.total() + PAGE_SIZE - 1) / PAGE_SIZE);
        navigation.show(page, Math.toIntExact(pageCount));
        count.setText(result.total() == 1 ? "One change" : String.format(Locale.US, "%,d changes", result.total()));
        updateAgentContext();
    }

    private void updateAgentContext() {
        StringBuilder context = new StringBuilder("The user is viewing the audit log");
        if (user.getValue() != null && !user.getValue().isBlank()) {
            context.append(" filtered by user '").append(user.getValue()).append('\'');
        }
        if (action.getValue() != null && !ALL.equals(action.getValue())) {
            context.append(" and action '").append(action.getValue()).append('\'');
        }
        if (search.getValue() != null && !search.getValue().isBlank()) {
            context.append(" and search text '").append(search.getValue()).append('\'');
        }
        if (from.getValue() != null || to.getValue() != null) {
            context.append(" within ").append(from.getValue() == null ? "the beginning of history" : "'" + from.getValue() + "'")
                    .append(" to ").append(to.getValue() == null ? "the present" : "'" + to.getValue() + "' (exclusive)");
        }
        context.append(". The visible page is ").append(page + 1).append(" of ").append(pageCount).append('.');
        if (openDetails != null) {
            context.append(" Expanded details are visible for revision ").append(openDetails.revision()).append(".");
        }
        String viewContext = context.toString();
        MainLayout.findParent(this)
                .filter(MainLayout.class::isInstance)
                .map(MainLayout.class::cast)
                .ifPresent(mainLayout -> mainLayout.setViewContext(viewContext));
    }
}
