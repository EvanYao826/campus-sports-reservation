package com.campus.sports.dto;

import com.campus.sports.common.ReservationStatus;

public record AdminCancellation(ReservationStatus expectedStatus, String reason, String refund, boolean simulateFailure) {}
