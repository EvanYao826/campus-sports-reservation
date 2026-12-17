package com.campus.sports.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;

public record AdminUserVO(@JsonFormat(shape = JsonFormat.Shape.STRING) long id, String username, String role, String status,
                          String studentNo, String college, String grade, LocalDateTime createdAt, int venueCount) {}
