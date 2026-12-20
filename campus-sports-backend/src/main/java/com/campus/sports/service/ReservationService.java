package com.campus.sports.service;

import com.campus.sports.dto.ReservationRequest;
import com.campus.sports.entity.Reservation;
import com.campus.sports.mapper.AccountMapper;
import com.campus.sports.mapper.ReservationMapper;
import com.campus.sports.mapper.VenueMapper;
import com.campus.sports.utils.OrderNumbers;
import com.campus.sports.vo.MemberVO;
import com.campus.sports.vo.ReservationVO;
import com.campus.sports.vo.SlotVO;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.common.ReservationStatus.*;
import static com.campus.sports.utils.CampusTime.now;
import static org.springframework.http.HttpStatus.*;

@Service
public class ReservationService {
    private final ReservationMapper reservations;
    private final AccountMapper accounts;
    private final VenueMapper venueMapper;
    private final VenueService venues;
    private final PaymentService payments;
    private final RoleService roles;
    private final boolean demoPayment;

    public ReservationService(ReservationMapper reservations, AccountMapper accounts, VenueMapper venueMapper,
                              VenueService venues, PaymentService payments, RoleService roles,
                              org.springframework.core.env.Environment environment) {
        this.demoPayment = environment.matchesProfiles("demo");
        this.roles = roles;
        this.reservations = reservations;
        this.accounts = accounts;
        this.venueMapper = venueMapper;
        this.venues = venues;
        this.payments = payments;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public String reserve(long user, ReservationRequest input) {
        if (input.start() == null || input.expectedAmount() == null) {
            throw new ResponseStatusException(BAD_REQUEST, "请先选择时段");
        }
        // 固定先锁学生再锁场地，同时防止跨场重复预约和同场抢占。
        if (accounts.lockActive(user) == null) throw new ResponseStatusException(FORBIDDEN, "账号不可用");
        if (venueMapper.lock(input.venueId()) == null) throw new ResponseStatusException(NOT_FOUND, "场地不存在");

        var time = now();
        var schedule = venues.availability(input.venueId(), user, input.start().toLocalDate(), input.minutes(), time);
        if (!schedule.venue().location().equals(input.expectedLocation()) || input.expectedCheckinRevision() == null
                || input.expectedCheckinRevision() != schedule.venue().checkinRevision()) {
            throw new ResponseStatusException(CONFLICT, "请重新核对场地地址和签到范围后再预约");
        }
        SlotVO slot = schedule.slots().stream().filter(s -> s.start().equals(input.start())).findFirst()
                .orElseThrow(() -> new ResponseStatusException(CONFLICT, "场地未开放，请重新选择"));
        if (slot.reason() != null) throw new ResponseStatusException(CONFLICT, slot.reason() + "，请重新选择时间");
        if (slot.amount().signum() > 0 && !demoPayment) {
            throw new ResponseStatusException(CONFLICT, "尚未接入支付渠道，收费场地暂不可预约");
        }
        if (slot.amount().compareTo(input.expectedAmount()) != 0) {
            throw new ResponseStatusException(CONFLICT, "价格已变动，请重新确认");
        }

        // 兼容未传期限的旧客户端。客户端展示的期限发生变化时需重新确认。
        if ((input.expectedPaymentMinutes() != null && slot.amount().signum() > 0
                && input.expectedPaymentMinutes() != schedule.venue().paymentMinutes())
                || (input.expectedCancelMinutes() != null && input.expectedCancelMinutes() != schedule.venue().cancelMinutes())) {
            throw new ResponseStatusException(CONFLICT, "预约规则已调整，请重新确认支付和取消期限");
        }

        Reservation order = new Reservation();
        order.reservationNo = OrderNumbers.next();
        order.userId = user;
        order.venueId = input.venueId();
        order.venueNameSnapshot = schedule.venue().name();
        order.locationSnapshot = schedule.venue().location();
        order.startTime = slot.start();
        order.endTime = slot.end();
        order.amount = slot.amount();
        int revision = schedule.venue().checkinRevision();
        order.checkinRevision = revision == 0 ? null : revision;
        order.cancelMinutes = schedule.venue().cancelMinutes();
        order.priceSnapshot = slot.rates().toString();
        order.status = order.amount.signum() > 0 ? PENDING_PAYMENT : CONFIRMED;
        if (order.status == PENDING_PAYMENT) {
            LocalDateTime deadline = time.plusMinutes(schedule.venue().paymentMinutes());
            order.expireTime = slot.start().isBefore(deadline) ? slot.start() : deadline;
        }
        reservations.insert(order);
        if (order.status == PENDING_PAYMENT) payments.create(order);
        reservations.event(order.id, user, "CREATED", false);
        return order.reservationNo;
    }

    public List<ReservationVO> orders(MemberVO actor, String no) {
        boolean finance = actor.student() || roles.require(actor, "ORDER_VIEW").contains("FINANCE_VIEW");
        return reservations.orders(actor.id(), actor.role(), finance, no);
    }
}
