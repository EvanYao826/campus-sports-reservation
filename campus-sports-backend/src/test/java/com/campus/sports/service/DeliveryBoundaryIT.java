package com.campus.sports.service;

import com.campus.sports.dto.PaymentRequest;
import com.campus.sports.dto.ReservationRequest;
import com.campus.sports.entity.Account;
import com.campus.sports.mapper.AccountMapper;
import com.campus.sports.utils.CampusTime;
import com.campus.sports.vo.MemberVO;
import com.campus.sports.vo.ReservationVO;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.common.ReservationStatus.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

// 只在新建的 sports-proof 项目显式运行。保留真实事务和 MySQL，仅接管测试线程时钟和调度。
@EnabledIfEnvironmentVariable(named = "SPORTS_BOUNDARY_TEST", matches = "sports-proof")
@SpringBootTest(properties = {
        "spring.profiles.active=demo",
        "spring.datasource.url=jdbc:mysql://sports-proof-db-1:3306/sports?connectionTimeZone=Asia/Shanghai&characterEncoding=UTF-8&allowPublicKeyRetrieval=true&useSSL=false"
})
class DeliveryBoundaryIT {
    @MockitoBean TaskScheduler scheduler;
    @Autowired AccountService accounts;
    @Autowired AccountMapper users;
    @Autowired ReservationService bookings;
    @Autowired ReservationLifecycleService lifecycle;
    @Autowired PaymentService payments;
    @Autowired CancellationService cancellations;
    @Autowired VenueService venues;
    @Autowired JdbcTemplate db;

    private ReservationVO book(MemberVO actor, LocalDateTime start) {
        var court = venues.availability(1, actor.id(), start.toLocalDate(), 60, CampusTime.now()).venue();
        var request = new ReservationRequest(1, start, 60, BigDecimal.valueOf(15), null, 120,
                court.location(), court.checkinRevision());
        return read(actor, bookings.reserve(actor.id(), request));
    }

    private ReservationVO read(MemberVO actor, String no) {
        return bookings.orders(actor, no).get(0);
    }

    private String pay(MemberVO actor, ReservationVO order) {
        return payments.simulate(actor.id(), new PaymentRequest(order.reservationNo(), order.paymentNo(), true));
    }

    @Test
    void rebookAtExpiryBeforeCleanup() {
        var a = accounts.current(() -> "student");
        var peer = new Account();
        peer.username = "boundary" + System.nanoTime();
        peer.realName = "测试学生";
        peer.password = "!"; // 仅作数据归属，无需登录。
        peer.profileCompletedAt = CampusTime.now();
        users.insert(peer);
        users.grantRole(peer.username, "STUDENT");
        var b = accounts.current(() -> peer.username);
        var now = CampusTime.now();
        var start = now.toLocalDate().plusDays(2).atTime(10, 0);
        try (var clock = mockStatic(CampusTime.class)) {
            clock.when(CampusTime::now).thenReturn(now);
            var original = book(a, start);
            clock.when(CampusTime::now).thenReturn(original.expireTime().minusSeconds(1));
            assertEquals(409, assertThrows(ResponseStatusException.class, () -> book(b, start)).getStatusCode().value());
            clock.when(CampusTime::now).thenReturn(original.expireTime());
            var replacement = book(b, start);
            assertEquals(PENDING_PAYMENT, read(a, original.reservationNo()).status());
            assertEquals(PENDING_PAYMENT, replacement.status());
            lifecycle.expireOrders();
            var expired = read(a, original.reservationNo());
            assertEquals(EXPIRED, expired.status());
            assertEquals("CLOSED", expired.paymentStatus());
            assertEquals("EXPIRED", pay(a, original));
            assertEquals("SUCCESS", pay(b, replacement));
            lifecycle.expireOrders();
            assertEquals(CONFIRMED, read(b, replacement.reservationNo()).status());
        }
    }

    @Test
    void cancelAtTwoHoursAndOneSecondLater() {
        var student = accounts.current(() -> "student");
        var now = CampusTime.now();
        var start = now.toLocalDate().plusDays(3).atTime(10, 0);
        try (var clock = mockStatic(CampusTime.class)) {
            clock.when(CampusTime::now).thenReturn(now);
            var onTime = book(student, start);
            var late = book(student, start.plusHours(2));
            assertEquals("SUCCESS", pay(student, onTime));
            assertEquals("SUCCESS", pay(student, late));
            clock.when(CampusTime::now).thenReturn(start.minusHours(2));
            var result = cancellations.cancel(student, onTime.reservationNo(), null, CONFIRMED);
            assertEquals("SUCCESS", result.refundStatus());
            assertTrue(cancellations.cancel(student, onTime.reservationNo(), null, CONFIRMED).alreadyCancelled());
            var refunded = read(student, onTime.reservationNo());
            assertEquals(CANCELLED, refunded.status());
            assertEquals(onTime.amount(), refunded.refundAmount());
            assertEquals(1, db.queryForObject("""
                    SELECT COUNT(*) FROM refund_order f JOIN payment_order p ON p.id=f.payment_id
                    WHERE p.payment_no=? AND f.amount=p.amount AND f.refunded_at IS NOT NULL
                    """, Integer.class, onTime.paymentNo()));
            clock.when(CampusTime::now).thenReturn(late.start().minusHours(2).plusSeconds(1));
            var refusal = assertThrows(ResponseStatusException.class,
                    () -> cancellations.cancel(student, late.reservationNo(), null, CONFIRMED));
            assertEquals(409, refusal.getStatusCode().value());
            var unchanged = read(student, late.reservationNo());
            assertEquals(CONFIRMED, unchanged.status());
            assertEquals("SUCCESS", unchanged.paymentStatus());
            assertNull(unchanged.refundNo());
        }
    }
}
