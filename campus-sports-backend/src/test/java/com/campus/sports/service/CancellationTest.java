package com.campus.sports.service;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CancellationTest {
    private final LocalDateTime start = LocalDateTime.of(2026, 12, 20, 12, 0);

    @Test
    void includesExactDeadline() {
        assertTrue(ReservationLifecycleService.canCancel(start.minusHours(2), start, 120));
        assertFalse(ReservationLifecycleService.canCancel(start.minusHours(2).plusSeconds(1), start, 120));
    }

    @Test
    void zeroAdvanceStillRequiresFutureSlot() {
        assertTrue(ReservationLifecycleService.canCancel(start.minusSeconds(1), start, 0));
        assertFalse(ReservationLifecycleService.canCancel(start, start, 0));
    }
}
