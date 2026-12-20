package com.campus.sports.vo;

import com.campus.sports.common.ReservationStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ReservationVO(String reservationNo, String name, LocalDateTime start, LocalDateTime endTime,
                        ReservationStatus status, LocalDateTime expireTime, String image, String location,
                        String student, int cancelMinutes, @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal amount,
                        @JsonInclude(JsonInclude.Include.NON_NULL) String paymentNo,
                        @JsonInclude(JsonInclude.Include.NON_NULL) String paymentStatus,
                        @JsonInclude(JsonInclude.Include.NON_NULL) String refundNo,
                        @JsonInclude(JsonInclude.Include.NON_NULL) String refundStatus,
                        @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal refundAmount,
                        @JsonInclude(JsonInclude.Include.NON_NULL) LocalDateTime refundedAt,
                        @JsonInclude(JsonInclude.Include.NON_NULL) String cancelReason,
                        @JsonInclude(JsonInclude.Include.NON_NULL) LocalDateTime checkinTime,
                        @JsonInclude(JsonInclude.Include.NON_NULL) String checkinMethod,
                        @JsonInclude(JsonInclude.Include.NON_NULL) Integer checkinRadius,
                        LocalDateTime checkinDeadline,
                        @JsonInclude(JsonInclude.Include.NON_NULL) Integer rating,
                        @JsonInclude(JsonInclude.Include.NON_NULL) String reviewContent,
                        @JsonInclude(JsonInclude.Include.NON_NULL) String visibility) {}
