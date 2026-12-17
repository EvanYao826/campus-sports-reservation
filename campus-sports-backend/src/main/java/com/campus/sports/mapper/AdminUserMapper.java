package com.campus.sports.mapper;

import com.campus.sports.vo.AdminUserVO;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface AdminUserMapper {
    long count(@Param("group") String group, @Param("keyword") String keyword, @Param("status") String status);

    List<AdminUserVO> list(@Param("group") String group, @Param("keyword") String keyword,
                           @Param("status") String status, @Param("offset") long offset, @Param("size") int size);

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
