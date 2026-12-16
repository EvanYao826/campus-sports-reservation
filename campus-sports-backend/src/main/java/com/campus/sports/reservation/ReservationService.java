package com.campus.sports.reservation;

import com.campus.sports.user.Accounts.Member;
import com.campus.sports.venue.VenueService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.venue.VenueService.now;
import static org.springframework.http.HttpStatus.*;

@Service
public class ReservationService {
    private final JdbcTemplate db;
    private final VenueService venues;

    public ReservationService(JdbcTemplate db, VenueService venues) {
        this.db=db;
        this.venues=venues;
    }

    public record Booking(long venueId, LocalDateTime start, int minutes, BigDecimal expectedAmount) {}
    private record Locked(long id, String status, BigDecimal amount, LocalDateTime start, LocalDateTime deadline) {}
    private static String number() { return UUID.randomUUID().toString().replace("-",""); }
    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(CONFLICT,message);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public String reserve(long user, Booking input) {
        if (input.start==null || input.expectedAmount==null) throw new ResponseStatusException(BAD_REQUEST,"请先选择时段");
        db.queryForObject("SELECT id FROM sys_user WHERE id=? FOR UPDATE",Long.class,user);
        if (db.queryForList("SELECT id FROM venue WHERE id=? FOR UPDATE",input.venueId).isEmpty()) {
            throw new ResponseStatusException(NOT_FOUND,"场地不存在");
        }
        var time=now();
        var schedule=venues.availability(input.venueId,user,input.start.toLocalDate(),input.minutes,time);
        var slot=schedule.slots().stream().filter(s->s.start().equals(input.start)).findFirst()
                .orElseThrow(()->conflict("场地未开放，请重新选择"));
        if (slot.reason()!=null) throw conflict(slot.reason()+"，请重新选择时间");
        if (slot.amount().compareTo(input.expectedAmount)!=0) throw conflict("价格已变动，请重新确认");
        boolean paid=slot.amount().signum()>0;
        LocalDateTime deadline=slot.start().isBefore(time.plusMinutes(10)) ? slot.start() : time.plusMinutes(10);
        String no=number();
        db.update("""
            INSERT INTO reservation(reservation_no,user_id,venue_id,venue_name_snapshot,start_time,end_time,
                amount,price_snapshot,expire_time,status) VALUES (?,?,?,?,?,?,?,?,?,?)
            """,no,user,input.venueId,schedule.venue().name(),slot.start(),slot.end(),slot.amount(),slot.rates().toString(),
            paid ? deadline : null,paid ? "PENDING_PAYMENT":"CONFIRMED");
        if (paid) {
            db.update("""
                INSERT INTO payment_order(payment_no,reservation_id,amount,status)
                SELECT ?,id,amount,'PENDING' FROM reservation WHERE reservation_no=?
                """,number(),no);
        }
        return no;
    }

    public List<Map<String,Object>> orders(Member actor) {
        boolean manager=actor.role().equals("VENUE_MANAGER");
        String scope=switch (actor.role()) {
            case "STUDENT" -> "r.user_id=?";
            case "ADMIN" -> "? IS NOT NULL";
            case "VENUE_MANAGER" -> "EXISTS(SELECT 1 FROM venue_manager WHERE venue_id=r.venue_id AND user_id=?)";
            default -> throw new ResponseStatusException(FORBIDDEN);
        };
        String finance=manager ? "" : """
            , r.amount,p.payment_no AS paymentNo,p.status AS paymentStatus, f.refund_no AS refundNo
            """;
        return db.queryForList("""
            SELECT r.reservation_no AS reservationNo,r.venue_name_snapshot AS name,
              r.start_time AS start,r.end_time AS endTime,r.status,r.expire_time AS expireTime,
              c.image,v.location,CASE WHEN ? THEN u.username ELSE u.real_name END AS student
            """+finance+"""
            FROM reservation r JOIN venue v ON v.id=r.venue_id JOIN venue_category c ON c.id=v.category_id
            JOIN sys_user u ON u.id=r.user_id
            LEFT JOIN payment_order p ON p.id=(SELECT MAX(id) FROM payment_order WHERE reservation_id=r.id)
            LEFT JOIN refund_order f ON f.payment_id=p.id
            WHERE """+" "+scope+" ORDER BY r.id DESC",actor.student(),actor.id());
    }

    private Locked lock(String no,long user) {
        return db.query("""
            SELECT id,status,amount,start_time,expire_time FROM reservation
            WHERE reservation_no=? AND user_id=? FOR UPDATE
            """,(r,n)->new Locked(r.getLong(1),r.getString(2),r.getBigDecimal(3),
                r.getObject(4,LocalDateTime.class),r.getObject(5,LocalDateTime.class)),no,user)
            .stream().findFirst().orElseThrow(()->new ResponseStatusException(NOT_FOUND,"预约不存在"));
    }

    private void closePending(long id) {
        db.update("UPDATE payment_order SET status='CLOSED' WHERE reservation_id=? AND status='PENDING'",id);
    }

    private boolean expired(Locked order, LocalDateTime time) {
        if (!order.status.equals("PENDING_PAYMENT") || time.isBefore(order.deadline)) return false;
        db.update("UPDATE reservation SET status='EXPIRED' WHERE id=?",order.id);
        closePending(order.id);
        return true;
    }

    @Scheduled(fixedDelay=5000)
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void expireOrders() {
        var time=now();
        var ids=db.queryForList("""
            SELECT id FROM reservation WHERE status='PENDING_PAYMENT' AND expire_time<=?
            ORDER BY expire_time LIMIT 100 FOR UPDATE SKIP LOCKED
            """,Long.class,time);
        for (long id:ids) {
            db.update("UPDATE reservation SET status='EXPIRED' WHERE id=?",id);
            closePending(id);
        }
    }

    @Transactional
    public String simulate(long user, String no, String paymentNo, boolean success) {
        var order=lock(no,user);
        var time=now();
        if (expired(order,time)) return "EXPIRED";
        var payments=db.queryForList("""
            SELECT status FROM payment_order
            WHERE payment_no=? AND reservation_id=? AND amount=? FOR UPDATE
            """,String.class,paymentNo,order.id,order.amount);
        if (payments.isEmpty()) throw conflict("支付单不匹配");
        String state=payments.get(0);
        if (!state.equals("PENDING")) return state;
        if (!order.status.equals("PENDING_PAYMENT")) throw conflict("预约状态已变化");
        if (!success) {
            db.update("UPDATE payment_order SET status='FAILED' WHERE payment_no=?",paymentNo);
            // The next attempt has its own number. Replaying this failed request creates no new attempts.
            db.update("INSERT INTO payment_order(payment_no,reservation_id,amount,status) VALUES (?,?,?,'PENDING')",
                    number(),order.id,order.amount);
            return "FAILED";
        }
        db.update("UPDATE payment_order SET status='SUCCESS', paid_at=? WHERE payment_no=?",time,paymentNo);
        db.update("UPDATE reservation SET status='CONFIRMED' WHERE id=?",order.id);
        return "SUCCESS";
    }

    @Transactional
    public String cancel(long user,String no) {
        var order=lock(no,user);
        var time=now();
        if (expired(order,time)) return "EXPIRED";
        if (order.status.equals("CANCELLED")) return "CANCELLED";
        if (order.status.equals("PENDING_PAYMENT")) {
            closePending(order.id);
        } else if (order.status.equals("CONFIRMED")) {
            if (order.start.isBefore(time.plusHours(2))) throw conflict("距开场不足两小时，无法自行取消");
            if (order.amount.signum()>0) {
                int rows=db.update("""
                    INSERT INTO refund_order(refund_no,payment_id,amount,reason,status,refunded_at)
                    SELECT ?,id,amount,'学生取消','SUCCESS',? FROM payment_order
                    WHERE reservation_id=? AND status='SUCCESS' AND amount=?
                    """,number(),time,order.id,order.amount);
                if (rows!=1) throw conflict("未找到对应收款记录");
                db.update("UPDATE payment_order SET status='REFUNDED' WHERE reservation_id=? AND status='SUCCESS'",order.id);
            }
        } else throw conflict("当前预约不能取消");
        db.update("UPDATE reservation SET status='CANCELLED',cancelled_by=?,cancel_reason='学生取消' WHERE id=?",user,order.id);
        return "CANCELLED";
    }
}
