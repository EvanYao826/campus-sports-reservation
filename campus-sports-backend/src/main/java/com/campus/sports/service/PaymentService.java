package com.campus.sports.service;

import com.campus.sports.dto.PaymentRequest;
import com.campus.sports.entity.Reservation;
import com.campus.sports.mapper.AccountMapper;
import com.campus.sports.mapper.PaymentMapper;
import com.campus.sports.mapper.ReservationMapper;
import com.campus.sports.mapper.VenueMapper;
import com.campus.sports.utils.OrderNumbers;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.common.ReservationStatus.*;
import static com.campus.sports.utils.CampusTime.now;
import static org.springframework.http.HttpStatus.*;

@Service
public class PaymentService {
    private final PaymentMapper payments;
    private final ReservationMapper reservations;
    private final ReservationLifecycleService lifecycle;
    private final AccountMapper accounts;
    private final VenueMapper venues;

    public PaymentService(PaymentMapper payments, ReservationMapper reservations, ReservationLifecycleService lifecycle,
                          AccountMapper accounts, VenueMapper venues) {
        this.accounts = accounts;
        this.venues = venues;
        this.payments = payments;
        this.reservations = reservations;
        this.lifecycle = lifecycle;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void create(Reservation order) {
        payments.create(OrderNumbers.next(), order.id, order.amount);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public String simulate(long user, PaymentRequest input) {
        if (input.reservationNo() == null || input.paymentNo() == null || input.success() == null) {
            throw new ResponseStatusException(BAD_REQUEST, "请提供预约号、支付单号和模拟支付结果");
        }
        // 与下单按相同顺序互斥到提交。学生共享锁阻止本人跨场重订，场地锁阻止他人抢占。
        if (accounts.shareActive(user) == null) throw new ResponseStatusException(FORBIDDEN, "账号不可用");
        Long venue = reservations.ownedVenue(input.reservationNo(), user);
        if (venue == null || venues.lock(venue) == null) throw new ResponseStatusException(NOT_FOUND, "预约不存在");
        Reservation order = lifecycle.lockOwned(input.reservationNo(), user);
        if (order.status == EXPIRED) return "EXPIRED";
        String state = payments.lockStatus(input.paymentNo(), order.id, order.amount);
        // 支付单锁可能跨过截止点。用同一时刻判定并记账，超时正常返回以提交关单。
        var time = now();
        lifecycle.expireIfDue(order, time);
        if (order.status == EXPIRED) return "EXPIRED";
        if (state == null) throw new ResponseStatusException(CONFLICT, "支付单不匹配");
        // 重复通知直接返回原结果，失败单重放时不再生成新的支付单。
        if (!"PENDING".equals(state)) return state;
        if (order.status != PENDING_PAYMENT) throw new ResponseStatusException(CONFLICT, "预约状态已变化");

        String result = input.success() ? "SUCCESS" : "FAILED";
        if (payments.finish(input.paymentNo(), result, input.success() ? time : null) != 1) {
            throw new ResponseStatusException(CONFLICT, "支付状态已变化");
        }
        if (!input.success()) {
            create(order);
        } else if (reservations.confirm(order.id) != 1) {
            throw new ResponseStatusException(CONFLICT, "预约状态已变化");
        }
        reservations.event(order.id, user, input.success() ? "PAID" : "PAYMENT_FAILED", true);
        return result;
    }
}
