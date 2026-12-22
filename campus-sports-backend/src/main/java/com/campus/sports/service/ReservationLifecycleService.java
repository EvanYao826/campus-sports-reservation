package com.campus.sports.service;

import com.campus.sports.common.ReservationStatus;
import com.campus.sports.dto.AdminCancellation;
import com.campus.sports.entity.Reservation;
import com.campus.sports.mapper.PaymentMapper;
import com.campus.sports.mapper.ReservationMapper;
import com.campus.sports.mapper.UserNoticeMapper;
import com.campus.sports.vo.MemberVO;
import java.time.LocalDateTime;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.common.ReservationStatus.*;
import static com.campus.sports.utils.CampusTime.now;
import static org.springframework.http.HttpStatus.*;

@Service
public class ReservationLifecycleService {
    private final ReservationMapper reservations;
    private final PaymentMapper payments;
    private final RefundService refunds;
    private final UserNoticeMapper notices;
    private final RoleService roles;
    private final boolean demo;

    public ReservationLifecycleService(ReservationMapper reservations, PaymentMapper payments,
                                       RefundService refunds, RoleService roles, UserNoticeMapper notices, Environment environment) {
        this.refunds = refunds;
        this.reservations = reservations;
        this.payments = payments;
        this.notices = notices;
        this.roles = roles;
        this.demo = environment.matchesProfiles("demo");
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Reservation lockOwned(String no, long user) {
        return lock(no, user);
    }

    private Reservation lock(String no, Long owner) {
        Reservation order = reservations.lock(no, owner);
        if (order == null) throw new ResponseStatusException(NOT_FOUND, "预约不存在");
        expireIfDue(order, now());
        return order;
    }

    void expireIfDue(Reservation order, LocalDateTime time) {
        if (order.status == PENDING_PAYMENT && !time.isBefore(order.expireTime)) {
            expire(order.id);
            order.status = EXPIRED;
        }
    }

    public record Cancellation(ReservationStatus status, String refundNo, String refundStatus, boolean alreadyCancelled) {}

    static boolean canCancel(LocalDateTime time, LocalDateTime start, int minutes) {
        return time.isBefore(start) && !start.isBefore(time.plusMinutes(minutes));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Cancellation cancel(MemberVO actor, String no, AdminCancellation input, ReservationStatus expectedStatus) {
        boolean manual = input != null;
        String reason = "学生取消";
        if (manual) {
            roles.lockAdmin(actor);
            roles.require(actor, "FINANCE_VIEW");
            reason = input.reason() == null ? "" : input.reason().strip();
            if (reason.isEmpty() || reason.length() > 255 || input.expectedStatus() == null) {
                throw new ResponseStatusException(BAD_REQUEST, "请核对预约状态并填写 1–255 字取消原因");
            }
        } else if (!actor.student()) {
            throw new ResponseStatusException(FORBIDDEN, "请从后台操作");
        }
        Reservation order = lock(no, manual ? null : actor.id());
        if (order.status == EXPIRED) return new Cancellation(EXPIRED, null, null, false);
        if (order.status == CANCELLED) {
            return new Cancellation(CANCELLED, null, payments.cancellationRefund(order.id), true);
        }
        if (order.status != expectedStatus) {
            throw new ResponseStatusException(CONFLICT, "预约状态已变化，请核对最新金额与退款规则后重新确认取消");
        }
        if (order.status != PENDING_PAYMENT && order.status != CONFIRMED) {
            throw new ResponseStatusException(CONFLICT, "当前预约不能取消");
        }
        if (order.status == CONFIRMED && !canCancel(now(), order.startTime, manual ? 0 : order.cancelMinutes)) {
            throw new ResponseStatusException(CONFLICT, manual ? "场次已开始，不能人工取消" : "已过此订单的自主取消期限");
        }
        boolean paid = order.status == CONFIRMED && order.amount.signum() > 0;
        if (reservations.checkedIn(order.id)) throw new ResponseStatusException(CONFLICT, "已签到，不能取消预约");
        boolean full = paid && (!manual || "FULL".equals(input.refund()));
        if (manual && ((!full && !"NONE".equals(input.refund())) || (input.simulateFailure() && (!demo || !full)))) {
            throw new ResponseStatusException(BAD_REQUEST, "请核对退款方式和模拟选项");
        }
        return finishCancellation(actor, order, reason, manual ? "ADMIN_CANCELLED" : "CANCELLED", full);
    }

    // 仅限维护服务在持有场地锁、预约锁并核实整批均可清退后调用。
    @Transactional(propagation = Propagation.MANDATORY)
    public Cancellation cancelForMaintenance(MemberVO actor, Reservation order, String reason) {
        boolean full = order.status == CONFIRMED && order.amount.signum() > 0;
        return finishCancellation(actor, order, reason, "MAINTENANCE_CANCELLED", full);
    }

    private Cancellation finishCancellation(MemberVO actor, Reservation order, String reason, String action, boolean full) {
        boolean paid = order.status == CONFIRMED && order.amount.signum() > 0;
        if (order.status == PENDING_PAYMENT) payments.closePending(order.id);
        String refundNo = full ? refunds.register(order, reason) : null;
        if (reservations.cancel(order.id, actor.id(), reason) != 1) {
            throw new ResponseStatusException(CONFLICT, "预约状态已变化");
        }
        if ("ADMIN_CANCELLED".equals(action)) notices.send(order.id, action, reason);
        reservations.event(order.id, actor.id(), action, false);
        if (paid) reservations.event(order.id, actor.id(), full ? "REFUND_REQUESTED" : "NO_REFUND", true);
        return new Cancellation(CANCELLED, refundNo, paid && !full ? "NONE" : null, false);
    }

    @Scheduled(fixedDelay = 5000)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void expireOrders() {
        reservations.lockExpired(now()).forEach(this::expire);
    }

    private void expire(long id) {
        if (reservations.expire(id) == 1) {
            payments.closePending(id);
            reservations.event(id, null, "EXPIRED", false);
        }
    }
}
