package com.campus.sports.controller;

import com.campus.sports.mapper.AttendanceMapper;
import com.campus.sports.service.AccountService;
import com.campus.sports.service.AttendanceService;
import com.fasterxml.jackson.databind.JsonNode;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api")
public class AttendanceController {
    private final AccountService accounts;
    private final AttendanceService attendance;

    public AttendanceController(AccountService accounts, AttendanceService attendance) {
        this.accounts = accounts;
        this.attendance = attendance;
    }

    @PutMapping("/admin/reservations/{no}/checkin")
    AttendanceMapper.Checkin checkin(Principal principal, @PathVariable String no) {
        return attendance.checkin(accounts.current(principal), no);
    }

    record Verification(String result) {}

    @PutMapping("/admin/reservations/{no}/attendance")
    @ResponseStatus(NO_CONTENT)
    void verify(Principal principal, @PathVariable String no, @RequestBody Verification input) {
        attendance.verify(accounts.current(principal), no, input.result());
    }

    @PostMapping("/reservations/{no}/reviews")
    @ResponseStatus(CREATED)
    void review(Principal principal, @PathVariable String no, @RequestBody JsonNode input) {
        var rating = input.path("rating");
        if (!rating.isIntegralNumber() || !rating.canConvertToInt()
                || (input.has("content") && !input.get("content").isTextual())) {
            throw new ResponseStatusException(BAD_REQUEST, "评分须为整数，评价须为文字");
        }
        String visibility = input.path("visibility").asText("PRIVATE");
        if (!java.util.Set.of("VENUE", "PRIVATE", "PUBLIC").contains(visibility)) {
            throw new ResponseStatusException(BAD_REQUEST, "请确认评价可见范围");
        }
        attendance.review(accounts.current(principal), no, rating.intValue(), input.path("content").asText(""), visibility);
    }

    record Correction(String expectedStatus, String reason) {}

    @PutMapping("/admin/reservations/{no}/correction")
    @ResponseStatus(NO_CONTENT)
    void correct(Principal principal, @PathVariable String no, @RequestBody Correction input) {
        attendance.correct(accounts.current(principal), no, input.expectedStatus(), input.reason());
    }

    private static double number(JsonNode input, String field, double limit) {
        var value = input.path(field);
        if (!value.isNumber() || !Double.isFinite(value.doubleValue()) || Math.abs(value.doubleValue()) > limit) {
            throw new ResponseStatusException(BAD_REQUEST, "请提供有效的经纬度和定位精度");
        }
        return value.doubleValue();
    }

    @PutMapping("/reservations/{no}/checkin")
    AttendanceService.Receipt locate(Principal principal, @PathVariable String no, @RequestBody JsonNode input) {
        double accuracy = number(input, "accuracy", Double.MAX_VALUE);
        if (accuracy <= 0) throw new ResponseStatusException(BAD_REQUEST, "无法确定定位精度，请重新定位");
        return attendance.locate(accounts.current(principal), no, new AttendanceService.Position(
                number(input, "latitude", 90), number(input, "longitude", 180), accuracy));
    }

    @GetMapping("/admin/venues/{id}/checkin-area")
    AttendanceMapper.Area area(Principal principal, @PathVariable long id) {
        return attendance.area(accounts.current(principal), id);
    }

    @GetMapping("/admin/venues/{id}/checkin-area/settings")
    AttendanceService.Settings settings(Principal principal, @PathVariable long id) {
        return attendance.settings(accounts.current(principal), id);
    }

    @PutMapping("/admin/venues/checkin-areas")
    @ResponseStatus(NO_CONTENT)
    void batch(Principal principal, @RequestBody JsonNode input) {
        var ids = input.path("venueIds");
        if (!ids.isArray()) throw new ResponseStatusException(BAD_REQUEST, "请选择场地");
        var venues = new java.util.ArrayList<Long>();
        for (var id : ids) {
            if (!id.isIntegralNumber() || !id.canConvertToLong()) {
                throw new ResponseStatusException(BAD_REQUEST, "无效的场地编号");
            }
            venues.add(id.longValue());
        }
        attendance.batch(accounts.current(principal), venues, parseArea(input));
    }

    @PutMapping("/admin/venues/{id}/checkin-area")
    @ResponseStatus(NO_CONTENT)
    void setArea(Principal principal, @PathVariable long id, @RequestBody JsonNode input) {
        var revision = input.path("revision");
        if (input.has("revision") && (!revision.isIntegralNumber() || !revision.canConvertToInt())) {
            throw new ResponseStatusException(BAD_REQUEST, "无效的配置版本");
        }
        attendance.setArea(accounts.current(principal), id, parseArea(input),
                input.has("revision") ? revision.intValue() : null);
    }

    private AttendanceMapper.Area parseArea(JsonNode input) {
        var radius = input.path("radius");
        if (!radius.isIntegralNumber() || !radius.canConvertToInt()) {
            throw new ResponseStatusException(BAD_REQUEST, "签到半径须为整数");
        }
        return new AttendanceMapper.Area(
                number(input, "latitude", 90), number(input, "longitude", 180), radius.intValue());
    }

    @DeleteMapping("/admin/venues/{id}/checkin-area")
    @ResponseStatus(NO_CONTENT)
    void disableArea(Principal principal, @PathVariable long id, @RequestParam(required=false) Integer revision) {
        attendance.setArea(accounts.current(principal), id, null, revision);
    }
}
