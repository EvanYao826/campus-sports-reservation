package com.campus.sports.mapper;

import com.campus.sports.vo.PermissionVO;
import com.campus.sports.vo.VenueOptionVO;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface RoleMapper {
    @Select("""
            SELECT p.permission_code FROM sys_role r
            JOIN sys_role_permission rp ON rp.role_id = r.id
            JOIN sys_permission p ON p.id = rp.permission_id
            WHERE r.role_code = #{role} ORDER BY p.id
            """)
    List<String> permissions(String role);

    @Select("SELECT permission_code AS code, permission_name AS name, type FROM sys_permission ORDER BY id")
    List<PermissionVO> options();

    @Select("SELECT id, venue_name AS name FROM venue ORDER BY id")
    List<VenueOptionVO> venues();

    @Select("SELECT id FROM sys_role WHERE role_code = 'ADMIN' FOR SHARE")
    long shareAdministration();

    @Select("""
            SELECT COUNT(*) FROM sys_user u JOIN sys_user_role ur ON ur.user_id=u.id
            JOIN sys_role r ON r.id=ur.role_id
            WHERE u.id=#{id} AND u.status='ACTIVE' AND r.role_code=#{role}
            """)
    boolean activeRole(long id, String role);

    @Select("SELECT id FROM sys_role WHERE role_code = 'ADMIN' FOR UPDATE")
    long lockAdministration();

    @Delete("DELETE FROM sys_role_permission WHERE role_id = (SELECT id FROM sys_role WHERE role_code = 'VENUE_MANAGER')")
    void clearManagerPermissions();

    @Insert("""
            INSERT INTO sys_role_permission(role_id, permission_id)
            SELECT r.id, p.id FROM sys_role r CROSS JOIN sys_permission p
            WHERE r.role_code = 'VENUE_MANAGER' AND p.type = 'VENUE' AND p.permission_code = #{code}
            """)
    int grantManagerPermission(String code);
}
