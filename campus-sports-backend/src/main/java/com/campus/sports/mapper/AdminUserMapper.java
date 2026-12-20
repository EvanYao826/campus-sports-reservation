package com.campus.sports.mapper;

import com.campus.sports.vo.AdminUserVO;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface AdminUserMapper {
    long count(@Param("group") String group, @Param("keyword") String keyword, @Param("status") String status);

    List<AdminUserVO> list(@Param("group") String group, @Param("keyword") String keyword,
                           @Param("status") String status, @Param("offset") long offset, @Param("size") int size);

    record Signup(long id, String title, java.time.LocalDateTime startTime, int revision) {}

    @Select("""
            SELECT a.id,a.title,a.start_time,a.revision FROM activity_registration g
            JOIN sport_activity a ON a.id=g.activity_id WHERE g.user_id=#{id}
            AND a.status='APPROVED' AND a.start_time>NOW() ORDER BY a.start_time
            """)
    List<Signup> futureSignups(long id);

    @Select("SELECT status='DISABLED' FROM sys_user WHERE id=#{id}")
    boolean disabled(long id);

    @Insert("""
            INSERT INTO user_notice(activity_id,recipient_id,kind,message)
            VALUES(#{activity},#{id},'REGISTRATION_RELEASED',CONCAT('账号停用期间，管理员 ',#{actor},' 核实后取消报名。',#{reason}))
            """)
    void notifyRelease(long id, long activity, String actor, String reason);

    record Impact(long pending, long confirmed, long inProgress, long joined, long hosted) {}

    @Select("""
            SELECT COUNT(CASE WHEN status='PENDING_PAYMENT' AND expire_time>#{now} THEN 1 END) AS pending,
                   COUNT(CASE WHEN status='CONFIRMED' AND start_time>#{now} THEN 1 END) AS confirmed,
                   COUNT(CASE WHEN status='CONFIRMED' AND start_time<=#{now} THEN 1 END) AS in_progress,
                   (SELECT COUNT(*) FROM activity_registration g JOIN sport_activity a ON a.id=g.activity_id
                    WHERE g.user_id=#{id} AND a.status='APPROVED' AND a.end_time>#{now}) AS joined,
                   (SELECT COUNT(*) FROM sport_activity WHERE applicant_id=#{id} AND status IN ('PENDING','APPROVED')
                    AND end_time>#{now}) AS hosted
            FROM reservation WHERE user_id=#{id} AND end_time>#{now}
            """)
    Impact impact(long id, java.time.LocalDateTime now);

    @Select("SELECT id FROM sys_user WHERE id = #{id} AND status IN ('ACTIVE', 'DISABLED') FOR UPDATE")
    Long lock(long id);

    @Update("""
            UPDATE sys_user SET status = #{status}, auth_version = auth_version + 1
            WHERE id = #{id} AND status <> #{status}
            """)
    void changeStatus(@Param("id") long id, @Param("status") String status);

    @Update("""
            UPDATE sys_user_role SET role_id = (SELECT id FROM sys_role WHERE role_code = #{role})
            WHERE user_id = #{id}
            """)
    int changeRole(@Param("id") long id, @Param("role") String role);

    @Update("UPDATE sys_user SET auth_version = auth_version + 1 WHERE id = #{id}")
    void invalidate(long id);

    @Select("SELECT venue_id FROM venue_manager WHERE user_id = #{id} ORDER BY venue_id")
    List<Long> venueIds(long id);

    @Delete("DELETE FROM venue_manager WHERE user_id = #{id}")
    void clearVenues(long id);
}
