package com.campus.sports.service;

import com.campus.sports.mapper.VenueMapper;
import com.campus.sports.vo.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.utils.CampusTime.now;
import static org.springframework.http.HttpStatus.*;

@Service
public class VenueService {
    private final VenueMapper venues;
    private final RoleService roles;

    public VenueService(VenueMapper venues, RoleService roles) {
        this.roles = roles;
        this.venues = venues;
    }

    public VenueListVO today() {
        LocalDateTime time = now();
        return new VenueListVO(time, list(time.toLocalDate(), null));
    }

    public List<VenueDayVO> managed(MemberVO actor) {
        roles.require(actor, "VENUE_VIEW");
        return list(now().toLocalDate(), actor.manager() ? actor.id() : null);
    }

    private List<VenueDayVO> list(LocalDate day, Long manager) {
        return venues.list(day, day.getDayOfWeek().getValue(), null, manager).stream()
                .collect(Collectors.groupingBy(VenueVO::id, LinkedHashMap::new, Collectors.toList()))
                .values().stream().map(VenueDayVO::from).toList();
    }

    public void changeOpening(MemberVO actor, long id, Boolean open) {
        roles.require(actor, "VENUE_OPEN");
        if (open == null) throw new ResponseStatusException(BAD_REQUEST, "请指定场地开放状态");
        if (venues.changeStatus(id, open ? "OPEN" : "CLOSED", actor.manager() ? actor.id() : null) != 1) {
            if (actor.manager()) throw new ResponseStatusException(FORBIDDEN, "未获授权管理该场地");
            throw new ResponseStatusException(NOT_FOUND, "场地不存在");
        }
    }

    @Transactional(readOnly = true)
    public ScheduleVO availability(long id, long user, LocalDate day, int minutes, LocalDateTime time) {
        LocalDate today = time.toLocalDate();
        if (day.isBefore(today) || day.isAfter(today.plusDays(30))) {
            throw new ResponseStatusException(BAD_REQUEST, "日期超出预约范围");
        }
        var windows = venues.list(day, day.getDayOfWeek().getValue(), id, null);
        if (windows.isEmpty()) throw new ResponseStatusException(NOT_FOUND, "场地不存在");
        var venue = windows.get(0);
        if (day.isAfter(today.plusDays(venue.advanceDays())) || minutes < venue.minMinutes()
                || minutes > venue.maxMinutes() || minutes % 30 != 0) {
            throw new ResponseStatusException(BAD_REQUEST, "日期或时长超出预约范围");
        }
        if (venue.opens() == null) return new ScheduleVO(venue, List.of());
        var blocks = venues.blocks(id, user, day, day.plusDays(1), time);
        var prices = venues.prices(id, day);
        var calculator = new SlotCalculator(user, time, blocks, prices);
        var slots = windows.stream().flatMap(window -> calculator.slots(window, day, minutes).stream()).toList();
        return new ScheduleVO(venue, slots);
    }
}
