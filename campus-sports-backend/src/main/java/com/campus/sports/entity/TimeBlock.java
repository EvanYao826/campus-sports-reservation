package com.campus.sports.entity;

import java.time.LocalDateTime;

public record TimeBlock(long venueId, long userId, LocalDateTime startTime, LocalDateTime endTime) {}
