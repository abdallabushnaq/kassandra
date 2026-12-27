/*
 *
 * Copyright (C) 2026-2026 Abdalla Bushnaq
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

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.router.*;
import com.vaadin.flow.theme.lumo.Lumo;
import com.vaadin.flow.component.UI;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.rest.api.OffDayApi;
import de.bushnaq.abdalla.kassandra.rest.api.ProductApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.service.insights.Absence;
import de.bushnaq.abdalla.kassandra.service.insights.AbsenceSentence;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.OffDaysCalendarComponent;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.SmartHeader;
import de.bushnaq.abdalla.kassandra.ui.dialog.OffDayDialog;
import de.bushnaq.abdalla.util.ColorUtil;
import jakarta.annotation.security.PermitAll;

import net.sf.mpxj.ProjectCalendarException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

/**
 * Shows who is away in the next weeks. Colleagues see that somebody is away and if this was planned, but not the reason.
 */
@Route(value = "absences", layout = MainLayout.class)
@PageTitle("Absences")
@PermitAll
public class TeamAbsences extends Main implements AfterNavigationObserver {
    public static final  String AWAY_BUTTON      = "absences-away-button";
    /** Prefix of the bar of an absence, followed by the email address and the first day. */
    public static final  String BAR_PREFIX       = "absences-bar-";
    public static final  String EARLIER_BUTTON   = "absences-earlier-button";
    /** Identifier of the page help button. */
    public static final  String HELP_BUTTON_ID   = "absences-help-button";
    public static final  String LATER_BUTTON     = "absences-later-button";
    public static final  String PAGE_TITLE_ID    = "absences-page-title";
    public static final  String PRODUCT_FIELD    = "absences-product-field";
    public static final  String ROUTE            = "absences";
    public static final  String SENTENCE_ID      = "absences-sentence";
    public static final  String TIMELINE_ID      = "absences-timeline";
    private static final int    DAYS             = 42;
    private static final int    MIN_DAYS_OF_TEXT = 4;

    private       LocalDate         firstDay;
    private final OffDayApi         offDayApi;
    private       List<User>        people = List.of();
    private final Span              period = new Span();
    private final ProductApi        productApi;
    private final ComboBox<Product> productField = new ComboBox<>();
    private final Paragraph         sentence     = new Paragraph();
    private final Div               timeline     = new Div();
    private final UserApi           userApi;

    public TeamAbsences(UserApi userApi, ProductApi productApi, OffDayApi offDayApi) {
        this.userApi    = userApi;
        this.productApi = productApi;
        this.offDayApi  = offDayApi;
        firstDay        = ParameterOptions.getLocalNow().toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        addClassName("absences-page");
        SmartHeader header = new SmartHeader("Absences", PAGE_TITLE_ID, null);
        header.setId("page-header");
        period.addClassName("personal-soft");
        header.setSummary(period);
        Button away = new Button("I am away", VaadinIcon.CALENDAR_USER.create(), event -> findOwn().ifPresent(user -> new OffDayDialog(null, user, this.offDayApi, this::refresh).open()));
        away.setId(AWAY_BUTTON);
        away.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        header.addActions(away);
        HelpDrawer helpDrawer = new HelpDrawer("Absences", "help/absences.md", true);
        header.setHelpButton(helpDrawer.createToggleButton(HELP_BUTTON_ID));

        sentence.setId(SENTENCE_ID);
        sentence.addClassName("absences-sentence");
        productField.setId(PRODUCT_FIELD);
        productField.setPlaceholder("All products");
        productField.setAriaLabel("Product");
        productField.setClearButtonVisible(true);
        productField.setItemLabelGenerator(Product::getName);
        productField.addValueChangeListener(event -> {
            if (event.isFromClient()) {
                refresh();
            }
        });
        Button earlier = createMoveButton("Earlier", EARLIER_BUTTON, -DAYS / 2);
        Button later   = createMoveButton("Later", LATER_BUTTON, DAYS / 2);
        Div    controls = new Div(productField, new Span(), earlier, later);
        controls.addClassName("absences-controls");
        timeline.setId(TIMELINE_ID);
        timeline.addClassName("absences-timeline");
        Paragraph hint = new Paragraph("Gray days are weekends and holidays in the location of each person. Only the person and administrators see the reason of an absence.");
        hint.addClassName("personal-soft");
        Div content = new Div(sentence, controls, timeline, hint);
        content.addClassName("absences-content");
        add(header, content, helpDrawer);
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        MainLayout.findParent(this).filter(MainLayout.class::isInstance).map(MainLayout.class::cast).ifPresent(mainLayout -> {
            mainLayout.getChatAgentPanel().setOnAiReply(this::refresh);
            mainLayout.getBreadcrumbs().clear();
            mainLayout.getBreadcrumbs().addItem("Absences", getClass());
        });
        productField.setItems(productApi.getAll().stream().sorted(Comparator.comparing(Product::getName, String.CASE_INSENSITIVE_ORDER)).toList());
        refresh();
    }

    private Button createMoveButton(String text, String id, int days) {
        Button button = new Button(text, event -> {
            firstDay = firstDay.plusDays(days);
            showTimeline();
        });
        button.setId(id);
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        return button;
    }

    private Div createBar(User person, Absence absence) {
        LocalDate from  = absence.firstDay().isBefore(firstDay) ? firstDay : absence.firstDay();
        LocalDate end   = firstDay.plusDays(DAYS - 1);
        LocalDate to    = absence.lastDay().isAfter(end) ? end : absence.lastDay();
        String    text  = PersonalPage.formatDays(absence.firstDay(), absence.lastDay());
        String    title = person.getName() + ": " + text + ", " + PersonalPage.describeType(absence.type()).toLowerCase(Locale.ENGLISH);
        Div       bar   = new Div();
        bar.setId(BAR_PREFIX + person.getEmail() + "-" + absence.firstDay());
        bar.addClassName("absences-bar");
        bar.getElement().setAttribute("role", "img");
        bar.getElement().setAttribute("aria-label", title);
        bar.setTitle(title);
        if (absence.type().isUnplanned()) {
            bar.addClassName("absences-unplanned");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 >= MIN_DAYS_OF_TEXT) {
            bar.setText(absence.type().isUnplanned() ? "Unplanned" : text);
        }
        if (person.getColor() != null) {
            bar.getStyle().set("--person-color", ColorUtil.colorToHexString(person.getColor()));
        }
        place(bar, from, to);
        return bar;
    }

    private Div createRow(User person, List<Div> background) {
        Image picture = new Image(person.getAvatarUrl(UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK)), "");
        RouterLink name = new RouterLink("", PersonalPage.class, new RouteParameters("user-email", person.getEmail()));
        name.add(picture, new Span(person.getName()));
        name.addClassName("absences-person");
        Div days = new Div();
        days.addClassName("absences-days");
        background.forEach(days::add);
        LocalDate end = firstDay.plusDays(DAYS);
        Absence.of(person).stream().filter(absence -> absence.firstDay().isBefore(end) && !absence.lastDay().isBefore(firstDay))
                .forEach(absence -> days.add(createBar(person, absence)));
        LocalDate today = ParameterOptions.getLocalNow().toLocalDate();
        if (!today.isBefore(firstDay) && today.isBefore(end)) {
            Div now = new Div();
            now.addClassName("absences-today");
            place(now, today, today);
            days.add(now);
        }
        Div row = new Div(name, days);
        row.addClassName("absences-row");
        return row;
    }

    private Optional<User> findOwn() {
        return people.stream().filter(TeamAbsences::isOwn).findFirst().or(() -> userApi.getByEmail(SecurityUtils.getUserEmail()));
    }

    private static boolean isOwn(User user) {
        return user.getEmail().equalsIgnoreCase(SecurityUtils.getUserEmail());
    }

    /** Puts something at its days, as a part of the visible time. */
    private void place(Div component, LocalDate from, LocalDate to) {
        component.getStyle().set("left", 100.0 * ChronoUnit.DAYS.between(firstDay, from) / DAYS + "%")
                .set("width", 100.0 * (ChronoUnit.DAYS.between(from, to) + 1) / DAYS + "%");
    }

    private void refresh() {
        Product product = productField.getValue();
        people = (product == null ? userApi.getAll() : userApi.getAllOfProduct(product.getId())).stream()
                .sorted(Comparator.comparing(User::getName, String.CASE_INSENSITIVE_ORDER)).toList(); // the same order as in People
        people.forEach(User::initialize);
        sentence.setText(AbsenceSentence.of(people, ParameterOptions.getLocalNow().toLocalDate()));
        showTimeline();
    }

    private void showTimeline() {
        period.setText(PersonalPage.formatDays(firstDay, firstDay.plusDays(DAYS - 1)));
        timeline.removeAll();
        Div weeks = new Div();
        weeks.addClassName("absences-days");
        for (int i = 0; i < DAYS; i += 7) {
            LocalDate monday = firstDay.plusDays(i);
            Div       week   = new Div(PersonalPage.formatDays(monday, monday));
            week.addClassName("absences-week");
            place(week, monday, monday.plusDays(6));
            weeks.add(week);
        }
        Div head = new Div(new Div(), weeks);
        head.addClassNames("absences-row", "absences-head");
        timeline.add(head);
        for (User person : people) {
            timeline.add(createRow(person, createFreeDays(person)));
        }
    }

    /** The weekends and holidays of a person. People in other places have other holidays. */
    private List<Div> createFreeDays(User person) {
        Set<LocalDate> away = new HashSet<>();
        person.getOffDays().forEach(offDay -> offDay.getFirstDay().datesUntil(offDay.getLastDay().plusDays(1)).forEach(away::add));
        return firstDay.datesUntil(firstDay.plusDays(DAYS)).filter(day -> !away.contains(day) && !person.getCalendar().isWorkingDate(day)).map(day -> {
            Div free = new Div();
            free.addClassName("absences-free");
            ProjectCalendarException holiday = person.getCalendar().getException(day);
            if (holiday != null && holiday.getName() != null) {
                free.setTitle(OffDaysCalendarComponent.getHolidayName(holiday));
            }
            place(free, day, day);
            return free;
        }).toList();
    }
}
