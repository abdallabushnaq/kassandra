package de.bushnaq.abdalla.kassandra.service;

import de.bushnaq.abdalla.kassandra.config.KassandraProperties;
import de.bushnaq.abdalla.kassandra.dao.SprintDAO;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.repository.SprintRepository;
import de.bushnaq.abdalla.kassandra.rest.dto.overview.SprintOverviewDto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class SprintsOverviewServiceTest {

    @Mock
    AclSecurityService     aclSecurityService;
    @InjectMocks
    SprintsOverviewService service;
    @Mock
    KassandraProperties properties;
    @Mock
    SprintRepository       sprintRepository;
    @Mock
    SprintTimeService      sprintTimeService;

    @BeforeEach
    void setUp() {
        // set admin auth so ACL checks are bypassed
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", "", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testLaneAssignment() {
        SprintDAO a = new SprintDAO();
        a.setId(UUID.randomUUID());
        a.setName("A");
        a.setStart(LocalDateTime.of(2026, 5, 1, 9, 0));
        a.setEnd(LocalDateTime.of(2026, 5, 10, 17, 0));
        a.setStatus(Status.STARTED);
        a.setWorked(Duration.ofHours(2));
        a.setRemaining(Duration.ofHours(6));

        SprintDAO b = new SprintDAO();
        b.setId(UUID.randomUUID());
        b.setName("B");
        b.setStart(LocalDateTime.of(2026, 5, 5, 9, 0));
        b.setEnd(LocalDateTime.of(2026, 5, 15, 17, 0));
        b.setStatus(Status.STARTED);

        when(sprintRepository.findAll()).thenReturn(List.of(a, b));
        KassandraProperties.SprintOverview zoomSettings = new KassandraProperties.SprintOverview();
        zoomSettings.setRenderSprintEndDateAtDayWidth(9);
        zoomSettings.setRenderSprintProgressAtDayWidth(10);
        zoomSettings.setRenderSprintStartDateAtDayWidth(11);
        zoomSettings.setRenderSprintStatusAtDayWidth(12);
        when(properties.getSprintOverview()).thenReturn(zoomSettings);
        KassandraProperties.CalendarAxes calendarAxesZoom = new KassandraProperties.CalendarAxes();
        calendarAxesZoom.setDayOfMonthMinDayWidth(20.5);
        calendarAxesZoom.setDayOfWeekMinDayWidth(16.5);
        calendarAxesZoom.setMonthMinDayWidth(2.5);
        calendarAxesZoom.setWeekMinDayWidth(3.5);
        when(properties.getCalendarAxes()).thenReturn(calendarAxesZoom);

        SprintOverviewDto dto = service.getOverview(LocalDateTime.of(2026, 6, 6, 0, 0), null, true);

        // overlapping sprints should be assigned to different lanes
        assertEquals(2, dto.lanes.size());
        // lane 0 should contain first sprint
        assertEquals(1, dto.lanes.get(0).sprints.size());
        assertEquals(0.25, dto.lanes.get(0).sprints.get(0).progress, 0.0001);
        assertEquals(11, dto.meta.zoomSettings.renderSprintStartDateAtDayWidth);
        assertEquals(9, dto.meta.zoomSettings.renderSprintEndDateAtDayWidth);
        assertEquals(10, dto.meta.zoomSettings.renderSprintProgressAtDayWidth);
        assertEquals(12, dto.meta.zoomSettings.renderSprintStatusAtDayWidth);
        assertEquals(calendarAxesZoom, dto.meta.calendarAxesZoom);
        assertTrue(dto.lanes.get(0).sprints.get(0).needsAttention, "the planned end of A has passed");
        assertTrue(dto.lanes.get(1).sprints.get(0).needsAttention, "the planned end of B has passed");
    }

    /**
     * A user only gets the sprints of the features that the user may see.
     */
    @Test
    void hidesSprintsWithoutAccess() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user", "", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        SprintDAO visible = createSprint("Visible");
        SprintDAO hidden  = createSprint("Hidden");
        when(sprintRepository.findAll()).thenReturn(List.of(visible, hidden));
        when(aclSecurityService.hasFeatureAccess(visible.getFeatureId())).thenReturn(true);
        when(aclSecurityService.hasFeatureAccess(hidden.getFeatureId())).thenReturn(false);
        when(properties.getSprintOverview()).thenReturn(new KassandraProperties.SprintOverview());

        SprintOverviewDto dto = service.getOverview(LocalDateTime.of(2026, 6, 6, 0, 0), null, false);
        assertEquals(List.of("Visible"), dto.lanes.stream().flatMap(lane -> lane.sprints.stream()).map(sprint -> sprint.name).toList());
    }

    private static SprintDAO createSprint(String name) {
        SprintDAO sprint = new SprintDAO();
        sprint.setId(UUID.randomUUID());
        sprint.setFeatureId(UUID.randomUUID());
        sprint.setName(name);
        sprint.setStatus(Status.CREATED);
        sprint.setStart(LocalDateTime.of(2026, 6, 1, 8, 0));
        sprint.setEnd(LocalDateTime.of(2026, 6, 20, 17, 0));
        return sprint;
    }
}
