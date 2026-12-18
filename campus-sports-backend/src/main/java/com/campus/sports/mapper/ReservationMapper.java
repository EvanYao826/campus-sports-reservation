package com.campus.sports.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.sports.entity.Reservation;
import com.campus.sports.vo.ReservationVO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface ReservationMapper extends BaseMapper<Reservation> {
    List<ReservationVO> orders(@Param("user") long user, @Param("role") String role, @Param("finance") boolean finance);

    @Select("""
            SELECT id, status, amount, start_time, expire_time, cancel_minutes FROM reservation
            WHERE reservation_no = #{no} AND user_id = #{user} FOR UPDATE
            """)
    Reservation lockOwned(@Param("no") String no, @Param("user") long user);

    @Select("""
            SELECT id FROM reservation WHERE status = 'PENDING_PAYMENT' AND expire_time <= #{time}
            ORDER BY expire_time LIMIT 100 FOR UPDATE SKIP LOCKED
            """)
    List<Long> lockExpired(LocalDateTime time);

    @Update("UPDATE reservation SET status = 'EXPIRED' WHERE id = #{id} AND status = 'PENDING_PAYMENT'")
    int expire(long id);

    @Update("UPDATE reservation SET status = 'CONFIRMED' WHERE id = #{id} AND status = 'PENDING_PAYMENT'")
    int confirm(long id);

    @Update("""
            UPDATE reservation SET status = 'CANCELLED', cancelled_by = #{user}, cancel_reason = '学生取消'
            WHERE id = #{id} AND status IN ('PENDING_PAYMENT', 'CONFIRMED')
            """)
    int cancel(@Param("id") long id, @Param("user") long user);
}
