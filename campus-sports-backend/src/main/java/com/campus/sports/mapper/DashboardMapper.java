package com.campus.sports.mapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.*;

@Mapper
public interface DashboardMapper {
    @Select("""
            SELECT COUNT(*) FROM venue v WHERE (#{openOnly} = FALSE OR v.status = 'OPEN')
            AND (#{manager} IS NULL OR EXISTS
                (SELECT 1 FROM venue_manager m WHERE m.user_id = #{manager} AND m.venue_id = v.id))
            """)
    long venues(@Param("manager") Long manager, @Param("openOnly") boolean openOnly);

    @Select("""
            SELECT COUNT(*) FROM reservation r
            WHERE (#{manager} IS NULL OR EXISTS
                (SELECT 1 FROM venue_manager m WHERE m.user_id = #{manager} AND m.venue_id = r.venue_id))
            AND (#{day} IS NULL OR (r.status = 'CONFIRMED' AND r.start_time >= #{day}
                AND r.start_time < DATE_ADD(#{day}, INTERVAL 1 DAY)))
            AND (#{pendingAt} IS NULL OR (r.status = 'PENDING_PAYMENT' AND r.expire_time > #{pendingAt}))
            """)
    long orders(@Param("manager") Long manager, @Param("day") LocalDate day, @Param("pendingAt") LocalDateTime pendingAt);

    @Select("SELECT COUNT(*) FROM sport_activity WHERE status = 'PENDING'")
    long pendingActivities();

    @Select("""
            SELECT COUNT(*) FROM reservation r
            WHERE r.status='CONFIRMED' AND r.end_time<=#{time}
            AND NOT EXISTS (SELECT 1 FROM reservation_checkin c WHERE c.reservation_id=r.id)
            AND (#{manager} IS NULL OR EXISTS
                (SELECT 1 FROM venue_manager m WHERE m.user_id=#{manager} AND m.venue_id=r.venue_id))
            """)
    long pendingVerification(Long manager, LocalDateTime time);

    @Select("SELECT COUNT(*) FROM refund_order WHERE status='FAILED'")
    long failedRefunds();

    @Select("SELECT COUNT(*) FROM refund_order WHERE status='PENDING' AND (created_at IS NULL OR created_at<=#{cutoff})")
    long overdueRefunds(LocalDateTime cutoff);
}
