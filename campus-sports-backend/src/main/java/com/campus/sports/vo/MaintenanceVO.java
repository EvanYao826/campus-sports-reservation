package com.campus.sports.vo;

import java.time.LocalDateTime;

public record MaintenanceVO(long id, long venueId, String venueName, LocalDateTime startTime, LocalDateTime endTime,
                            String reason, String status, String operator, LocalDateTime createdAt, int affected,
                            Long replacesId, String revokedBy, LocalDateTime revokedAt) {
    public record Preview(int affected, String previewKey) {}
    public record Created(long id, int affected) {}
}
