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
            SELECT n.id, r.reservation_no, r.venue_name_snapshot AS venue_name, r.start_time, r.end_time,
                   m.reason, n.created_at, n.read_at
            FROM user_notice n JOIN reservation r ON r.id=n.reservation_id
            JOIN venue_maintenance m ON m.id=n.maintenance_id
            WHERE r.user_id=#{user} ORDER BY n.id DESC
            """)
    List<UserNoticeVO> mine(long user);

    @Select("SELECT COUNT(*) FROM user_notice n JOIN reservation r ON r.id=n.reservation_id WHERE r.user_id=#{user} AND n.read_at IS NULL")
    int unread(long user);

    @Update("""
            UPDATE user_notice n JOIN reservation r ON r.id=n.reservation_id
            SET n.read_at=COALESCE(n.read_at,CURRENT_TIMESTAMP) WHERE n.id=#{id} AND r.user_id=#{user}
            """)
    int read(long user, long id);
}
