package com.campus.sports.dto;

import java.time.LocalDateTime;

public record ActivityChange(Integer revision, String action, String reason,
                             String location, LocalDateTime startTime, LocalDateTime endTime) {}
