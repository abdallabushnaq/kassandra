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

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.router.*;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.rest.api.*;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.service.insights.*;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.EmptyState;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.SmartHeader;
import de.bushnaq.abdalla.kassandra.ui.component.TaskDialogOpener;
import de.bushnaq.abdalla.kassandra.ui.dialog.OffDayDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.WorklogDialog;
import de.bushnaq.abdalla.util.ColorUtil;
import de.bushnaq.abdalla.util.date.DateUtil;
import jakarta.annotation.security.PermitAll;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * What one person has to do: the open tasks of all running sprints, the logged hours and the next days off.
 */
@Route(value = MyWork.ROUTE, layout = MainLayout.class)
@PageTitle("My work")
@PermitAll
@Slf4j
public class MyWork extends Main implements AfterNavigationObserver {
    /** Identifier of the button that enters an absence. */
    public static final  String            AWAY_BUTTON         = "my-work-away-button";
    /** Identifier of the same button on a narrow page, where it is next to the hours of today. */
    public static final  String            AWAY_BUTTON_NARROW  = "my-work-away-button-narrow";
    /** Identifier of the list with the next days off. */
    public static final  String            DAYS_OFF_ID         = "my-work-days-off";
    /** Identifier of the most urgent task. */
    public static final  String            FIRST_TASK_ID       = "my-work-first-task";
    /** Identifier of the page help button. */
    public static final  String            HELP_BUTTON_ID      = "my-work-help-button";
    /** Identifier of the logged hours of the last days. */
    public static final  String            HOURS_ID            = "my-work-hours";
    /** Prefix of the buttons that log work, followed by the key of the task. */
    public static final  String            LOG_WORK_PREFIX     = "my-work-log-work-";
    /** Identifier of the list with all tasks after the first one. */
    public static final  String            NEXT_TASKS_ID       = "my-work-next-tasks";
    public static final  String            PAGE_TITLE_ID       = "my-work-page-title";
    public static final  String            ROUTE               = "my-work";
    /** Prefix of the task names, followed by the key of the task. */
    public static final  String            TASK_PREFIX         = "my-work-task-";
    private static final DateTimeFormatter DAY                 = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH);
    private static final int               MAX_DAYS_OFF        = 4;
    private static final DateTimeFormatter TODAY               = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH);

    private final Div              content = new Div();
    private final FeatureApi       featureApi;
    private final OffDayApi        offDayApi;
    private final SprintApi        sprintApi;
    private final TaskApi          taskApi;
    private final TaskDialogOpener taskDialogOpener;
    private final Span             todayText = new Span();
    private       User             user;
    private final UserApi          userApi;
    private final VersionApi       versionApi;
    private       List<WorkedDay>  workedDays = List.of();
    private final WorklogApi       worklogApi;

    public MyWork(TaskApi taskApi, SprintApi sprintApi, UserApi userApi, WorklogApi worklogApi, OffDayApi offDayApi, FeatureApi featureApi,
                  VersionApi versionApi, TaskDialogOpener taskDialogOpener) {
        this.taskApi          = taskApi;
        this.sprintApi        = sprintApi;
        this.userApi          = userApi;
        this.worklogApi       = worklogApi;
        this.offDayApi        = offDayApi;
        this.featureApi       = featureApi;
        this.versionApi       = versionApi;
        this.taskDialogOpener = taskDialogOpener;
        addClassName("my-work");
        SmartHeader header = new SmartHeader("My work", PAGE_TITLE_ID, null);
        header.setId("page-header");
        todayText.addClassName("my-work-soft");
        header.setSummary(todayText);
        HelpDrawer helpDrawer = new HelpDrawer("My work", "help/my-work.md", true);
        header.setHelpButton(helpDrawer.createToggleButton(HELP_BUTTON_ID));
        content.addClassName("my-work-content");
        add(header, content, helpDrawer);
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        refresh();
    }

    /** Loads everything again, for example after work was logged. */
    private void refresh() {
        LocalDateTime now   = ParameterOptions.getLocalNow();
        LocalDate     today = now.toLocalDate();
        todayText.setText(TODAY.format(today));
        content.removeAll();
        user = userApi.getByEmail(SecurityUtils.getUserEmail()).orElse(null);
        if (user == null) {
            content.add(new Paragraph("Kassandra has no person with your email address. Please ask an administrator."));
            return;
        }
        user.initialize();
        workedDays = WorkedDay.of(user, worklogApi.getMine(today.minusDays(WorkedDay.LOOK_BACK_DAYS)), now);

        Set<UUID>    sprintIds = taskApi.getMine().stream().map(Task::getSprintId).collect(Collectors.toCollection(LinkedHashSet::new));
        List<Sprint> sprints   = new ArrayList<>();
        int          failed    = 0;
        for (UUID sprintId : sprintIds) {
            try {
                sprints.add(loadSprint(sprintId, now));
            } catch (Exception e) {
                // The other sprints are still useful, and this is the first page after the login
                log.error("Cannot load the tasks of sprint {}", sprintId, e);
                failed++;
            }
        }
        List<MyTask> tasks = MyTask.of(sprints, user.getId(), now);
        content.add(createTasks(tasks, sprints.size() > 1, failed), createSide(today));
        updateMainLayout(tasks, sprints);
    }

    private Sprint loadSprint(UUID sprintId, LocalDateTime now) {
        Sprint sprint = sprintApi.getById(sprintId);
        sprint.initialize();
        sprint.initUserMap(userApi.getAll(sprintId));
        sprint.initTaskMap(taskApi.getAll(sprintId), worklogApi.getAll(sprintId));
        sprint.recalculate(now);
        try {
            PlanGuides.markCriticalTasks(sprint, now);
        } catch (Exception e) {
            log.warn("Cannot calculate the critical path of sprint {}", sprint.getName(), e); // the list also works without it
        }
        return sprint;
    }

    private Div createTasks(List<MyTask> tasks, boolean severalSprints, int failed) {
        Div main = new Div();
        main.addClassName("my-work-tasks");
        if (failed > 0) {
            Paragraph message = new Paragraph("The tasks of " + (failed == 1 ? "one sprint" : failed + " sprints") + " could not be loaded.");
            message.addClassName("my-work-urgent");
            main.add(message);
        }
        if (!tasks.isEmpty()) {
            main.add(new H3("Do this first"), createFirstTask(tasks.getFirst()));
        } else if (failed == 0) {
            main.add(new EmptyState("You have no open task in a running sprint", "A task appears here when it is given to you and its sprint has started.")
                    .addAction("Go to all sprints", () -> UI.getCurrent().navigate(AllSprintsTimeline.class)));
        }
        main.add(createToday());
        if (tasks.size() > 1) {
            UnorderedList list = new UnorderedList();
            list.setId(NEXT_TASKS_ID);
            list.addClassName("my-work-list");
            tasks.stream().skip(1).forEach(task -> list.add(createRow(task, severalSprints)));
            main.add(new H3("After that"), list);
        }
        return main;
    }

    private Div createFirstTask(MyTask myTask) {
        Task task  = myTask.task();
        Div  place = new Div(task.getKey() + ", " + task.getSprint().getName());
        place.addClassName("my-work-soft");
        Div text = new Div(place, createName(task), createReason(myTask, null));
        text.addClassName("my-work-first-text");
        Button logWork = new Button("Log work", VaadinIcon.CLOCK.create(), event -> logWork(task));
        logWork.setId(LOG_WORK_PREFIX + task.getKey());
        logWork.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        float progress = task.getProgress() == null || task.getProgress().isNaN() ? 0 : task.getProgress();
        Div   bar      = new Div(createBar(progress), createLeft(task));
        bar.addClassName("my-work-first-progress");
        Div first = new Div(text, logWork, bar);
        first.setId(FIRST_TASK_ID);
        first.addClassName("my-work-first");
        return first;
    }

    private ListItem createRow(MyTask myTask, boolean severalSprints) {
        Task task = myTask.task();
        Span key  = new Span(task.getKey());
        key.addClassNames("my-work-key", "my-work-soft");
        Button logWork = new Button(VaadinIcon.CLOCK.create(), event -> logWork(task));
        logWork.setId(LOG_WORK_PREFIX + task.getKey());
        logWork.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        logWork.setAriaLabel("Log work on " + task.getName());
        logWork.setTooltipText("Log work");
        return new ListItem(key, createName(task), createReason(myTask, severalSprints ? task.getSprint().getName() : null), createLeft(task), logWork);
    }

    private Button createName(Task task) {
        Button name = new Button(task.getName(), event -> taskDialogOpener.open(task.getSprintId(), task.getId()));
        name.setId(TASK_PREFIX + task.getKey());
        name.addClassName("my-work-name");
        name.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        return name;
    }

    private static Span createReason(MyTask task, String sprintName) {
        Span text = new Span(task.reason());
        text.addClassName(task.urgent() ? "my-work-urgent" : "my-work-soft");
        Span reason = new Span();
        reason.addClassNames("my-work-reason", "my-work-soft");
        if (sprintName != null) {
            reason.add(sprintName + (task.reason().isEmpty() ? "" : ". "));
        }
        reason.add(text);
        return reason;
    }

    private static Span createLeft(Task task) {
        Span left = new Span(task.getRemainingEstimate() == null ? "No estimate" : SprintKeyNumbers.formatHours(task.getRemainingEstimate()) + " left");
        left.addClassName("my-work-left");
        return left;
    }

    /** A bar in the color that the person has in the charts. */
    private Div createBar(double part) {
        Div done = new Div();
        done.setWidth(Math.clamp(Math.round(100 * part), 0, 100) + "%");
        if (user.getColor() != null) {
            done.getStyle().set("background", ColorUtil.colorToHexString(user.getColor()));
        }
        Div bar = new Div(done);
        bar.addClassName("my-work-bar");
        bar.getElement().setAttribute("aria-hidden", "true"); // the number is next to it
        return bar;
    }

    /** The hours of today between the tasks. Only a narrow page shows them, because the other hours are below the tasks there. */
    private Div createToday() {
        WorkedDay today  = workedDays.getFirst();
        Span      worked = new Span(DateUtil.createHoursString(today.worked()) + (today.expected().isZero() ? "" : " of " + DateUtil.createHoursString(today.expected())));
        worked.addClassName("my-work-strong");
        Div row = new Div(new Div(worked, new Span(" worked today")), createAwayButton(AWAY_BUTTON_NARROW));
        row.addClassName("my-work-today");
        return row;
    }

    private Div createSide(LocalDate today) {
        Div hours = new Div();
        hours.setId(HOURS_ID);
        hours.addClassName("my-work-hours");
        for (WorkedDay day : workedDays) {
            boolean isToday = day.day().equals(today);
            Span    label   = new Span(isToday ? "Today" : DAY.format(day.day()));
            Span    worked  = new Span(day.missing() ? "Nothing logged" : DateUtil.createHoursString(day.worked()));
            if (isToday) {
                label.addClassName("my-work-now");
                worked.addClassName("my-work-strong");
            }
            if (day.missing()) {
                label.addClassName("my-work-urgent");
                worked.addClassName("my-work-urgent");
            }
            double part = day.expected().isZero() ? day.worked().isZero() ? 0 : 1 : (double) day.worked().toSeconds() / day.expected().toSeconds();
            hours.add(label, createBar(part), worked);
        }
        long      percent = Math.round(100 * WorkedDay.getAvailability(user, today));
        String    fullDay = DateUtil.createHoursString(WorkedDay.getFullDay(user, today));
        Paragraph hint    = new Paragraph((percent > 0 && percent < 100 ? "You work " + percent + "%, so a full day has " : "A full day has ") + fullDay
                + ". Days without work are marked here the next morning.");
        hint.addClassName("my-work-soft");

        Div title = new Div(new H3("Next days off"), createAwayButton(AWAY_BUTTON));
        title.addClassName("my-work-side-title");
        UnorderedList daysOff = new UnorderedList();
        daysOff.setId(DAYS_OFF_ID);
        NextDayOff.of(user, today, MAX_DAYS_OFF).forEach(dayOff -> daysOff.add(new ListItem(describe(dayOff))));
        if (daysOff.getComponentCount() == 0) {
            daysOff.add(new ListItem("None planned"));
        }
        Div side = new Div(new H3("Worked hours"), hours, hint, new Hr(), title, daysOff);
        side.addClassName("my-work-side");
        return side;
    }

    private static String describe(NextDayOff dayOff) {
        LocalDateTime now  = ParameterOptions.getLocalNow();
        String        days = SprintKeyNumbers.formatDay(dayOff.firstDay().atStartOfDay(), now);
        if (!dayOff.lastDay().equals(dayOff.firstDay())) {
            days += " to " + SprintKeyNumbers.formatDay(dayOff.lastDay().atStartOfDay(), now);
        }
        return days + ", " + (dayOff.type() == null ? dayOff.holiday() : PersonalPage.describeType(dayOff.type()));
    }

    private Button createAwayButton(String id) {
        Button button = new Button("I am away", VaadinIcon.CALENDAR_USER.create(), event -> new OffDayDialog(null, user, offDayApi, this::refresh).open());
        button.setId(id);
        return button;
    }

    /** Opens the dialog with the rest of the working day, so a usual day needs no input. */
    private void logWork(Task task) {
        WorklogDialog dialog = new WorklogDialog(task, taskApi, worklogApi, worklog -> refresh(), user.getId());
        WorkedDay     today  = workedDays.getFirst();
        Duration      rest   = today.expected().minus(today.worked());
        Duration      left   = task.getRemainingEstimate();
        if (left != null && left.isPositive() && left.compareTo(rest) < 0) {
            rest = left;
        }
        if (rest.isPositive()) {
            dialog.suggest(rest);
        }
        dialog.open();
    }

    /** Tells the menu, the undo history and the agent what the page shows. */
    private void updateMainLayout(List<MyTask> tasks, List<Sprint> sprints) {
        MainLayout mainLayout = MainLayout.findParent(this).map(MainLayout.class::cast).orElse(null);
        if (mainLayout == null) {
            return;
        }
        mainLayout.setActiveProductIds(sprints.stream().map(Sprint::getFeatureId).distinct().map(featureApi::getById).map(Feature::getVersionId).distinct()
                .map(versionApi::getById).map(Version::getProductId).collect(Collectors.toCollection(LinkedHashSet::new)));
        mainLayout.refreshUndoRedoToolbar();
        mainLayout.setViewContext(tasks.isEmpty() ? "The user is viewing their own work and has no open task in a running sprint."
                : "The user is viewing their own open tasks, the most urgent first: " + tasks.stream()
                .map(task -> task.task().getKey() + " " + task.task().getName() + " in sprint " + task.task().getSprint().getName()
                        + (task.reason().isEmpty() ? "" : " (" + task.reason() + ")")).collect(Collectors.joining(", ")) + ".");
    }
}
