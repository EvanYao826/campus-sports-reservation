package com.campus.sports.service;

import com.campus.sports.mapper.VenueMapper;
import com.campus.sports.vo.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.utils.CampusTime.now;
import static org.springframework.http.HttpStatus.*;

@Service
public class VenueService {
    private static final Set<Integer> DURATIONS = Set.of(60, 90, 120);
    private final VenueMapper venues;

    public VenueService(VenueMapper venues) {
        this.venues = venues;
    }

    public VenueListVO today() {
        LocalDateTime time = now();
        return new VenueListVO(time, list(time.toLocalDate(), null, null));
    }

    public List<VenueVO> managed(MemberVO actor) {
        if (!actor.manager() && !actor.admin()) throw new ResponseStatusException(FORBIDDEN, "无场地管理权限");
        return list(now().toLocalDate(), null, actor.manager() ? actor.id() : null);
    }

    private List<VenueVO> list(LocalDate day, Long venue, Long manager) {
        return venues.list(day, day.getDayOfWeek().getValue(), venue, manager);
    }

    public void changeOpening(MemberVO actor, long id, Boolean open) {
        if (!actor.admin()) throw new ResponseStatusException(FORBIDDEN, "仅系统管理员可更改场地开放状态");
        if (open == null) throw new ResponseStatusException(BAD_REQUEST, "请指定场地开放状态");
        if (venues.changeStatus(id, open ? "OPEN" : "CLOSED") != 1) {
            throw new ResponseStatusException(NOT_FOUND, "场地不存在");
        }
    }

    public ScheduleVO availability(long id, long user, LocalDate day, int minutes, LocalDateTime time) {
        LocalDate today = time.toLocalDate();
        if (day.isBefore(today) || day.isAfter(today.plusDays(7)) || !DURATIONS.contains(minutes)) {
            throw new ResponseStatusException(BAD_REQUEST, "日期或时长超出预约范围");
        }
        var windows = list(day, id, null);
        if (windows.isEmpty()) throw new ResponseStatusException(NOT_FOUND, "场地当天未开放");
        var blocks = venues.blocks(id, user, day, day.plusDays(1), time);
        var prices = venues.prices(id, day);
        var calculator = new SlotCalculator(user, time, blocks, prices);
        var slots = windows.stream().flatMap(window -> calculator.slots(window, day, minutes).stream()).toList();
        return new ScheduleVO(windows.get(0), slots);
    }
}
