package com.campus.sports.mapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.*;

@Mapper
public interface PaymentMapper {
    // 已取消订单只有实际收过款才有退款结论。NONE 表示保留原收款。
    @Select("""
            SELECT COALESCE(f.status, 'NONE') FROM payment_order p
            LEFT JOIN refund_order f ON f.payment_id=p.id
            WHERE p.reservation_id=#{id} AND p.paid_at IS NOT NULL
            """)
    String cancellationRefund(long id);

    @Insert("""
            INSERT INTO payment_order(payment_no, reservation_id, amount, status, created_at)
            VALUES (#{no}, #{id}, #{amount}, 'PENDING', CURRENT_TIMESTAMP)
            """)
    void create(@Param("no") String no, @Param("id") long id, @Param("amount") BigDecimal amount);

    @Select("""
            SELECT status FROM payment_order
            WHERE payment_no = #{no} AND reservation_id = #{id} AND amount = #{amount} FOR UPDATE
            """)
    String lockStatus(@Param("no") String no, @Param("id") long id, @Param("amount") BigDecimal amount);

    @Update("""
            UPDATE payment_order SET status = #{status}, paid_at = #{paidAt}, updated_at = CURRENT_TIMESTAMP
            WHERE payment_no = #{no} AND status = 'PENDING'
            """)
    int finish(@Param("no") String no, @Param("status") String status, @Param("paidAt") LocalDateTime paidAt);

    @Update("UPDATE payment_order SET status = 'CLOSED', updated_at = CURRENT_TIMESTAMP WHERE reservation_id = #{id} AND status = 'PENDING'")
    void closePending(long id);

    @Update("UPDATE payment_order SET status = 'REFUNDING', updated_at = CURRENT_TIMESTAMP WHERE reservation_id = #{id} AND status = 'SUCCESS'")
    int startRefund(long id);

    @Update("UPDATE payment_order SET status = 'REFUNDED', updated_at = CURRENT_TIMESTAMP WHERE id = #{paymentId} AND status = 'REFUNDING'")
    int markRefunded(long paymentId);
}
