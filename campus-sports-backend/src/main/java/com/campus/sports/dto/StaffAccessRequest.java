package com.campus.sports.dto;

import java.util.List;

public record StaffAccessRequest(String role, List<Long> venueIds) {}
