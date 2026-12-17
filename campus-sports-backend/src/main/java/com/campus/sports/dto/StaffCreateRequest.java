package com.campus.sports.dto;

import java.util.List;

public record StaffCreateRequest(String username, String password, String role, List<Long> venueIds) {}
