package com.campus.sports.service;

import com.campus.sports.mapper.RoleMapper;
import com.campus.sports.vo.AccessOptionsVO;
import com.campus.sports.vo.MemberVO;
import com.campus.sports.vo.RoleVO;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@Service
public class RoleService {
    private final RoleMapper roles;

    public RoleService(RoleMapper roles) {
        this.roles = roles;
    }

    public List<String> permissions(MemberVO actor) {
        if (!actor.manager() && !actor.admin()) throw new ResponseStatusException(FORBIDDEN, "无后台权限");
        return roles.permissions(actor.role());
    }

    public List<String> require(MemberVO actor, String code) {
        var permissions = permissions(actor);
        if (!permissions.contains(code)) throw new ResponseStatusException(FORBIDDEN, "无操作权限");
        return permissions;
    }

    public void checkAdmin(MemberVO actor) {
        if (!actor.admin()) throw new ResponseStatusException(FORBIDDEN, "仅系统管理员可操作");
    }

    // 与账号、角色及管理范围变更互斥，不串行化不同场地的维护。
    void lockAccess(MemberVO actor) {
        roles.shareAdministration();
        if (!roles.activeRole(actor.id(), actor.role())) throw new ResponseStatusException(FORBIDDEN, "管理权限已失效");
    }

    void lockAdmin(MemberVO actor) {
        checkAdmin(actor);
        // 串行处理管理员变更并复核操作者，避免两名管理员并发互相停用。
        roles.lockAdministration();
        if (!roles.activeRole(actor.id(), "ADMIN")) throw new ResponseStatusException(FORBIDDEN, "管理权限已失效");
    }

    public AccessOptionsVO options(MemberVO actor) {
        checkAdmin(actor);
        return new AccessOptionsVO(List.of(
                new RoleVO("ADMIN", "系统管理员", roles.permissions("ADMIN")),
                new RoleVO("VENUE_MANAGER", "场馆管理员", roles.permissions("VENUE_MANAGER")),
                new RoleVO("STUDENT", "学生", roles.permissions("STUDENT"))), roles.options(), roles.venues());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void configureManager(MemberVO actor, List<String> codes) {
        lockAdmin(actor);
        if (codes == null || codes.stream().anyMatch(c -> c == null || c.isBlank())
                || codes.stream().distinct().count() != codes.size()) {
            throw new ResponseStatusException(BAD_REQUEST, "请核对权限列表");
        }
        var venueChanges = Set.of("VENUE_OPEN", "VENUE_SCHEDULE", "VENUE_PRICE", "VENUE_MAINTAIN", "VENUE_CHECKIN");
        if ((!codes.contains("VENUE_VIEW") && codes.stream().anyMatch(venueChanges::contains))
                || ((codes.contains("FINANCE_VIEW") || codes.contains("ORDER_CHECKIN")) && !codes.contains("ORDER_VIEW"))) {
            throw new ResponseStatusException(BAD_REQUEST, "请同时授予相应的查看权限");
        }
        var allowed = roles.options().stream().filter(p -> "VENUE".equals(p.type())).map(p -> p.code()).toList();
        if (!allowed.containsAll(codes)) throw new ResponseStatusException(BAD_REQUEST, "包含不可分配的权限");
        roles.clearManagerPermissions();
        for (String code : codes) {
            if (roles.grantManagerPermission(code) != 1) throw new ResponseStatusException(CONFLICT, "权限配置已变更");
        }
    }
}
