package com.campus.sports.service;

import com.campus.sports.mapper.AdminUserMapper;
import com.campus.sports.mapper.DashboardMapper;
import com.campus.sports.vo.DashboardVO;
import com.campus.sports.vo.MemberVO;
import org.springframework.stereotype.Service;

import static com.campus.sports.utils.CampusTime.now;

@Service
public class DashboardService {
    private final RoleService roles;
    private final DashboardMapper data;
    private final AdminUserMapper users;

    public DashboardService(RoleService roles, DashboardMapper data, AdminUserMapper users) {
        this.roles = roles;
        this.data = data;
        this.users = users;
    }

    public DashboardVO overview(MemberVO actor) {
        var permissions = roles.permissions(actor);
        Long manager = actor.manager() ? actor.id() : null;
        boolean venues = permissions.contains("VENUE_VIEW");
        boolean orders = permissions.contains("ORDER_VIEW");
        var time = now();
        return new DashboardVO(permissions,
                venues ? data.venues(manager, false) : null,
                venues ? data.venues(manager, true) : null,
                orders ? data.orders(manager, null, null) : null,
                orders ? data.orders(manager, time.toLocalDate(), null) : null,
                orders ? data.orders(manager, null, time) : null,
                actor.admin() ? users.count("students", "", "ACTIVE") : null,
                actor.admin() ? users.count("staff", "", "ACTIVE") : null,
                actor.admin() ? data.pendingActivities() : null);
    }
}
