package com.campus.sports.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AdminOrder(String reservationNo, String name, String location, String image, String student, String username,
                         LocalDateTime startTime, LocalDateTime endTime, LocalDateTime createdAt, String status,
                         String cancelReason, LocalDateTime expireTime, BigDecimal amount, String paymentNo,
                         String paymentStatus, LocalDateTime paymentCreatedAt, LocalDateTime paidAt, String refundNo,
                         String refundStatus, BigDecimal refundAmount, LocalDateTime refundCreatedAt,
                         LocalDateTime refundedAt, String refundReason, LocalDateTime checkinTime,
                         String checkinMethod, Integer distanceMeters, String attendance) {
    public record Attempt(String paymentNo, BigDecimal amount, String status, LocalDateTime createdAt,
                          LocalDateTime paidAt, LocalDateTime updatedAt) {}
    public record Event(String action, String actor, String reason, LocalDateTime occurredAt) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Detail(AdminOrder order, List<Attempt> payments, List<Event> events,
                         boolean canCancel, boolean canRetry, boolean demo, boolean canManageAttendance) {}
}
