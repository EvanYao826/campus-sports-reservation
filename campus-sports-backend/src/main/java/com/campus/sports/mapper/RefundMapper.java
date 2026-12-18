package com.campus.sports.mapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.*;

@Mapper
public interface RefundMapper {
    @Insert("""
            INSERT INTO refund_order(refund_no, payment_id, amount, reason, status, created_at)
            SELECT #{no}, id, amount, #{reason}, 'PENDING', CURRENT_TIMESTAMP FROM payment_order
            WHERE reservation_id = #{id} AND status = 'REFUNDING' AND amount = #{amount} AND paid_at IS NOT NULL
            """)
    int register(String no, long id, BigDecimal amount, String reason);

    record Receipt(long reservationId, long paymentId, String status, String paymentStatus) {}

    @Select("""
            SELECT p.reservation_id, p.id AS payment_id, f.status, p.status AS payment_status
            FROM refund_order f JOIN payment_order p ON p.id=f.payment_id AND p.amount=f.amount
            JOIN reservation r ON r.id=p.reservation_id AND r.amount=p.amount
            WHERE f.refund_no=#{no} AND p.paid_at IS NOT NULL AND r.status='CANCELLED' FOR UPDATE
            """)
    Receipt lock(String no);

    @Update("""
            UPDATE refund_order SET status=#{status}, updated_at=CURRENT_TIMESTAMP, refunded_at=#{refundedAt}
            WHERE refund_no=#{no} AND status IN ('PENDING','FAILED')
            """)
    int finish(String no, String status, LocalDateTime refundedAt);
}
