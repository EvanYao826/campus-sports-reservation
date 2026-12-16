package com.campus.sports.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.sports.entity.Activity;
import com.campus.sports.vo.ActivityVO;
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

    @Select("SELECT start_time, capacity FROM sport_activity WHERE id = #{id} AND status = 'APPROVED' FOR UPDATE")
    Activity lockPublished(long id);

    @Select("SELECT COUNT(*) FROM activity_registration WHERE activity_id = #{id}")
    int participants(long id);

    @Select("SELECT COUNT(*) FROM activity_registration WHERE activity_id = #{id} AND user_id = #{user}")
    boolean joined(@Param("id") long id, @Param("user") long user);

    @Insert("INSERT INTO activity_registration(activity_id, user_id) VALUES (#{id}, #{user})")
    void join(@Param("id") long id, @Param("user") long user);

    @Delete("DELETE FROM activity_registration WHERE activity_id = #{id} AND user_id = #{user}")
    void leave(@Param("id") long id, @Param("user") long user);
}
