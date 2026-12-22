package com.campus.sports.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.sports.entity.Reservation;
import com.campus.sports.vo.ReservationVO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface ReservationMapper extends BaseMapper<Reservation> {
    List<ReservationVO> orders(@Param("user") long user, @Param("role") String role, @Param("finance") boolean finance,
                               @Param("no") String no);

    @Select("SELECT venue_id FROM reservation WHERE reservation_no=#{no} AND user_id=#{user}")
    Long ownedVenue(String no, long user);

    @Select("""
            SELECT id, status, amount, start_time, end_time, venue_id, expire_time, cancel_minutes, checkin_revision, checkin_deadline FROM reservation
            WHERE reservation_no = #{no} AND (#{user} IS NULL OR user_id = #{user}) FOR UPDATE
            """)
    Reservation lock(@Param("no") String no, @Param("user") Long user);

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
            UPDATE reservation SET status = 'CANCELLED', cancelled_by = #{user}, cancel_reason = #{reason}
            WHERE id = #{id} AND status IN ('PENDING_PAYMENT', 'CONFIRMED')
            """)
    int cancel(long id, long user, String reason);

    @Insert("""
            INSERT INTO reservation_event(reservation_id, actor_id, action, finance_only)
            VALUES (#{id}, #{actor}, #{action}, #{finance})
            """)
    void event(long id, Long actor, String action, boolean finance);

    @Select("SELECT EXISTS(SELECT 1 FROM reservation_checkin WHERE reservation_id=#{id})")
    boolean checkedIn(long id);
}
