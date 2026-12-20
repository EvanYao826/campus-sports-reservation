package com.campus.sports.service;

import com.campus.sports.entity.PriceRule;
import com.campus.sports.entity.TimeBlock;
import com.campus.sports.mapper.VenueMapper;
import com.campus.sports.mapper.VenueReviewMapper;
import com.campus.sports.mapper.VenueSettingsMapper;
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

    private final VenueReviewMapper reviews;
    private final VenueSettingsMapper settings;

    public VenueService(VenueMapper venues, RoleService roles, VenueReviewMapper reviews, VenueSettingsMapper settings) {
        this.reviews = reviews;
        this.settings = settings;
        this.roles = roles;
        this.venues = venues;
    }

    @Transactional(readOnly = true)
    public VenueListVO browse(LocalDate date, Integer minutes, long user) {
        LocalDateTime time = now();
        var today = time.toLocalDate();
        var day = date == null ? today : date;
        if (day.isBefore(today) || day.isAfter(today.plusDays(30))
                || minutes != null && (minutes < 30 || minutes > 720 || minutes % 30 != 0)) {
            throw new ResponseStatusException(BAD_REQUEST, "请核对日期和时长");
        }
        if (minutes == null) return new VenueListVO(time, list(day, null, false, null));

        // 批量查询当天占用和价格。与选场弹窗共用同一时段计算器。
        var blocks = venues.blocks(null, user, day, day.plusDays(1), time);
        var byVenue = blocks.stream().collect(Collectors.groupingBy(TimeBlock::venueId));
        var mine = blocks.stream().filter(o -> user != 0 && o.userId() == user).toList();
        var prices = venues.prices(null, day).stream().collect(Collectors.groupingBy(PriceRule::venueId));
        return new VenueListVO(time, list(day, null, false, windows -> {
            var venue = windows.get(0);
            if (!"OPEN".equals(venue.status()) || venue.checkinRadius() == null) return "暂停预约";
            if (venue.opens() == null) return "当日休息";
            if (day.isAfter(today.plusDays(venue.advanceDays()))) return "未到可约日期";
            if (minutes < venue.minMinutes() || minutes > venue.maxMinutes()) return "时长不符";
            var occupied = new java.util.ArrayList<>(byVenue.getOrDefault(venue.id(), List.of()));
            mine.stream().filter(o -> o.venueId() != venue.id()).forEach(occupied::add);
            var calculator = new SlotCalculator(user, time, occupied, prices.getOrDefault(venue.id(), List.of()));
            var reasons = windows.stream().flatMap(w -> calculator.slots(w, day, minutes).stream())
                    .filter(s -> s.start().isAfter(time)).map(SlotVO::reason).collect(Collectors.toSet());
            if (reasons.contains(null)) return "可预约";
            if (reasons.size() == 1) return reasons.iterator().next();
            return "暂无可约时段";
        }));
    }

    public List<VenueDayVO> managed(MemberVO actor) {
        roles.require(actor, "VENUE_VIEW");
        return list(now().toLocalDate(), actor.manager() ? actor.id() : null, true, null);
    }

    private List<VenueDayVO> list(LocalDate day, Long manager, boolean managed,
                                  java.util.function.Function<List<VenueVO>, String> availability) {
        var staffed = managed && manager == null ? venues.staffed() : null;
        var scores = reviews.scores(managed, manager).stream().collect(Collectors.toMap(VenueReviewMapper.Score::venueId, s -> s));
        return venues.list(day, day.getDayOfWeek().getValue(), null, manager).stream()
                .collect(Collectors.groupingBy(VenueVO::id, LinkedHashMap::new, Collectors.toList()))
                .values().stream().map(w -> VenueDayVO.from(w, scores.get(w.get(0).id()),
                        staffed == null ? null : staffed.contains(w.get(0).id()),
                        availability == null ? null : availability.apply(w))).toList();
    }

    @Transactional
    public void changeOpening(MemberVO actor, long id, Boolean open) {
        roles.lockAccess(actor);
        roles.require(actor, "VENUE_OPEN");
        if (actor.manager() && !settings.assigned(actor.id(), id)) {
            throw new ResponseStatusException(FORBIDDEN, "未获授权管理该场地");
        }
        if (open == null) throw new ResponseStatusException(BAD_REQUEST, "请指定场地开放状态");
        if (venues.lock(id) == null) throw new ResponseStatusException(NOT_FOUND, "场地不存在");
        if (open && !venues.hasArea(id)) throw new ResponseStatusException(CONFLICT, "请先配置签到范围");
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

    public record Reviews(List<VenueReviewMapper.Distribution> distribution,
                          List<VenueReviewMapper.Comment> items) {}

    @Transactional(readOnly = true)
    public Reviews reviews(MemberVO actor, long id, int rating, int page) {
        if (rating < 0 || rating > 5 || page < 1) throw new ResponseStatusException(BAD_REQUEST, "请核对星级与页码");
        if (actor != null) {
            roles.require(actor, "VENUE_VIEW");
            if (actor.manager() && !settings.assigned(actor.id(), id)) {
                throw new ResponseStatusException(FORBIDDEN, "场地不在管理范围内");
            }
        }
        if (settings.details(id) == null) throw new ResponseStatusException(NOT_FOUND, "场地不存在");
        return new Reviews(reviews.distribution(id, actor != null), reviews.comments(id, actor != null, rating, (page-1L)*10));
    }
}
