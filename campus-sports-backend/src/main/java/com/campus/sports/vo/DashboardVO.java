package com.campus.sports.vo;

import java.time.LocalDateTime;
import java.util.List;

public record DashboardVO(List<String> permissions, Long venueCount, Long openVenues, Long orderCount,
                          Long todayConfirmed, Long pendingPayments, Long students, Long staff, Long pendingActivities,
                          LocalDateTime updatedAt, DashboardReport report) {}
