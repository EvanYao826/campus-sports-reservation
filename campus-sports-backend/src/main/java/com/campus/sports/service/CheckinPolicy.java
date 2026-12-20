package com.campus.sports.service;

import com.campus.sports.mapper.AttendanceMapper;
import java.util.Arrays;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.CONFLICT;

@Component
public class CheckinPolicy {
    private final boolean demo;

    public CheckinPolicy(Environment environment) {
        // 只有单独启用 demo 时才允许粗略定位。混合配置和未设置环境一律严格校验。
        demo = Arrays.equals(environment.getActiveProfiles(), new String[]{"demo"});
    }

    public boolean demo() {
        return demo;
    }

    int validate(AttendanceMapper.Area area, AttendanceService.Position position) {
        if (area == null || area.radius() == null) {
            throw new ResponseStatusException(CONFLICT, "场地尚未开放定位签到");
        }
        if (!demo && position.accuracy() > area.radius()) {
            throw new ResponseStatusException(CONFLICT,
                    "定位精度不足，要求 " + area.radius() + " 米以内，请开启精确定位后重试");
        }
        double distance = meters(area.latitude(), area.longitude(), position.latitude(), position.longitude());
        if (distance > area.radius()) {
            throw new ResponseStatusException(CONFLICT,
                    "超出签到范围，请到场地 " + area.radius() + " 米内重试");
        }
        return (int) Math.round(distance);
    }

    static double meters(double lat1, double lon1, double lat2, double lon2) {
        double y = Math.sin(Math.toRadians(lat2 - lat1) / 2);
        double x = Math.sin(Math.toRadians(lon2 - lon1) / 2);
        double a = y*y + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * x*x;
        return 12_742_000 * Math.asin(Math.sqrt(Math.min(1, a)));
    }
}
