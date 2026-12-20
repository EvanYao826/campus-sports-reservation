package com.campus.sports.vo;

import java.time.LocalDateTime;

public record ActivityVO(long id, String title, String sport, String organizer, String leader, String location,
                           LocalDateTime startTime, LocalDateTime endTime, int capacity, String description,
                           String status, LocalDateTime createdAt, String applicantName, String reviewReason,
                           LocalDateTime reviewedAt, int count, boolean joined, boolean mine, String changeReason, int revision) {}
