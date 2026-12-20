package com.campus.sports.service;

import com.campus.sports.dto.MaintenanceRequest;
import com.campus.sports.entity.Reservation;
import com.campus.sports.mapper.*;
import com.campus.sports.vo.MaintenanceVO;
import com.campus.sports.vo.MaintenanceVO.*;
import com.campus.sports.vo.MemberVO;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.common.ReservationStatus.*;
import static com.campus.sports.utils.CampusTime.now;
import static org.springframework.http.HttpStatus.*;

@Service
public class MaintenanceService {
    private final MaintenanceMapper plans;
    private final VenueMapper venues;
    private final VenueSettingsMapper settings;
    private final RoleService roles;
    private final ReservationLifecycleService lifecycle;
    private final UserNoticeService notices;
    private final ApplicationEventPublisher events;

    public MaintenanceService(MaintenanceMapper plans, VenueMapper venues, VenueSettingsMapper settings,
                              RoleService roles, ReservationLifecycleService lifecycle, UserNoticeService notices,
                              ApplicationEventPublisher events) {
        this.plans = plans;
        this.venues = venues;
        this.settings = settings;
        this.roles = roles;
        this.lifecycle = lifecycle;
        this.notices = notices;
        this.events = events;
    }

    public List<MaintenanceVO> list(MemberVO actor) {
        roles.require(actor, "VENUE_MAINTAIN");
        return plans.list(actor.manager() ? actor.id() : null, now());
    }

    private void authorize(MemberVO actor, long venue, boolean write) {
        if (write) roles.lockAccess(actor);
        roles.require(actor, "VENUE_MAINTAIN");
        if (actor.manager() && !settings.assigned(actor.id(), venue)) {
            throw new ResponseStatusException(FORBIDDEN, "无权维护该场地");
        }
        if (write ? venues.lock(venue) == null : settings.details(venue) == null) {
            throw new ResponseStatusException(NOT_FOUND, "场地不存在");
        }
    }

    private record Impact(LocalDateTime start, List<Reservation> orders, Preview preview) {}

    private Impact inspect(MemberVO actor, MaintenanceRequest input, boolean write) {
        long venue = input.venueId();
        authorize(actor, venue, write);
        var time = now();
        var start = input.immediate() ? time : input.startTime();
        var end = input.endTime();
        if (start == null || end == null || start.isBefore(time) || !start.isBefore(end)
                || end.getYear() > 9999 || start.getNano() != 0 || end.getNano() != 0) {
            throw new ResponseStatusException(BAD_REQUEST, "请选择未来时段或立即开始，结束时间须晚于开始时间");
        }
        if (input.reason() == null || input.reason().isBlank() || input.reason().strip().length() > 255) {
            throw new ResponseStatusException(BAD_REQUEST, "请填写 1–255 字维护原因");
        }
        if (input.replaceId() != null && !plans.editable(input.replaceId(), venue, time)) {
            throw new ResponseStatusException(CONFLICT, "只能修改本场地尚未开始的有效计划");
        }
        if (plans.overlaps(venue, start, end, input.replaceId())) {
            throw new ResponseStatusException(CONFLICT, "与已有维护时段重叠，请刷新后调整");
        }
        var orders = plans.intersecting(venue, start, end);
        // 场地锁已阻止新预约。按主键依次复查，避免通过状态索引加锁与付款更新状态互相等待。
        if (write) orders = orders.stream().map(o -> plans.lockOrder(o.id)).toList();
        var checkedAt = now();
        if (write) orders.forEach(order -> lifecycle.expireIfDue(order, checkedAt));
        orders = orders.stream().filter(o -> o.status == CONFIRMED ||
                (o.status == PENDING_PAYMENT && o.expireTime.isAfter(checkedAt))).toList();
        if (orders.stream().anyMatch(o -> !o.startTime.isAfter(checkedAt)) || plans.checkedIn(venue, start, end)) {
            throw new ResponseStatusException(CONFLICT, "涉及已开场或已签到的预约，请先人工核实并调整维护时段");
        }

        // 仅用于发现过期预览。同笔订单付款不改变影响范围，以持锁时的实际状态处理。
        String snapshot = venue + "|" + (input.immediate() ? "now" : start) + "|" + end + "|"
                + input.replaceId() + "|" + plans.latest(venue) + "|" + orders.stream().map(o -> o.reservationNo).toList()
                + "|" + input.reason().strip();
        String key = UUID.nameUUIDFromBytes(snapshot.getBytes(StandardCharsets.UTF_8)).toString();
        long unpaid = orders.stream().filter(o -> o.status == PENDING_PAYMENT).count();
        var paid = orders.stream().filter(o -> o.status == CONFIRMED && o.amount.signum() > 0).toList();
        var total = roles.permissions(actor).contains("FINANCE_VIEW")
                ? paid.stream().map(o -> o.amount).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add) : null;
        return new Impact(start, orders, new Preview(orders.size(), key, orders.size() - unpaid - paid.size(),
                unpaid, paid.size(), total));
    }

    @Transactional(readOnly = true)
    public Preview preview(MemberVO actor, MaintenanceRequest input) {
        return inspect(actor, input, false).preview();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Created save(MemberVO actor, MaintenanceRequest input) {
        var impact = inspect(actor, input, true);
        if (!impact.preview().previewKey().equals(input.previewKey())) {
            throw new ResponseStatusException(CONFLICT, "计划或受影响的预约已变化，请重新预览");
        }
        var time = now();
        if (input.replaceId() != null) {
            if (!plans.editable(input.replaceId(), input.venueId(), time)) {
                throw new ResponseStatusException(CONFLICT, "原计划已开始，请刷新");
            }
            revokeLocked(input.replaceId(), actor.id(), time);
        }
        String reason = input.reason().strip();
        plans.create(input.venueId(), actor.id(), impact.start(), input.endTime(), reason, time, input.replaceId());
        long id = plans.createdId();
        for (var order : impact.orders()) {
            var result = lifecycle.cancelForMaintenance(actor, order, reason);
            notices.notifyCancellation(id, order);
            if (result.refundNo() != null) {
                events.publishEvent(new CancellationService.MaintenanceRefund(result.refundNo()));
            }
        }
        return new Created(id, impact.orders().size());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void revoke(MemberVO actor, long id) {
        Long venue = plans.venue(id);
        if (venue == null) throw new ResponseStatusException(NOT_FOUND, "维护计划不存在");
        authorize(actor, venue, true);
        revokeLocked(id, actor.id(), now());
    }

    private void revokeLocked(long id, long actor, LocalDateTime time) {
        if (plans.revoke(id, actor, time) != 1) {
            throw new ResponseStatusException(CONFLICT, "计划已结束或已撤销，请刷新");
        }
    }
}
