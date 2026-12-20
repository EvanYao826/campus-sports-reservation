package com.campus.sports.service;

import com.campus.sports.entity.Reservation;
import com.campus.sports.mapper.AttendanceMapper;
import com.campus.sports.mapper.ReservationMapper;
import com.campus.sports.mapper.UserNoticeMapper;
import com.campus.sports.mapper.VenueSettingsMapper;
import com.campus.sports.vo.MemberVO;
import java.time.LocalDateTime;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.common.ReservationStatus.*;
import static com.campus.sports.utils.CampusTime.now;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class AttendanceService {
    private final ReservationMapper reservations;
    private final AttendanceMapper attendance;
    private final UserNoticeMapper notices;
    private final RoleService roles;
    private final VenueSettingsMapper venues;
    private final CheckinPolicy policy;

    public AttendanceService(ReservationMapper reservations, AttendanceMapper attendance,
                             RoleService roles, UserNoticeMapper notices, VenueSettingsMapper venues,
                             CheckinPolicy policy) {
        this.policy = policy;
        this.reservations = reservations;
        this.attendance = attendance;
        this.notices = notices;
        this.roles = roles;
        this.venues = venues;
    }

    private Reservation lockManaged(MemberVO actor, String no) {
        roles.lockAccess(actor);
        if (!roles.require(actor, "ORDER_VIEW").contains("ORDER_CHECKIN")) {
            throw new ResponseStatusException(FORBIDDEN, "缺少签到与履约核实权限");
        }
        Reservation order = reservations.lock(no, null);
        if (order == null || (actor.manager() && !venues.assigned(actor.id(), order.venueId))) {
            throw new ResponseStatusException(NOT_FOUND, "未找到预约订单");
        }
        return order;
    }

    static boolean inSession(Reservation order, LocalDateTime time) {
        return order.status == CONFIRMED && !time.isBefore(order.startTime.minusMinutes(15)) && time.isBefore(order.endTime);
    }

    static boolean selfService(Reservation order, LocalDateTime time) {
        return inSession(order, time) && time.isBefore(order.checkinDeadline);
    }

    public AttendanceMapper.Checkin checkin(MemberVO actor, String no) {
        return register(actor, lockManaged(actor, no), null);
    }

    public record Position(double latitude, double longitude, double accuracy) {}
    public record Receipt(LocalDateTime checkinTime, String checkinMethod) {}

    public Receipt locate(MemberVO actor, String no, Position position) {
        if (!actor.student()) throw new ResponseStatusException(FORBIDDEN, "仅学生可定位签到");
        var order = reservations.lock(no, actor.id());
        if (order == null) throw new ResponseStatusException(NOT_FOUND, "未找到预约订单");
        var receipt = register(actor, order, position);
        return new Receipt(receipt.checkinTime(), receipt.checkinMethod());
    }

    // 两个入口共用预约行锁和唯一记录，先提交的签到结果为准。
    private AttendanceMapper.Checkin register(MemberVO actor, Reservation order, Position position) {
        var existing = attendance.checkin(order.id);
        if (existing != null) return existing;
        var time = now();
        if (!inSession(order, time)) {
            throw new ResponseStatusException(CONFLICT, "仅可在开场前 15 分钟至场次结束前签到");
        }
        Integer distance = null;
        if (position != null) {
            if (!selfService(order, time)) {
                throw new ResponseStatusException(CONFLICT, "自助签到已截止，请联系工作人员补签");
            }
            var area = order.checkinRevision == null ? attendance.area(order.venueId)
                    : attendance.snapshot(order.venueId, order.checkinRevision);
            distance = policy.validate(area, position);
        }
        String method = position == null ? "MANUAL" : "LOCATION";
        attendance.register(order.id, time, actor.id(), method, distance);
        reservations.event(order.id, actor.id(), position == null ? "CHECKED_IN" : "LOCATION_CHECKIN", false);
        return new AttendanceMapper.Checkin(time, actor.username(), method, distance);
    }

    // 无签到记录的场次等待人工核实。漏登记时保留核实人和核实时间，不推测到场时间。
    public void verify(MemberVO actor, String no, String result) {
        if (!"COMPLETED".equals(result) && !"NO_SHOW".equals(result)) {
            throw new ResponseStatusException(BAD_REQUEST, "请选择核实结果");
        }
        var order = lockManaged(actor, no);
        if (order.status != CONFIRMED || now().isBefore(order.endTime) || attendance.checkin(order.id) != null) {
            throw new ResponseStatusException(CONFLICT, "仅可核实已结束且未签到的预约，请刷新订单");
        }
        notices.send(order.id, result, "COMPLETED".equals(result) ? "已核实到场，可评价本次使用" : "场馆核实未到场，如有异议请联系场馆");
        finish(order.id, result, actor.id(), "COMPLETED".equals(result) ? "VERIFIED_ATTENDED" : "NO_SHOW");
    }

    @Scheduled(fixedDelay = 5000)
    public void complete() {
        for (long id : attendance.lockFinished(now())) {
            finish(id, "COMPLETED", null, "COMPLETED");
        }
    }

    private void finish(long id, String status, Long actor, String action) {
        if (attendance.finish(id, status) == 1) reservations.event(id, actor, action, false);
    }

    public void review(MemberVO actor, String no, int rating, String content, String visibility) {
        if (!actor.student()) throw new ResponseStatusException(FORBIDDEN, "仅学生可评价");
        String text = content.strip();
        if (rating < 1 || rating > 5 || text.length() > 500) {
            throw new ResponseStatusException(BAD_REQUEST, "请选择 1 至 5 星，评价最多 500 字");
        }
        var order = reservations.lock(no, actor.id());
        if (order == null) throw new ResponseStatusException(NOT_FOUND, "未找到预约订单");
        if (order.status != COMPLETED) throw new ResponseStatusException(CONFLICT, "仅已完成的预约可评价");
        if (attendance.reviewed(order.id)) throw new ResponseStatusException(CONFLICT, "该订单已评价，请刷新查看");
        attendance.review(order.id, actor.id(), rating, text, visibility);
        reservations.event(order.id, actor.id(), "REVIEWED", false);
    }

    public void correct(MemberVO actor, String no, String expected, String reason) {
        roles.checkAdmin(actor);
        if (reason == null || reason.isBlank() || reason.strip().length() > 255
                || !("COMPLETED".equals(expected) || "NO_SHOW".equals(expected))) {
            throw new ResponseStatusException(BAD_REQUEST, "请核对原结果并填写 1–255 字更正原因");
        }
        var order = lockManaged(actor, no);
        String result = "COMPLETED".equals(expected) ? "NO_SHOW" : "COMPLETED";
        if (!order.status.name().equals(expected) || now().isBefore(order.endTime)
                || attendance.correct(order.id, expected, result) != 1) {
            throw new ResponseStatusException(CONFLICT, "履约结果已变化，请刷新后核对");
        }
        attendance.correction(order.id, actor.id(), "CORRECTED_" + result, reason.strip());
        notices.send(order.id, "CORRECTED_" + result, reason.strip());
    }

    private static final AttendanceMapper.Area DISABLED = new AttendanceMapper.Area(null, null, null);

    private int lockArea(MemberVO actor, long id) {
        roles.lockAccess(actor);
        roles.require(actor, "VENUE_CHECKIN");
        if (actor.manager() && !venues.assigned(actor.id(), id)) {
            throw new ResponseStatusException(FORBIDDEN, "未获授权管理该场地");
        }
        var revision = attendance.lockRevision(id);
        if (revision == null) throw new ResponseStatusException(NOT_FOUND, "场地不存在");
        return revision;
    }

    public AttendanceMapper.Area area(MemberVO actor, long id) {
        lockArea(actor, id);
        return currentArea(id);
    }

    private AttendanceMapper.Area currentArea(long id) {
        var area = attendance.area(id);
        return area == null ? DISABLED : area;
    }

    public record Settings(AttendanceMapper.Area area, int revision, int active, boolean open,
                           java.util.List<AttendanceMapper.Change> history) {}

    public Settings settings(MemberVO actor, long id) {
        int revision = lockArea(actor, id);
        return new Settings(currentArea(id), revision, attendance.active(id, now()), attendance.open(id),
                attendance.changes(id));
    }

    public void setArea(MemberVO actor, long id, AttendanceMapper.Area area, Integer expected) {
        int revision = lockArea(actor, id);
        if (expected != null && expected != revision) {
            throw new ResponseStatusException(CONFLICT, "签到范围已变更，请重新打开后核对");
        }
        if (area != null && (area.radius() < 20 || area.radius() > 500)) {
            throw new ResponseStatusException(BAD_REQUEST, "签到半径须为 20 至 500 米");
        }
        if (area == null && (attendance.open(id) || attendance.active(id, now()) > 0)) {
            throw new ResponseStatusException(CONFLICT, "请先暂停预约，待有效订单结束后再关闭定位签到");
        }
        if (revision > 0 && currentArea(id).equals(area == null ? DISABLED : area)) return;
        attendance.setArea(id, area == null ? DISABLED : area);
        attendance.recordArea(id, actor.id());
        // 首次校准补齐原来没有真实配置的预约。后续变更仅影响新单。
        if (area != null && revision == 0) attendance.bindInitialArea(id, revision + 1, now());
    }

    public void batch(MemberVO actor, java.util.List<Long> ids, AttendanceMapper.Area area) {
        roles.checkAdmin(actor);
        if (!policy.demo()) throw new ResponseStatusException(FORBIDDEN, "仅演示环境支持批量设置");
        if (ids == null || ids.isEmpty() || ids.size() > 100 || ids.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new ResponseStatusException(BAD_REQUEST, "请选择 1 至 100 个场地");
        }
        for (long id : ids.stream().distinct().sorted().toList()) setArea(actor, id, area, 0);
    }
}
