package com.campus.sports.service;

import com.campus.sports.common.ReservationStatus;
import com.campus.sports.entity.Reservation;
import com.campus.sports.mapper.PaymentMapper;
import com.campus.sports.mapper.ReservationMapper;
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

    public ReservationLifecycleService(ReservationMapper reservations, PaymentMapper payments, RefundService refunds) {
        this.refunds = refunds;
        this.reservations = reservations;
        this.payments = payments;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Reservation lockOwned(String no, long user) {
        // 支付、取消和超时都先锁预约再处理支付单，等待锁的时间也计入支付期限。
        Reservation order = reservations.lockOwned(no, user);
        if (order == null) throw new ResponseStatusException(NOT_FOUND, "预约不存在");
        if (order.status == PENDING_PAYMENT && !now().isBefore(order.expireTime)) {
            expire(order.id);
            order.status = EXPIRED;
        }
        return order;
    }

    @Transactional
    public ReservationStatus cancel(long user, String no) {
        Reservation order = lockOwned(no, user);
        var time = now();
        switch (order.status) {
            case EXPIRED, CANCELLED -> { return order.status; }
            case PENDING_PAYMENT -> payments.closePending(order.id);
            case CONFIRMED -> {
                if (order.startTime.isBefore(time.plusMinutes(order.cancelMinutes))) {
                    throw new ResponseStatusException(CONFLICT, "已过此订单的自主取消期限");
                }
                if (order.amount.signum() > 0) refunds.refund(order, time);
            }
            default -> throw new ResponseStatusException(CONFLICT, "当前预约不能取消");
        }
        if (reservations.cancel(order.id, user) != 1) throw new ResponseStatusException(CONFLICT, "预约状态已变化");
        return CANCELLED;
    }

    @Scheduled(fixedDelay = 5000)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void expireOrders() {
        reservations.lockExpired(now()).forEach(this::expire);
    }

    private void expire(long id) {
        if (reservations.expire(id) == 1) payments.closePending(id);
    }
}
