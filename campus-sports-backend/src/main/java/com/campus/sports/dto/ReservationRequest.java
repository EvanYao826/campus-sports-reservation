package com.campus.sports.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ReservationRequest(long venueId, LocalDateTime start, int minutes, BigDecimal expectedAmount,
                                 Integer expectedPaymentMinutes, Integer expectedCancelMinutes,
                                 String expectedLocation, Integer expectedCheckinRevision) {}
