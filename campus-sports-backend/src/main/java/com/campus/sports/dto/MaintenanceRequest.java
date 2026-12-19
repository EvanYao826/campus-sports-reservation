package com.campus.sports.dto;

import java.time.LocalDateTime;

public record MaintenanceRequest(long venueId, LocalDateTime startTime, LocalDateTime endTime,
                                 String reason, boolean immediate, Long replaceId, String previewKey) {}
