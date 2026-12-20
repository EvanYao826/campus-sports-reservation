package com.campus.sports.service;

import com.campus.sports.common.ReservationStatus;
import com.campus.sports.entity.Reservation;
import com.campus.sports.mapper.AttendanceMapper;
import java.time.LocalDateTime;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.server.ResponseStatusException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AttendanceTest {
    private final Reservation order = new Reservation();

    AttendanceTest() {
        order.startTime = LocalDateTime.of(2026, 12, 20, 14, 0);
        order.endTime = order.startTime.plusHours(1);
        order.status = ReservationStatus.CONFIRMED;
    }

    @Test
    void includesStartButExcludesEnd() {
        assertFalse(AttendanceService.inSession(order, order.startTime.minusMinutes(15).minusSeconds(1)));
        assertTrue(AttendanceService.inSession(order, order.startTime.minusMinutes(15)));
        assertTrue(AttendanceService.inSession(order, order.startTime));
        assertTrue(AttendanceService.inSession(order, order.endTime.minusSeconds(1)));
        assertFalse(AttendanceService.inSession(order, order.endTime));
    }

    @Test
    void selfServiceAndManualWindowsAreDifferent() {
        order.checkinDeadline = order.startTime.plusMinutes(15);
        assertFalse(AttendanceService.selfService(order, order.startTime.minusMinutes(15).minusSeconds(1)));
        assertTrue(AttendanceService.selfService(order, order.startTime.minusMinutes(15)));
        assertTrue(AttendanceService.selfService(order, order.checkinDeadline.minusSeconds(1)));
        assertFalse(AttendanceService.selfService(order, order.checkinDeadline));
        assertTrue(AttendanceService.inSession(order, order.checkinDeadline));
        order.checkinDeadline = order.endTime;
        assertTrue(AttendanceService.selfService(order, order.endTime.minusSeconds(1)));
        assertFalse(AttendanceService.selfService(order, order.endTime));
    }

    @Test
    void onlyConfirmedCanCheckIn() {
        for (var state : ReservationStatus.values()) {
            order.status = state;
            assertEquals(state == ReservationStatus.CONFIRMED, AttendanceService.inSession(order, order.startTime));
        }
    }

    @Test
    void measuresDistanceBeforeRounding() {
        assertEquals(0, CheckinPolicy.meters(31, 121, 31, 121));
        assertEquals(111.195, CheckinPolicy.meters(0, 0, 0.001, 0), 0.001);
        assertEquals(55.597, CheckinPolicy.meters(60, 0, 60, 0.001), 0.001);
        assertTrue(CheckinPolicy.meters(0, 0, 0, 0.0009) > 100);
    }

    private CheckinPolicy policy(String... profiles) {
        var environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        return new CheckinPolicy(environment);
    }

    @Test
    void onlyDemoAcceptsCoarseLocationAtCenter() {
        var area = new AttendanceMapper.Area(31.2, 121.4, 100);
        var coarse = new AttendanceService.Position(31.2, 121.4, 2500);
        assertEquals(0, policy("demo").validate(area, coarse));
        for (var strict : new CheckinPolicy[]{policy(), policy("prod"), policy("demo", "prod")}) {
            assertFalse(strict.demo());
            assertThrows(ResponseStatusException.class, () -> strict.validate(area, coarse));
            assertEquals(0, strict.validate(area, new AttendanceService.Position(31.2, 121.4, 100)));
        }
    }

    @Test
    void allEnvironmentsRejectOutOfRangeOrUnconfiguredLocations() {
        var area = new AttendanceMapper.Area(31.2, 121.4, 100);
        for (var mode : new CheckinPolicy[]{policy("demo"), policy("prod")}) {
            for (double accuracy : new double[]{10, 2500}) {
                var outside = new AttendanceService.Position(31.2009, 121.4, accuracy);
                assertThrows(ResponseStatusException.class, () -> mode.validate(area, outside));
                assertThrows(ResponseStatusException.class, () -> mode.validate(null, outside));
            }
        }
    }
}
