package com.campus.sports.mapper;

import com.campus.sports.vo.UserNoticeVO;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface UserNoticeMapper {
    @Insert("""
            INSERT INTO user_notice(maintenance_id,reservation_id) VALUES (#{plan},#{order})
            """)
    void notifyCancellation(long plan, long order);

    @Select("""
            SELECT n.id, n.activity_id, r.reservation_no, COALESCE(r.venue_name_snapshot,a.title) AS venue_name,
                   COALESCE(r.start_time,a.start_time) AS start_time, COALESCE(r.end_time,a.end_time) AS end_time,
                   n.kind, CASE WHEN n.kind='UPCOMING' AND r.start_time<=NOW() THEN '场次已开始，请及时签到'
                          ELSE COALESCE(n.message,m.reason) END AS reason, n.created_at, n.read_at, n.revision
            FROM user_notice n LEFT JOIN reservation r ON r.id=n.reservation_id
            LEFT JOIN sport_activity a ON a.id=n.activity_id
            LEFT JOIN venue_maintenance m ON m.id=n.maintenance_id
            WHERE COALESCE(r.user_id,n.recipient_id)=#{user} AND (n.kind<>'UPCOMING' OR (r.status='CONFIRMED' AND r.checkin_deadline>NOW()
               AND NOT EXISTS (SELECT 1 FROM reservation_checkin c WHERE c.reservation_id=r.id)))
            ORDER BY n.created_at DESC,n.id DESC
            """)
    List<UserNoticeVO> mine(long user);

    @Select("""
            SELECT COUNT(*) FROM user_notice n LEFT JOIN reservation r ON r.id=n.reservation_id
            WHERE COALESCE(r.user_id,n.recipient_id)=#{user} AND n.read_at IS NULL
              AND (n.kind<>'UPCOMING' OR (r.status='CONFIRMED' AND r.checkin_deadline>NOW()
                 AND NOT EXISTS (SELECT 1 FROM reservation_checkin c WHERE c.reservation_id=r.id)))
            """)
    int unread(long user);

    @Update("""
            UPDATE user_notice n LEFT JOIN reservation r ON r.id=n.reservation_id
            SET n.read_at=COALESCE(n.read_at,CURRENT_TIMESTAMP)
            WHERE n.id=#{id} AND COALESCE(r.user_id,n.recipient_id)=#{user} AND n.revision=#{revision}
            """)
    int read(long user, long id, int revision);

    @Select("""
            SELECT n.revision FROM user_notice n LEFT JOIN reservation r ON r.id=n.reservation_id
            WHERE n.id=#{id} AND COALESCE(r.user_id,n.recipient_id)=#{user}
            """)
    Integer revision(long user, long id);

    @Insert("""
            INSERT INTO user_notice(reservation_id, kind, message) VALUES (#{id}, #{kind}, #{message})
            """)
    void send(long id, String kind, String message);

    // 维护清退与人工取消已有一条消息。退款成功后更新同一条，避免重复推送。
    @Update("""
            UPDATE user_notice SET kind=IF(maintenance_id IS NULL,'REFUNDED','MAINTENANCE_REFUNDED'),
                read_at=NULL, created_at=CURRENT_TIMESTAMP, revision=revision+1
            WHERE reservation_id=#{id} AND kind IN ('MAINTENANCE','ADMIN_CANCELLED')
            """)
    int refund(long id);

    @Select("""
            SELECT r.id FROM reservation r WHERE r.status='CONFIRMED'
              AND r.checkin_deadline>NOW() AND r.start_time<=DATE_ADD(NOW(),INTERVAL 15 MINUTE)
              AND NOT EXISTS (SELECT 1 FROM reservation_checkin c WHERE c.reservation_id=r.id)
              AND NOT EXISTS (SELECT 1 FROM user_notice n WHERE n.reservation_id=r.id AND n.kind='UPCOMING')
            ORDER BY r.start_time,r.id LIMIT 100 FOR UPDATE SKIP LOCKED
            """)
    List<Long> upcoming();

}
