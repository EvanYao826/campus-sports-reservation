package com.campus.sports.service;

import com.campus.sports.dto.StaffAccessRequest;
import com.campus.sports.dto.StaffCreateRequest;
import com.campus.sports.entity.Account;
import com.campus.sports.mapper.AccountMapper;
import com.campus.sports.mapper.AdminUserMapper;
import com.campus.sports.mapper.ActivityMapper;
import com.campus.sports.mapper.RoleMapper;
import com.campus.sports.utils.AccountRules;
import com.campus.sports.vo.*;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.utils.CampusTime.now;
import static org.springframework.http.HttpStatus.*;

@Service
public class AdminUserService {
    private final AdminUserMapper users;
    private final ActivityMapper activities;
    private final AccountMapper accounts;
    private final RoleMapper roles;
    private final RoleService access;
    private final PasswordEncoder passwords;

    public AdminUserService(AdminUserMapper users, AccountMapper accounts, RoleMapper roles,
                            RoleService access, PasswordEncoder passwords, ActivityMapper activities) {
        this.activities = activities;
        this.users = users;
        this.accounts = accounts;
        this.roles = roles;
        this.access = access;
        this.passwords = passwords;
    }

    public PageVO<AdminUserVO> list(MemberVO actor, String group, String keyword, String status, int page, int size) {
        access.checkAdmin(actor);
        if (!Set.of("students", "staff").contains(group) || !Set.of("", "ACTIVE", "DISABLED").contains(status)
                || page < 1 || size < 1 || size > 100 || keyword.length() > 64) {
            throw new ResponseStatusException(BAD_REQUEST, "请核对筛选和分页条件");
        }
        String term = keyword.strip();
        long total = users.count(group, term, status);
        return new PageVO<>(users.list(group, term, status, (long) (page - 1) * size, size), total, page, size);
    }

    public AdminUserMapper.Impact impact(MemberVO actor, long id) {
        access.checkAdmin(actor);
        if (!"STUDENT".equals(accounts.role(id))) throw new ResponseStatusException(NOT_FOUND, "学生不存在");
        return users.impact(id, now());
    }

    public List<AdminUserMapper.Signup> futureSignups(MemberVO actor, long id) {
        access.checkAdmin(actor);
        return users.futureSignups(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void release(MemberVO actor, long id, long activity, Integer revision, String reason) {
        lockTarget(actor, id);
        if (!users.disabled(id) || !"STUDENT".equals(accounts.role(id))) {
            throw new ResponseStatusException(CONFLICT, "仅可处理停用学生的报名");
        }
        if (reason == null || reason.isBlank() || reason.strip().length() > 200) {
            throw new ResponseStatusException(BAD_REQUEST, "请填写 1–200 字取消原因");
        }
        var event = activities.lockPublished(activity);
        if (event == null || !event.startTime.isAfter(now()) || revision == null || event.revision != revision
                || activities.leave(activity, id) != 1) {
            throw new ResponseStatusException(CONFLICT, "活动或报名已变化，请刷新核对");
        }
        users.notifyRelease(id, activity, actor.username(), reason.strip());
    }

    public List<Long> venueIds(MemberVO actor, long id) {
        access.checkAdmin(actor);
        checkStaff(accounts.role(id));
        return users.venueIds(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public long create(MemberVO actor, StaffCreateRequest input) {
        access.checkAdmin(actor);
        String username = AccountRules.username(input.username());
        AccountRules.checkPassword(input.password());
        Account account = new Account();
        account.username = username;
        account.password = passwords.encode(input.password());
        account.profileCompletedAt = now();

        access.lockAdmin(actor);
        validateAccess(input.role(), input.venueIds());
        try {
            accounts.insert(account);
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(CONFLICT, "用户名已被使用");
        }
        if (accounts.grantRole(username, input.role()) != 1) throw new ResponseStatusException(CONFLICT, "角色不存在");
        assignVenues(account.id, input.venueIds());
        return account.id;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void changeStatus(MemberVO actor, long id, String status) {
        if (!"ACTIVE".equals(status) && !"DISABLED".equals(status)) {
            throw new ResponseStatusException(BAD_REQUEST, "请选择启用或停用");
        }
        lockTarget(actor, id);
        users.changeStatus(id, status);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void updateAccess(MemberVO actor, long id, StaffAccessRequest input) {
        lockTarget(actor, id);
        String previous = accounts.role(id);
        checkStaff(previous);
        validateAccess(input.role(), input.venueIds());
        if (!previous.equals(input.role())) {
            if (users.changeRole(id, input.role()) != 1) throw new ResponseStatusException(CONFLICT, "角色已变更");
            users.invalidate(id);
        }
        users.clearVenues(id);
        assignVenues(id, input.venueIds());
    }

    private void lockTarget(MemberVO actor, long id) {
        access.lockAdmin(actor);
        if (actor.id() == id) throw new ResponseStatusException(CONFLICT, "不可修改自己的账号状态或权限");
        if (users.lock(id) == null) throw new ResponseStatusException(NOT_FOUND, "账号不存在或资料尚未完善");
    }

    private void checkStaff(String role) {
        if (!"ADMIN".equals(role) && !"VENUE_MANAGER".equals(role)) {
            throw new ResponseStatusException(BAD_REQUEST, "仅可设置后台管理人员的角色");
        }
    }

    private void validateAccess(String role, List<Long> venueIds) {
        checkStaff(role);
        if (venueIds == null || venueIds.stream().anyMatch(java.util.Objects::isNull) || venueIds.stream().distinct().count() != venueIds.size()) {
            throw new ResponseStatusException(BAD_REQUEST, "请核对场地列表");
        }
        if ("ADMIN".equals(role) && !venueIds.isEmpty()) {
            throw new ResponseStatusException(BAD_REQUEST, "系统管理员无需指定场地");
        }
        if (!venueIds.isEmpty() && !roles.venues().stream().map(VenueOptionVO::id).toList().containsAll(venueIds)) {
            throw new ResponseStatusException(BAD_REQUEST, "所选场地不存在");
        }
    }

    private void assignVenues(long id, List<Long> venueIds) {
        for (long venueId : venueIds) accounts.assignVenue(id, venueId);
    }
}
