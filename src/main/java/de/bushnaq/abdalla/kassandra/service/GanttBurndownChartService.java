/*
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0
 */

package de.bushnaq.abdalla.kassandra.service;

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.dto.*;
import de.bushnaq.abdalla.kassandra.report.forecast.ReleaseForecast;
import de.bushnaq.abdalla.kassandra.report.forecast.ReleaseForecaster;
import de.bushnaq.abdalla.kassandra.report.burndown.DayWork;
import de.bushnaq.abdalla.kassandra.report.dao.*;
import de.bushnaq.abdalla.kassandra.report.dao.theme.DarkTheme;
import de.bushnaq.abdalla.kassandra.report.dao.theme.LightTheme;
import de.bushnaq.abdalla.kassandra.report.dao.theme.Theme;
import de.bushnaq.abdalla.kassandra.report.gantt.GanttUtil;
import de.bushnaq.abdalla.kassandra.rest.dto.gantt.AuthorSeriesDto;
import de.bushnaq.abdalla.kassandra.rest.dto.gantt.BurndownMetaDto;
import de.bushnaq.abdalla.kassandra.rest.dto.gantt.GanttBurndownChartDto;
import de.bushnaq.abdalla.kassandra.rest.dto.gantt.GanttChartDto;
import de.bushnaq.abdalla.kassandra.rest.dto.theme.ThemeDto;
import de.bushnaq.abdalla.kassandra.service.insights.SprintDelay;
import de.bushnaq.abdalla.kassandra.service.insights.PlanGuides;
import de.bushnaq.abdalla.util.Util;
import de.bushnaq.abdalla.util.date.DateUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.awt.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.List;


/**
 * Builds a {@link GanttBurndownChartDto} from a fully-loaded {@link Sprint} so that
 * the client-side {@code gantt-burndown-bundle.js} can render an interactive,
 * zoomable combined Gantt+Burndown chart without any further server calls.
 * <p>
 * The Gantt task rows reuse {@link GanttChartService}.
 */
@Service
@Slf4j
public class GanttBurndownChartService {

    /**
     * Default extra days shown after sprintEnd (matches GanttChartService).
     */
    public static final  int               DEFAULT_POST_RUN                                          = GanttChartService.DEFAULT_POST_RUN;
    /**
     * Default extra days shown before sprintStart (matches GanttChartService).
     */
    public static final  int               DEFAULT_PRE_RUN                                           = GanttChartService.DEFAULT_PRE_RUN;
    private static final String            ERROR_106_AGNTT_START_DATE_NOT_MACTHING_SPRINT_START_DATE = "Error #106: Gantt start date %s does not match sprint start date %s. Ignoring Gantt chart guide information";
    private static final int               ONE_WEEK                                                  = 7;
    /**
     * Seconds in a 7.5-hour working day (8:00–12:00, 13:00–16:30).
     */
    private static final long              SECONDS_PER_WORKING_DAY                                   = 75L * 6L * 60L; // 27000
    public static final  String            WORK_OUTSIDE_ALLOWED_TIME_BOUNDARIES_OCCURRED             = "Work outside allowed time boundaries occurred";
    public static final  int               Y_AXIS_WIDTH                                              = 50;
    private final        DarkTheme         darkTheme;
    private final        GanttChartService ganttChartService;
    private final        LightTheme        lightTheme;
    // ── Private helpers ─────────────────────────────────────────────────────────
    // ── Public API ─────────────────────────────────────────────────────────────
    public               Milestones        milestones;

    @Autowired
    public GanttBurndownChartService(LightTheme lightTheme, DarkTheme darkTheme, GanttChartService ganttChartService) {
        this.lightTheme        = lightTheme;
        this.darkTheme         = darkTheme;
        this.ganttChartService = ganttChartService;
    }

    /**
     * Builds the DTO using default preRun/postRun padding.
     *
     * @param sprint fully loaded sprint (tasks, users, worklogs populated)
     * @param now    current date/time for the "N" milestone
     * @param dark   {@code true} → dark theme colours
     */
    public GanttBurndownChartDto build(Sprint sprint, LocalDateTime now, boolean dark) throws Exception {
        return build(sprint, now, dark, DEFAULT_PRE_RUN, DEFAULT_POST_RUN);
    }

    /**
     * Builds the DTO for the given sprint.
     *
     * @param sprint  fully loaded sprint
     * @param now     current date/time for the "N" milestone
     * @param dark    {@code true} → dark theme
     * @param preRun  extra days before sprintStart
     * @param postRun extra days after sprintEnd
     */
    public GanttBurndownChartDto build(Sprint sprint, LocalDateTime now, boolean dark, int preRun, int postRun) throws Exception {
        milestones = null;
        Theme                 theme = dark ? darkTheme : lightTheme;
        GanttBurndownChartDto dto   = new GanttBurndownChartDto();

        List<Worklog>          worklogs               = sprint.getWorklogs() != null ? sprint.getWorklogs() : List.of();
        List<WorklogRemaining> wlRemainingList        = sprint.getWorklogRemaining() != null ? sprint.getWorklogRemaining() : List.of();
        AuthorsContribution    usersTotalContribution = new AuthorsContribution();
        Map<User, DayWork[]>   usersWorkPerDay        = new HashMap<>();


        createMilestones(sprint, now);
        calculateAuthorContribution(sprint, worklogs, wlRemainingList, usersTotalContribution);

        calculateUserWorkPerDay(sprint, milestones, worklogs, usersTotalContribution, usersWorkPerDay);
        dto.seriesStart = milestones.firstMilestone;
        dto.sprintId    = sprint.getId();


        // Sort worklogs chronologically for correct running-total computation
        List<Worklog> sortedWorklogs = worklogs.stream().sorted(Comparator.comparing(Worklog::getStart)).toList();

        // ── Chart window ────────────────────────────────────────────────────────
        LocalDateTime chartStart = GanttChartService.getChartStart(sprint, now, preRun).atStartOfDay();
        LocalDateTime chartEnd   = GanttChartService.getChartEnd(sprint, now, postRun).atStartOfDay();
        int           totalDays  = DateUtil.calculateDays(milestones.firstMilestone, this.milestones.lastMilestone) + 1 + preRun + postRun;

        // ── Milestone dates ─────────────────────────────────────────────────────
        LocalDateTime firstWorklogDt   = null;
        LocalDateTime lastWorklogDt    = null;
        int           lastDayWithValue = 0;

        for (Worklog w : sortedWorklogs) {
            LocalDateTime wdt = w.getStart();
            if (firstWorklogDt == null || wdt.isBefore(firstWorklogDt)) firstWorklogDt = wdt;
            if (lastWorklogDt == null || wdt.isAfter(lastWorklogDt)) lastWorklogDt = wdt;
        }

        // ── Build burndown sprintOverviewMetaDto ────────────────────────────────────────────────
        BurndownMetaDto meta = dto.meta;
        meta.firstDayX    = Y_AXIS_WIDTH;
        meta.chartStart   = chartStart;
        meta.chartEnd     = chartEnd;
        meta.sprintStart  = sprint.getStart();
        meta.sprintEnd    = sprint.getEnd();
        meta.now          = now;
        meta.copyright    = Util.generateCopyrightString(ParameterOptions.getLocalNow());
        meta.releaseDate  = sprint.getReleaseDate();
        meta.preRun       = preRun;
        meta.postRun      = postRun;
        meta.totalDays    = totalDays;
        meta.sprintName   = sprint.getName();
        meta.sprintStatus = sprint.getStatus().name();
        meta.sprintClosed = sprint.isClosed();
        meta.theme        = ThemeDto.fromTheme(theme);

        Duration maxWorked = Duration.ZERO;
        if (sprint.getWorked() != null)
            maxWorked = maxWorked.plus(sprint.getWorked());
        if (sprint.getRemaining() != null)
            maxWorked = maxWorked.plus(sprint.getRemaining());
        meta.maxWorkedSeconds         = maxWorked.toSeconds();
        meta.estimatedBestWorkSeconds = maxWorked.toSeconds();
        meta.calendarSize             = CalendarSize.YEARS;

        // Hide "N" milestone: if sprint closed and now is >7 days after sprintEnd
        if (sprint.isClosed() && now != null && sprint.getEnd() != null) {
            if (now.toLocalDate().isAfter(sprint.getEnd().toLocalDate().plusDays(7))) {
                meta.now = null;
            }
        }

        // ── Collect unique authors (worklogs first, then worklogRemaining) ─────
        // Use LinkedHashMap to preserve insertion order (matches Java's sorted-key-list order)
        Map<UUID, User> authorMap = new LinkedHashMap<>();

        for (Worklog w : sortedWorklogs) {
            User u = sprint.getUser(w.getAuthorId());
            if (u != null)
                authorMap.put(u.getId(), u);
        }
        if (!usersTotalContribution.isEmpty()) {
            for (User user : usersTotalContribution.getSortedKeyList()) {
                AuthorSeriesDto a = new AuthorSeriesDto();
                a.userId   = user.getId();
                a.userName = user.getName();
                Color userColor = user.getColor();
                if (userColor == null) {
                    a.color = theme.burndownTheme.getAuthorColor(28).getRGB();
                } else {
                    Color lightened = userColor;
                    a.color = new Color(lightened.getRed(), lightened.getGreen(), lightened.getBlue(), theme.ganttTheme.taskTransparency).getRGB();
                }
                a.totalRemainingSeconds = usersTotalContribution.get(user).remaining.toSeconds();
                a.totalWorkedSeconds    = usersTotalContribution.get(user).worked.toSeconds();
                for (int i = 0; i < usersWorkPerDay.get(user).length; i++) {
                    DayWork dw = usersWorkPerDay.get(user)[i];
                    a.workPerDay.add(dw.duration.toSeconds());
                    a.tooltipPerDay.add(DayWork.transactionsToTooltips(dw.transactions, user.getName(), calendarFromDayIndex(i)));
                }
                dto.authors.add(a);
            }
        }
        for (Task task : sprint.getTasks()) {
            GanttBurndownChartDto.ReplayTask replayTask = new GanttBurndownChartDto.ReplayTask();
            replayTask.taskId                 = task.getId();
            replayTask.userId                 = task.getResourceId();
            replayTask.impactOnCost           = task.isImpactOnCost();
            replayTask.initialEstimateSeconds = task.getMinEstimate().toSeconds();
            for (Worklog worklog : task.getWorklogs().stream().sorted(Comparator.comparing(Worklog::getStart)).toList()) {
                GanttBurndownChartDto.ReplayWorklog snapshot = new GanttBurndownChartDto.ReplayWorklog();
                snapshot.authorId                 = worklog.getAuthorId();
                snapshot.start                    = worklog.getStart();
                snapshot.timeSpentSeconds         = worklog.getTimeSpent() == null ? 0 : worklog.getTimeSpent().toSeconds();
                snapshot.remainingEstimateSeconds = worklog.getTimeRemainingEstimate() == null
                        ? null : worklog.getTimeRemainingEstimate().toSeconds();
                replayTask.worklogs.add(snapshot);
            }
            dto.replayTasks.add(replayTask);
        }

        addForecasts(dto, sprint, now);

        // Set last/first worklog milestone dates
        if (!sortedWorklogs.isEmpty()) {
            meta.firstWorklogDate = (firstWorklogDt != null) ? firstWorklogDt.toLocalDate().atStartOfDay() : null;
            meta.lastWorklogDate  = chartStart.toLocalDate().plusDays(lastDayWithValue + 1).atStartOfDay();
        }

        // Compute nowDayIndex for forward-fill limit
        int nowDayIndex = totalDays - 1;
        if (now != null) {
            nowDayIndex = (int) ChronoUnit.DAYS.between(chartStart.toLocalDate(), now.toLocalDate());
            nowDayIndex = Math.max(0, Math.min(nowDayIndex, totalDays - 1));
        }

        // ── Build AuthorSeriesDto list ─────────────────────────────────────────
        // Sort authors by descending total estimated work (worked + remaining), matching
        // Java's AuthorsContribution.getSortedKeyList() / MapValueCopmparator behaviour,
        List<UUID> sortedAuthorIds = new ArrayList<>(authorMap.keySet());
        if (!usersTotalContribution.isEmpty()) {
            for (User user : usersTotalContribution.getSortedKeyList()) {
                sortedAuthorIds.add(user.getId());
            }
        }


        // ── Gantt guides ───────────────────────────────────────────────────────
        {
//            int startDayIndex = calculateDayIndex(sprint.getStart());
            int stopDayIndex = calculateDayIndex(sprint.getEnd());

            BurnDownGuide ganttWorkWithoutBufferPerDayAccumulated = new BurnDownGuide(sprint.getStart(), stopDayIndex);
            BurnDownGuide ganttWorkWithBufferPerDayAccumulated    = new BurnDownGuide(sprint.getStart(), stopDayIndex);
            initGanttGuide(sprint, now, ganttWorkWithoutBufferPerDayAccumulated, false);
            initGanttGuide(sprint, now, ganttWorkWithBufferPerDayAccumulated, true);
            dto.ganttGuideWithoutBuffer = new ArrayList<>();
            for (Duration duration : ganttWorkWithoutBufferPerDayAccumulated.getDwindlingWork()) {
                dto.ganttGuideWithoutBuffer.add(duration.toSeconds());
            }
            dto.ganttGuideWithBuffer = new ArrayList<>();
            for (Duration duration : ganttWorkWithBufferPerDayAccumulated.getDwindlingWork()) {
                dto.ganttGuideWithBuffer.add(duration.toSeconds());
            }
        }


        // ── Delay line ─────────────────────────────────────────────────────────
        SprintDelay delay = SprintDelay.of(sprint, now);
        if (delay.planReached() != null && delay.schedule() != null) {
            meta.delaySeconds     = delay.schedule().toSeconds();
            meta.planReached      = delay.planReached();
            meta.remainingSeconds = sprint.getRemaining().toSeconds();
        }

        // ── Gantt task rows (delegate to GanttChartService) ───────────────────
        GanttChartDto ganttDto = ganttChartService.build(sprint, now, dark, preRun, postRun);
        dto.calendars             = ganttDto.calendars;
        dto.tasks                 = ganttDto.tasks;
        dto.meta.ganttZoom        = ganttDto.meta.ganttZoom;
        dto.meta.calendarAxesZoom = ganttDto.meta.calendarAxesZoom;

        return dto;
    }

    /** Adds the forecast of each day, so that the slider can show what the team has seen on that day. */
    private void addForecasts(GanttBurndownChartDto dto, Sprint sprint, LocalDateTime now) {
        LocalDate first    = milestones.firstMilestone.minusDays(1);
        LocalDate today    = now.toLocalDate();
        LocalDate lastWork = sprint.getWorklogs().stream().map(worklog -> worklog.getStart().toLocalDate()).max(Comparator.naturalOrder()).orElse(null);
        LocalDate last     = sprint.isClosed() && today.isAfter(milestones.lastMilestone) ? milestones.lastMilestone : today;
        if (last.isBefore(first)) {
            return;
        }
        List<ReleaseForecast> forecasts = new ArrayList<>(ReleaseForecaster.replay(sprint, first, last));
        if (last.equals(today)) {
            forecasts.set(forecasts.size() - 1, ReleaseForecaster.forecast(sprint, now));
        }
        LocalDate day = first;
        for (ReleaseForecast forecast : forecasts) {
            // A closed sprint is over after its last work, also if some work is left
            boolean isOver = sprint.isClosed() && (lastWork == null || !day.isBefore(lastWork));
            dto.forecasts.add(createForecast(isOver ? ReleaseForecast.finished(lastWork) : forecast));
            day = day.plusDays(1);
        }
    }

    private static GanttBurndownChartDto.DayForecast createForecast(ReleaseForecast forecast) {
        GanttBurndownChartDto.DayForecast result = new GanttBurndownChartDto.DayForecast();
        result.lastDay          = forecast.lastDay() == null ? null : forecast.lastDay().atStartOfDay();
        result.startDay         = forecast.startDay() == null ? null : forecast.startDay().atStartOfDay();
        result.remainingSeconds = forecast.remaining().stream().map(Duration::toSeconds).toList();
        result.problem          = forecast.problem();
        return result;
    }

    /**
     * Computes gantt-derived planned burn-down guides and stores them in the DTO.
     * {@code BurnDownGuide.convertToAccumulatedValues()}.
     */
    @Deprecated
    private void buildGanttGuides(Sprint sprint, LocalDateTime chartStart,
                                  int totalDays, GanttBurndownChartDto dto) {
        if (sprint.getStart() == null || sprint.getEnd() == null) return;

        LocalDate csDate      = chartStart.toLocalDate();
        LocalDate sprintStart = sprint.getStart().toLocalDate();
        LocalDate sprintEnd   = sprint.getEnd().toLocalDate();
        int       startDayIdx = (int) ChronoUnit.DAYS.between(csDate, sprintStart);
        int       stopDayIdx  = (int) ChronoUnit.DAYS.between(csDate, sprintEnd);

        if (stopDayIdx < startDayIdx || startDayIdx < 0 || stopDayIdx >= totalDays + 3) return;

        // dailyWork[d] = work planned for day d (from chartStart), in seconds
        long[] withBuffer    = new long[totalDays + 3];
        long[] withoutBuffer = new long[totalDays + 3];

        for (Task task : sprint.getTasks()) {
            if (task.isMilestone() || !task.getChildTasks().isEmpty()) continue;
            if (!GanttUtil.isValidTask(task)) continue;
            if (task.getStart() == null || task.getFinish() == null) continue;

            float avail  = task.getAvailability();
            long  spd    = (long) (avail * SECONDS_PER_WORKING_DAY);
            int   tStart = (int) ChronoUnit.DAYS.between(csDate, task.getStart().toLocalDate());
            int   tStop  = (int) ChronoUnit.DAYS.between(csDate, task.getFinish().toLocalDate());
            tStart = Math.max(0, Math.min(tStart, withBuffer.length - 1));
            tStop  = Math.max(0, Math.min(tStop, withBuffer.length - 1));

            for (int d = tStart; d <= tStop; d++) {
                LocalDate day = csDate.plusDays(d);
                if (isWorkingDay(day)) {
                    withBuffer[d] += spd;
                    if (task.isImpactOnCost()) {
                        withoutBuffer[d] += spd;
                    }
                }
            }
        }

        List<Long> withBufferList    = convertToRemainingWork(withBuffer, totalDays);
        List<Long> withoutBufferList = convertToRemainingWork(withoutBuffer, totalDays);
        if (withBufferList != null) dto.ganttGuideWithBuffer = withBufferList;
        if (withoutBufferList != null) dto.ganttGuideWithoutBuffer = withoutBufferList;
    }

    /**
     * Builds tooltip HTML from raw tab-delimited worklog entries.
     * Mirrors Java: {@code DayWork.transactionsToTooltips()}.
     */
    @Deprecated
    private static String buildTooltip(String rawEntries, String authorName) {
        if (rawEntries == null || rawEntries.isBlank()) return null;
        StringBuilder sb = new StringBuilder();
        sb.append(authorName)
                .append(" <table><tr><th><b>Key</b></th><th><b>Work</b></th><th><b>Summary</b></th></tr>");
        for (String entry : rawEntries.split("\n")) {
            String[] parts = entry.split("\t", 3);
            sb.append("<tr>");
            for (String p : parts) sb.append("<td>").append(p).append("</td>");
            sb.append("</tr>");
        }
        sb.append("</table>");
        return sb.toString();
    }

    public void calculateAuthorContribution(Sprint sprint, List<Worklog> worklogList, List<WorklogRemaining> worklogRemaining,
                                            AuthorsContribution authorsContribution) {
        if (worklogRemaining != null) {
            for (WorklogRemaining work : worklogRemaining) {
                AuthorContribution ac = authorsContribution.get(work.getAuthor());
                if (ac == null) {
                    ac = new AuthorContribution();
                    authorsContribution.put(work.getAuthor(), ac);
                }
                ac.addRemaining(work.getRemaining());
            }
        }
        if (worklogList != null) {
            for (Worklog work : worklogList) {
                AuthorContribution ac = authorsContribution.get(sprint.getUser(work.getAuthorId()));
                if (ac == null) {
                    ac = new AuthorContribution();
                    authorsContribution.put(sprint.getUser(work.getAuthorId()), ac);
                }
                ac.addWorked(work.getTimeSpent());
            }
        }
    }

    protected int calculateDayIndex(LocalDate date) {
        LocalDate firstMilestoneDay = milestones.firstMilestone;
        return DateUtil.calculateDays(firstMilestoneDay, date);
    }

    protected int calculateDayIndex(LocalDateTime date) {
        return calculateDayIndex(date.toLocalDate());
    }

    private void calculateUserWorkPerDay(Sprint sprint, Milestones milestones, List<Worklog> worklog, AuthorsContribution usersTotalContribution, Map<User, DayWork[]> usersWorkPerDay) {
        this.milestones = milestones;
        LocalDate lastDate = LocalDate.MIN;
        if (worklog != null) {
            for (Worklog work : worklog) {
                if (work.getStart().toLocalDate().isAfter(lastDate)) {
                    lastDate = work.getStart().toLocalDate();
                }
            }
        }
        if (lastDate.isAfter(LocalDate.MIN)) {
            milestones.add(lastDate, "L", "last value + 1", Color.red, true);
            milestones.calculate();
        }
        int days = DateUtil.calculateDays(milestones.firstMilestone, milestones.lastMilestone) + 1;
        if (worklog != null) {
            for (Worklog work : worklog) {
                DayWork[] dayWork = usersWorkPerDay.get(sprint.getUser(work.getAuthorId()));
                if (dayWork == null) {
                    // create a list of work per day for authors that have worked
                    dayWork    = new DayWork[days + 3];// first value is 0
                    dayWork[0] = new DayWork();
                    usersWorkPerDay.put(sprint.getUser(work.getAuthorId()), dayWork);
                }
                int day = (DateUtil.calculateDays(milestones.firstMilestone, DateUtil.toDayPrecision(work.getStart())));
                if (day < 0) {
                    // ignore any data before first day of sprint
                    day = 0;
                }
                if (day < days) {
                    if (dayWork[day + 1] == null)
                        dayWork[day + 1] = new DayWork();
                    dayWork[day + 1].setDuration(dayWork[day + 1].duration.plus(work.getTimeSpent()));
                    dayWork[day + 1].add(sprint, work);
                } else {
//                    numberOfWorkExceptions++;
                    log.error(WORK_OUTSIDE_ALLOWED_TIME_BOUNDARIES_OCCURRED);
                }

            }
        }
        for (User user : usersTotalContribution.getSortedKeyList()) {
            DayWork[] aw = usersWorkPerDay.get(user);
            if (aw == null) {
                // create a list of work per day for authors that have no work done yet and thus
                // where missed in the above use case involving worklog
                aw    = new DayWork[days + 3];
                aw[0] = new DayWork();
                usersWorkPerDay.put(user, aw);
            }
            // fill in empty parts of the days list
            for (int i = 1; i < aw.length; i++)
                if (aw[i] == null)
                    aw[i] = new DayWork();
        }
    }

    private LocalDate calendarFromDayIndex(int dayIndex) {
        return milestones.firstMilestone.plusDays(dayIndex);
    }

//    /**
//     * Converts a Java {@link Color} to a 6-digit hex string (#rrggbb).
//     */
//    static String colorToHex(Color color) {
//        if (color == null) return "#000000";
//        return String.format("#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue());
//    }

//    /**
//     * Converts a Java {@link Color} to an 8-digit hex string (#rrggbbaa),
//     * using the supplied alpha value (0–255).
//     */
//    static String colorToHexWithAlpha(Color color, int alpha) {
//        if (color == null) return "#000000ff";
//        int a = Math.max(0, Math.min(255, alpha));
//        return String.format("#%02x%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue(), a);
//    }

    /**
     * Converts a per-day work array to a dwindling (remaining work) array.
     * Mirrors Java: {@code BurnDownGuide.convertToAccumulatedValues()}.
     * Returns {@code null} if total work is zero.
     */
    private static List<Long> convertToRemainingWork(long[] dailyWork, int days) {
        long total = 0;
        for (int i = 0; i < days; i++) total += dailyWork[i];
        if (total == 0) return null;

        List<Long> result = new ArrayList<>(days + 1);
        result.add(total);
        for (int i = 1; i <= days; i++) {
            result.add(result.get(i - 1) - dailyWork[i - 1]);
        }
        return result;
    }

    protected void createMilestones(Sprint sprint, LocalDateTime now) {
        if (milestones == null) {
            //TODO should we include first and last worklog date?
            milestones = new Milestones(sprint.getName());
            if (sprint.getStart() != null) {
                milestones.add(sprint.getStart().toLocalDate(), "S", "Start (Start of project)", Color.blue);
            }
            milestones.add(now.toLocalDate(), "N", "Now (current date)", Color.blue);
            if (sprint.getEnd() != null) {
                milestones.add(sprint.getLatestFinishDate().toLocalDate(), "E", "End (End of project)", Color.blue);
            }
            if (sprint.getReleaseDate() != null) {
                milestones.add(sprint.getReleaseDate().toLocalDate(), "R", "Release (Estimated release date)", Color.blue);
            }
            if (isHideNow(now, sprint.getEnd(), sprint.isClosed())) {
                milestones.remove("N");
            }
            milestones.calculate();
            // milestones.print();//debugging code
        }
    }

//    /**
//     * Formats a Duration as "Xh Ym".
//     * Mirrors Java: {@code DateUtil.create24hDurationString(duration, false, true, false)}.
//     */
//    @Deprecated
//    private static String formatDuration(Duration d) {
//        long totalSecs = d.getSeconds();
//        long hours     = totalSecs / 3600;
//        long minutes   = (totalSecs % 3600) / 60;
//        if (hours > 0 && minutes > 0) return hours + "h " + minutes + "m";
//        if (hours > 0) return hours + "h";
//        return minutes + "m";
//    }

    /**
     * Initialize BurnDownGuide object from gantt chart of this project to visualize
     * planned burn down rate
     *
     * @throws Exception
     */
    public void initGanttGuide(Sprint sprint, LocalDateTime now, BurnDownGuide burndownguide, boolean isWithBuffer) throws Exception {
        System.out.println("--------------------------------------------------------------------------------------------");

        for (Task task : sprint.getTasks()) {
            if (!task.isMilestone() && task.getChildTasks().isEmpty()) {
                //only include tasks that have an impact on the cost, as otherwise they are also not included in the sprint (e.g. delivery buffers)
                if (task.isImpactOnCost() || isWithBuffer) {
                    PlanGuides.addWork(sprint, task, milestones.firstMilestone, burndownguide);
                }
            }
        }
        burndownguide.convertToAccumulatedValues();
        System.out.println("--------------------------------------------------------------------------------------------");
    }

    protected boolean isHideNow(LocalDateTime now, LocalDateTime end, boolean completed) {
        if (completed) {
            // We do not want to keep drawing the graph further and further to include the
            // current date, if it is closed.
            return end != null && now.isAfter(DateUtil.addDay(end, ONE_WEEK));
        }
        return false;
    }

    private static boolean isWorkingDay(LocalDate day) {
        DayOfWeek dow = day.getDayOfWeek();
        return dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY;
    }

}
