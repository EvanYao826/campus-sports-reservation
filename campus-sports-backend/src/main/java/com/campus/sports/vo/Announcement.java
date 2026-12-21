package com.campus.sports.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record Announcement(Long id, String category, String title, String content, String cover,
                           boolean pinned, String status, LocalDateTime publishTime,
                           LocalDateTime expiresAt, int revision) {}
