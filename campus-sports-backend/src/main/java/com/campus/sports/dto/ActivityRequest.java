package com.campus.sports.dto;

import java.time.LocalDateTime;

public record ActivityRequest(String title, String sport, String organizer, String location,
                       LocalDateTime startTime, LocalDateTime endTime, int capacity, String description) {}
