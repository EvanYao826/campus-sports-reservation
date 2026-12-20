package com.campus.sports.service;

import com.campus.sports.entity.Reservation;
import com.campus.sports.mapper.PaymentMapper;
import com.campus.sports.mapper.RefundMapper;
import com.campus.sports.mapper.ReservationMapper;
import com.campus.sports.mapper.UserNoticeMapper;
import com.campus.sports.utils.OrderNumbers;
import com.campus.sports.vo.MemberVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.utils.CampusTime.now;
import static org.springframework.http.HttpStatus.*;

@Service
public class RefundService {
    public static final int ALERT_MINUTES = 15;

    private final RefundMapper refunds;
    private final PaymentMapper payments;
    private final ReservationMapper reservations;
    private final UserNoticeMapper notices;
    private final RoleService roles;

    public RefundService(RefundMapper refunds, PaymentMapper payments, ReservationMapper reservations, RoleService roles, UserNoticeMapper notices) {
        this.refunds = refunds;
        this.payments = payments;
        this.reservations = reservations;
        this.notices = notices;
        this.roles = roles;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String register(Reservation order, String reason) {
        String no = OrderNumbers.next();
        if (payments.startRefund(order.id) != 1 || refunds.register(no, order.id, order.amount, reason) != 1) {
            throw new ResponseStatusException(CONFLICT, "未找到对应收款记录");
        }
        return no;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String simulate(String no, boolean fail) {
        return process(no, null, fail);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public String retry(MemberVO actor, String no) {
        roles.lockAdmin(actor);
        roles.require(actor, "FINANCE_VIEW");
        return process(no, actor.id(), false);
    }

    private String process(String no, Long actor, boolean fail) {
        var receipt = refunds.lock(no);
        if (receipt == null) throw new ResponseStatusException(NOT_FOUND, "未找到退款凭证");
        if ("SUCCESS".equals(receipt.status())) return "SUCCESS";
        String result = fail ? "FAILED" : "SUCCESS";
        if (!"REFUNDING".equals(receipt.paymentStatus())
                || refunds.finish(no, result, fail ? null : now()) != 1
                || (!fail && payments.markRefunded(receipt.paymentId()) != 1)) {
            throw new ResponseStatusException(CONFLICT, "退款状态异常，请核对原支付单");
        }
        reservations.event(receipt.reservationId(), actor,
                fail ? "REFUND_FAILED" : actor == null ? "REFUNDED" : "REFUND_RETRIED", true);
        if (!fail && notices.refund(receipt.reservationId()) == 0) {
            notices.send(receipt.reservationId(), "REFUNDED", "退款已模拟到账");
        }
        return result;
    }
}
