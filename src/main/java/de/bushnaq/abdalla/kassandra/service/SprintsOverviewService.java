package de.bushnaq.abdalla.kassandra.service;

import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.config.KassandraProperties;
import de.bushnaq.abdalla.kassandra.dao.SprintDAO;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.report.dao.theme.DarkTheme;
import de.bushnaq.abdalla.kassandra.report.dao.theme.LightTheme;
import de.bushnaq.abdalla.kassandra.report.dao.theme.Theme;
import de.bushnaq.abdalla.kassandra.repository.SprintRepository;
import de.bushnaq.abdalla.kassandra.rest.dto.overview.LaneDto;
import de.bushnaq.abdalla.kassandra.rest.dto.overview.SprintDto;
import de.bushnaq.abdalla.kassandra.rest.dto.overview.SprintOverviewDto;
import de.bushnaq.abdalla.kassandra.rest.dto.theme.ThemeDto;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.ui.component.SprintMenuGroup;
import de.bushnaq.abdalla.util.Util;
import de.bushnaq.abdalla.util.date.DateUtil;
import de.bushnaq.abdalla.util.date.ReportUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.awt.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.List;

@Service
@Slf4j
public class SprintsOverviewService {

    /** Pixels of a day in the timeline, before the user changes the zoom. */
    private static final int DAY_WIDTH            = 8;
    /** Usual pixels of a character in the name of a sprint. */
    private static final int NAME_CHARACTER_WIDTH = 7;
    /** Pixels around the name of a sprint. */
    private static final int NAME_PADDING         = 16;

    private final DarkTheme        darkTheme;
    private final KassandraProperties properties;
    private final LightTheme       lightTheme;
    private final AclSecurityService  aclSecurityService;
    private final SprintRepository sprintRepository;
    private final SprintTimeService sprintTimeService;

    @Autowired
    public SprintsOverviewService(AclSecurityService aclSecurityService,
                                  SprintRepository sprintRepository,
                                  SprintTimeService sprintTimeService,
                                  LightTheme lightTheme,
                                  DarkTheme darkTheme,
                                  KassandraProperties properties) {
        this.aclSecurityService = aclSecurityService;
        this.sprintRepository = sprintRepository;
        this.sprintTimeService = sprintTimeService;
        this.lightTheme       = lightTheme;
        this.darkTheme        = darkTheme;
        this.properties       = properties;
    }

    private <T extends Comparable<? super T>> List<T> asSortedList(Collection<T> c) {
        List<T> list = new ArrayList<>(c);
        Collections.sort(list);
        return list;
    }

    /**
     * Finds the time until which a sprint needs its lane. The timeline writes the name next to a short sprint, so no
     * other sprint may be there. The days are right for the usual zoom.
     */
    private static LocalDateTime findNameEnd(String name, LocalDateTime start, LocalDateTime end) {
        long nameDays = name == null ? 0 : (name.length() * NAME_CHARACTER_WIDTH + NAME_PADDING) / DAY_WIDTH + 1;
        return ChronoUnit.DAYS.between(start.toLocalDate(), end.toLocalDate()) + 1 >= nameDays ? end : end.plusDays(nameDays);
    }

    private int findFirstFreeLane(Map<Integer, List<SprintDAO>> projectScheduleList, SprintDAO o) {
        LocalDateTime os = o.getStart();
        LocalDateTime of = o.getEnd();
        if (os != null && of != null) {
            for (int laneId : asSortedList(projectScheduleList.keySet())) {
                boolean overlapping = false;
                for (SprintDAO p : projectScheduleList.get(laneId)) {
                    LocalDateTime ps = p.getStart();
                    LocalDateTime pf = p.getEnd();
                    if (ps != null && pf != null) {
                        overlapping = DateUtil.isOverlapping(os, of, overlapping, ps, findNameEnd(p.getName(), ps, pf));
                    }
                }
                if (!overlapping) return laneId;
            }
            return projectScheduleList.size();
        }
        return -1;
    }

    /**
     * Creates the timeline of all sprints that the current user may see.
     */
    public SprintOverviewDto getOverview(LocalDateTime now, Integer limitMonths, boolean dark) {
        List<SprintDAO> sprints = sprintRepository.findAll();
        if (!SecurityUtils.isAdmin()) {
            // Each feature is checked once
            Map<UUID, Boolean> access = new HashMap<>();
            sprints = sprints.stream()
                    .filter(sprint -> access.computeIfAbsent(sprint.getFeatureId(), aclSecurityService::hasFeatureAccess)).toList();
        }
        return createOverview(sprints, now, limitMonths, dark);
    }

    /**
     * Creates the timeline of some sprints.
     *
     * @param sprintIds the sprints to show. The caller has checked that the user may see them
     */
    public SprintOverviewDto getOverview(LocalDateTime now, Integer limitMonths, boolean dark, Set<UUID> sprintIds) {
        return createOverview(sprintRepository.findAllById(sprintIds), now, limitMonths, dark);
    }

    private SprintOverviewDto createOverview(List<SprintDAO> found, LocalDateTime now, Integer limitMonths, boolean dark) {
        // Ensure we operate on a modifiable list: repositories or tests may return immutable lists
        List<SprintDAO> sprints = new ArrayList<>(found);

        // sort by start date then id to get deterministic order
        sprints.sort(Comparator.comparing(SprintDAO::getStart, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(SprintDAO::getId));

        SprintOverviewDto dto = new SprintOverviewDto();
        dto.meta.now = now;
        dto.meta.calendarAxesZoom = properties.getCalendarAxes();
        KassandraProperties.SprintOverview zoomSettings = properties.getSprintOverview();
        dto.meta.zoomSettings.renderSprintEndDateAtDayWidth   = zoomSettings.getRenderSprintEndDateAtDayWidth();
        dto.meta.zoomSettings.renderSprintProgressAtDayWidth  = zoomSettings.getRenderSprintProgressAtDayWidth();
        dto.meta.zoomSettings.renderSprintStartDateAtDayWidth = zoomSettings.getRenderSprintStartDateAtDayWidth();
        dto.meta.zoomSettings.renderSprintStatusAtDayWidth    = zoomSettings.getRenderSprintStatusAtDayWidth();

        // find chart extents
        // Start with sensible defaults. Previously maxDate was initialized to 1900-01-01 which
        // produced an inverted range when no sprints existed (chartStart > chartEnd) and
        // caused the client-side time scale to collapse all ticks into a few pixels.
        LocalDate minDate = now.toLocalDate();
        LocalDate maxDate = LocalDate.parse("1900-01-01");

        for (SprintDAO s : sprints) {
            if (s.getStart() != null) {
                LocalDate sd = s.getStart().toLocalDate();
                if (sd.isBefore(minDate)) minDate = sd;
            }
            if (s.getEnd() != null) {
                LocalDate ed = s.getEnd().toLocalDate();
                if (ed.isAfter(maxDate)) maxDate = ed;
            }
        }

        // apply optional limitMonths: ensure first date not earlier than now - limit
        if (limitMonths != null) {
            LocalDate cutDay = DateUtil.addDay(now.toLocalDate(), -(limitMonths * 30));
            if (cutDay.isBefore(minDate)) {
                minDate = cutDay;
            }
        }

        // If no sprints were found the computed maxDate may still be the placeholder (1900-01-01)
        // or otherwise be before minDate. In that case provide a reasonable default range
        // so the frontend scale has a non-inverted domain (e.g. 6 months forward).
        if (maxDate.isBefore(minDate)) {
            maxDate = minDate.plusMonths(6);
        }

        dto.meta.chartStart = minDate.atStartOfDay();
        dto.meta.chartEnd   = maxDate.atStartOfDay();
        dto.meta.copyright  = Util.generateCopyrightString(ParameterOptions.getLocalNow());

        // compute lanes: reuse overlapping logic. Only consider sprints with both start and end for lane placement
        Map<Integer, List<SprintDAO>> projectScheduleList = new TreeMap<>();

        for (SprintDAO sprint : sprints) {
            // Accept sprints that have at least one temporal endpoint. If one endpoint is missing
            // we treat the sprint as a point-in-time (start==end) for placement and rendering so
            // it is visible in the overview. Sprints with neither start nor end are skipped.
            LocalDateTime sStart = sprint.getStart();
            LocalDateTime sEnd   = sprint.getEnd();
            if (sStart == null && sEnd == null) continue;
            if (sStart == null) sStart = sEnd;
            if (sEnd == null) sEnd = sStart;

            // visibility: include if end >= chartStart
            if (!sEnd.toLocalDate().isBefore(minDate)) {
                // Create a lightweight wrapper object with the inferred dates for lane placement
                final LocalDateTime fs = sStart;
                final LocalDateTime fe = sEnd;
                int laneId = findFirstFreeLane(projectScheduleList, new SprintDAO() {
                    @Override
                    public LocalDateTime getEnd() {
                        return fe;
                    }

                    // anonymous SprintDAO override to provide start/end for overlapping check
                    @Override
                    public LocalDateTime getStart() {
                        return fs;
                    }
                });
                if (laneId != -1) {
                    projectScheduleList.computeIfAbsent(laneId, k -> new ArrayList<>()).add(sprint);
                }
            }
        }

        dto.meta.laneCount = projectScheduleList.size();

        Map<UUID, Sprint> times = findTimes(sprints);

        // fill lanes in DTO
        for (int laneId : projectScheduleList.keySet()) {
            LaneDto lane = new LaneDto();
            lane.laneId = laneId;
            for (SprintDAO s : projectScheduleList.get(laneId)) {
                SprintDto sd = new SprintDto();
                sd.id   = s.getId();
                sd.key  = "S-" + s.getId();
                sd.name = s.getName();
                // Infer missing endpoints so the frontend always receives concrete start/end datetimes
                LocalDateTime sStart = s.getStart();
                LocalDateTime sEnd   = s.getEnd();
                if (sStart == null && sEnd != null) sStart = sEnd;
                if (sEnd == null && sStart != null) sEnd = sStart;
                sd.start    = sStart;
                sd.end      = sEnd;
                sd.status   = s.getStatus() == null ? null : s.getStatus().name();
                sd.hasGantt = s.getStart() != null && s.getEnd() != null; // preserve original hasGantt semantics
                sd.delay    = Boolean.FALSE; // frontend can compute delay if needed
                sd.color    = getStatusColorHex(s.getStatus());
                Sprint time = times.get(s.getId());
                sd.needsAttention = SprintMenuGroup.of(time, now).filter(group -> group == SprintMenuGroup.ATTENTION).isPresent();
                var estimated = DateUtil.add(time.getWorked(), time.getRemaining());
                sd.progress = estimated == null || estimated.isZero()
                        ? null
                        : ReportUtil.calculateProgress(time.getWorked(), estimated);
                lane.sprints.add(sd);
            }
            dto.lanes.add(lane);
        }

        // --- add all theme colors for the frontend using class-based ThemeDto
        try {
            Theme theme = dark ? darkTheme : lightTheme;
            dto.meta.theme = ThemeDto.fromTheme(theme);
        } catch (Exception ignored) {
            // non-fatal: if theme cannot be constructed, leave default empty ThemeDto
        }

        return dto;
    }

    /**
     * Copies the sprints and replaces the saved times by the logged times, so that the chart and the side menu agree.
     */
    private Map<UUID, Sprint> findTimes(List<SprintDAO> sprints) {
        Map<UUID, Sprint> times = new HashMap<>();
        for (SprintDAO dao : sprints) {
            Sprint sprint = new Sprint();
            sprint.setId(dao.getId());
            sprint.setName(dao.getName());
            sprint.setStatus(dao.getStatus());
            sprint.setStart(dao.getStart());
            sprint.setEnd(dao.getEnd());
            sprint.setWorked(dao.getWorked());
            sprint.setRemaining(dao.getRemaining());
            times.put(dao.getId(), sprint);
        }
        sprintTimeService.refreshTimes(new ArrayList<>(times.values()));
        return times;
    }

    private String getStatusColorHex(Status status) {
        Color color = switch (status) {
            case CREATED -> new Color(0x0, 0x0, 0x0, 0xa0);
            case STARTED -> new Color(0x1f, 0x8f, 0xff, 0x50);
            case CLOSED -> new Color(0x0, 0x0, 0x0, 0x20);
            default -> new Color(0x0, 0x0, 0x0, 0xa0);
        };
        return String.format("#%02x%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha());
    }

}
