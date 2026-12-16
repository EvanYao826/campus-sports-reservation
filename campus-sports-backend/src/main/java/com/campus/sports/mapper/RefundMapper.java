package com.campus.sports.mapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.*;

@Mapper
public interface RefundMapper {
    @Insert("""
            INSERT INTO refund_order(refund_no, payment_id, amount, reason, status, refunded_at)
            SELECT #{no}, id, amount, '学生取消', 'SUCCESS', #{time} FROM payment_order
            WHERE reservation_id = #{id} AND status = 'SUCCESS' AND amount = #{amount}
            """)
    int refund(@Param("no") String no, @Param("id") long id, @Param("amount") BigDecimal amount,
               @Param("time") LocalDateTime time);
}
