package com.campus.sports.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.sports.dto.ProfileRequest;
import com.campus.sports.entity.Account;
import org.apache.ibatis.annotations.*;

@Mapper
public interface AccountMapper extends BaseMapper<Account> {
    @Select("""
            SELECT id, username, password, status, auth_version FROM sys_user
            WHERE username = #{login} OR contact = #{login}
            """)
    Account findByLogin(String login);

    @Select("""
            SELECT r.role_code FROM sys_user_role ur JOIN sys_role r ON r.id = ur.role_id
            WHERE ur.user_id = #{id}
            """)
    String role(long id);

    @Select("""
            SELECT auth_version FROM sys_user WHERE (username = #{login} OR contact = #{login})
            AND status IN ('ACTIVE', 'INCOMPLETE')
            """)
    Long sessionVersion(String login);

    @Update("""
            UPDATE sys_user SET password=#{encoded},auth_version=auth_version+1
            WHERE id=#{id} AND auth_version=#{revision} AND status='ACTIVE'
            """)
    int changePassword(long id, long revision, String encoded);

    @Select("SELECT id FROM sys_user WHERE id = #{id} AND status = 'ACTIVE' FOR UPDATE")
    Long lockActive(long id);

    @Select("SELECT id FROM sys_user WHERE id = #{id} AND status = 'ACTIVE' FOR SHARE")
    Long shareActive(long id);

    @Update("""
            UPDATE sys_user SET username = #{profile.username}, real_name = #{profile.realName},
                student_no = #{profile.studentNo}, college = #{profile.college}, grade = #{profile.grade},
                profile_completed_at = CURRENT_TIMESTAMP, status = 'ACTIVE'
            WHERE contact = #{contact} AND status = 'INCOMPLETE' AND profile_completed_at IS NULL
            """)
    int completeProfile(@Param("contact") String contact, @Param("profile") ProfileRequest profile);

    @Insert("""
            INSERT INTO sys_user_role(user_id, role_id)
            SELECT u.id, r.id FROM sys_user u JOIN sys_role r ON r.role_code = #{role}
            WHERE u.username = #{username}
            """)
    int grantRole(@Param("username") String username, @Param("role") String role);

    @Insert("INSERT INTO venue_manager(user_id, venue_id) VALUES (#{userId}, #{venueId})")
    void assignVenue(@Param("userId") long userId, @Param("venueId") long venueId);
}
