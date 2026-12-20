package com.campus.sports.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.sports.entity.Activity;
import com.campus.sports.vo.ActivityVO;
import com.campus.sports.dto.ActivityChange;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface ActivityMapper extends BaseMapper<Activity> {
    List<ActivityVO> list(@Param("viewer") Long viewer, @Param("scope") String scope, @Param("id") Long id);

    @Update("""
            UPDATE sport_activity SET status = #{decision}, reviewer_id = #{reviewer},
                reviewed_at = CURRENT_TIMESTAMP, review_reason = #{reason}
            WHERE id = #{id} AND status = 'PENDING'
                AND (#{decision} = 'REJECTED' OR start_time > CURRENT_TIMESTAMP)
            """)
    int review(@Param("id") long id, @Param("reviewer") long reviewer,
               @Param("decision") String decision, @Param("reason") String reason);

    @Select("SELECT start_time,end_time,location,capacity,revision FROM sport_activity WHERE id = #{id} AND status = 'APPROVED' FOR UPDATE")
    Activity lockPublished(long id);

    @Update("""
            UPDATE sport_activity SET status=#{status},start_time=#{change.startTime},end_time=#{change.endTime},
                location=#{change.location},change_reason=#{change.reason},revision=revision+1 WHERE id=#{id}
            """)
    void change(long id, String status, ActivityChange change);

    @Insert("""
            INSERT INTO user_notice(activity_id,recipient_id,kind,message)
            SELECT #{id}, applicant_id, #{kind}, #{reason} FROM sport_activity WHERE id=#{id}
            UNION
            SELECT #{id}, user_id, #{kind}, #{reason} FROM activity_registration WHERE activity_id=#{id}
            """)
    void notifyParticipants(long id, String kind, String reason);

    record Conflict(String name, LocalDateTime startTime, LocalDateTime endTime) {}

    @Select("""
            SELECT venue_name_snapshot AS name, start_time,end_time FROM reservation
            WHERE user_id=#{user} AND start_time<#{end} AND end_time>#{start}
              AND (status='CONFIRMED' OR (status='PENDING_PAYMENT' AND expire_time>NOW()))
            UNION ALL
            SELECT a.title,a.start_time,a.end_time FROM sport_activity a
            JOIN activity_registration g ON g.activity_id=a.id
            WHERE g.user_id=#{user} AND a.status='APPROVED' AND a.start_time<#{end} AND a.end_time>#{start}
            ORDER BY start_time,end_time,name
            """)
    List<Conflict> conflicts(long user, LocalDateTime start, LocalDateTime end);

    @Select("SELECT COUNT(*) FROM activity_registration WHERE activity_id = #{id}")
    int participants(long id);

    @Select("SELECT COUNT(*) FROM activity_registration WHERE activity_id = #{id} AND user_id = #{user}")
    boolean joined(@Param("id") long id, @Param("user") long user);

    @Insert("INSERT INTO activity_registration(activity_id, user_id) VALUES (#{id}, #{user})")
    void join(@Param("id") long id, @Param("user") long user);

    @Delete("DELETE FROM activity_registration WHERE activity_id = #{id} AND user_id = #{user}")
    int leave(@Param("id") long id, @Param("user") long user);
}
