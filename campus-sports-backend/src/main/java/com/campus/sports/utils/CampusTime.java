package com.campus.sports.utils;

import java.time.LocalDateTime;
import java.time.ZoneId;

public final class CampusTime {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private CampusTime() {}

    public static LocalDateTime now() {
        return LocalDateTime.now(ZONE).withNano(0);
    }
}
