package com.campus.sports.mapper;

import com.campus.sports.entity.Reservation;
import com.campus.sports.vo.MaintenanceVO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface MaintenanceMapper {
    @Select("""
            SELECT m.id, m.venue_id, v.venue_name, m.start_time, m.end_time, m.reason,
                CASE WHEN m.status='REVOKED' THEN 'REVOKED' WHEN m.end_time<=#{time} THEN 'ENDED'
                     WHEN m.start_time<=#{time} THEN 'ACTIVE' ELSE 'PLANNED' END AS status,
                u.username AS operator, m.created_at,
                (SELECT COUNT(*) FROM user_notice n WHERE n.maintenance_id=m.id) AS affected,
                m.replaces_id, a.username AS revoked_by, m.revoked_at
            FROM venue_maintenance m JOIN venue v ON v.id=m.venue_id JOIN sys_user u ON u.id=m.operator_id
            LEFT JOIN sys_user a ON a.id=m.revoked_by
            WHERE #{manager} IS NULL OR EXISTS
                (SELECT 1 FROM venue_manager WHERE venue_id=m.venue_id AND user_id=#{manager})
            ORDER BY m.id DESC
            """)
    List<MaintenanceVO> list(Long manager, LocalDateTime time);

    @Select("SELECT venue_id FROM venue_maintenance WHERE id=#{id}")
    Long venue(long id);

    @Select("""
            SELECT COUNT(*) FROM venue_maintenance WHERE id=#{id} AND venue_id=#{venue}
            AND status='PLANNED' AND start_time>#{time}
            """)
    boolean editable(long id, long venue, LocalDateTime time);

    @Select("""
            SELECT COUNT(*) FROM venue_maintenance WHERE venue_id=#{venue} AND status IN ('PLANNED','ACTIVE')
            AND start_time<#{end} AND end_time>#{start} AND (#{exclude} IS NULL OR id<>#{exclude})
            """)
    boolean overlaps(long venue, LocalDateTime start, LocalDateTime end, Long exclude);

    @Select("SELECT COALESCE(MAX(id),0) FROM venue_maintenance WHERE venue_id=#{venue}")
    long latest(long venue);

    @Select("""
            SELECT id, reservation_no, user_id, start_time, status, amount, expire_time
            FROM reservation WHERE venue_id=#{venue} AND status IN ('PENDING_PAYMENT','CONFIRMED')
            AND start_time < #{end} AND end_time > #{start} ORDER BY id
            """)
    List<Reservation> intersecting(long venue, LocalDateTime start, LocalDateTime end);

    @Select("""
            SELECT id, reservation_no, user_id, start_time, status, amount, expire_time
            FROM reservation WHERE id=#{id} FOR UPDATE
            """)
    Reservation lockOrder(long id);

    @Select("""
            SELECT EXISTS(SELECT 1 FROM reservation_checkin c JOIN reservation r ON r.id=c.reservation_id
            WHERE r.venue_id=#{venue} AND r.status='CONFIRMED' AND r.start_time<#{end} AND r.end_time>#{start})
            """)
    boolean checkedIn(long venue, LocalDateTime start, LocalDateTime end);

    @Insert("""
            INSERT INTO venue_maintenance(venue_id, operator_id, start_time, end_time, reason, status, created_at, replaces_id)
            VALUES (#{venue}, #{actor}, #{start}, #{end}, #{reason}, 'PLANNED', #{time}, #{replaceId})
            """)
    void create(long venue, long actor, LocalDateTime start, LocalDateTime end, String reason,
                LocalDateTime time, Long replaceId);

    @Select("SELECT LAST_INSERT_ID()")
    long createdId();

    @Update("""
            UPDATE venue_maintenance SET status='REVOKED', revoked_by=#{actor}, revoked_at=#{time}
            WHERE id=#{id} AND status IN ('PLANNED','ACTIVE') AND end_time>#{time}
            """)
    int revoke(long id, long actor, LocalDateTime time);
}
