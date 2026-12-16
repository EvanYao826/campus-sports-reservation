package com.campus.sports.mapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.*;

@Mapper
public interface PaymentMapper {
    @Insert("""
            INSERT INTO payment_order(payment_no, reservation_id, amount, status)
            VALUES (#{no}, #{id}, #{amount}, 'PENDING')
            """)
    void create(@Param("no") String no, @Param("id") long id, @Param("amount") BigDecimal amount);

    @Select("""
            SELECT status FROM payment_order
            WHERE payment_no = #{no} AND reservation_id = #{id} AND amount = #{amount} FOR UPDATE
            """)
    String lockStatus(@Param("no") String no, @Param("id") long id, @Param("amount") BigDecimal amount);

    @Update("""
            UPDATE payment_order SET status = #{status}, paid_at = #{paidAt}
            WHERE payment_no = #{no} AND status = 'PENDING'
            """)
    int finish(@Param("no") String no, @Param("status") String status, @Param("paidAt") LocalDateTime paidAt);

    @Update("UPDATE payment_order SET status = 'CLOSED' WHERE reservation_id = #{id} AND status = 'PENDING'")
    void closePending(long id);

    @Update("UPDATE payment_order SET status = 'REFUNDED' WHERE reservation_id = #{id} AND status = 'SUCCESS'")
    int markRefunded(long id);
}
