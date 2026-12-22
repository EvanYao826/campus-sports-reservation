package com.campus.sports.vo;

import java.time.LocalDateTime;

public record UserNoticeVO(long id, Long activityId, String reservationNo, String venueName, LocalDateTime startTime,
                           LocalDateTime endTime, String kind, String reason, LocalDateTime createdAt, LocalDateTime readAt,
                           int revision) {}
