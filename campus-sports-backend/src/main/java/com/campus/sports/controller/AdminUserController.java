package com.campus.sports.controller;

import com.campus.sports.dto.*;
import com.campus.sports.mapper.AdminUserMapper;
import com.campus.sports.service.AccountService;
import com.campus.sports.service.AdminUserService;
import com.campus.sports.service.RoleService;
import com.campus.sports.vo.AccessOptionsVO;
import com.campus.sports.vo.AdminUserCreatedVO;
import com.campus.sports.vo.AdminUserVO;
import com.campus.sports.vo.PageVO;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/admin")
public class AdminUserController {
    private final AccountService accounts;
    private final AdminUserService users;
    private final RoleService roles;

    public AdminUserController(AccountService accounts, AdminUserService users, RoleService roles) {
        this.accounts = accounts;
        this.users = users;
        this.roles = roles;
    }

    @GetMapping("/users")
    PageVO<AdminUserVO> list(Principal principal, @RequestParam String group,
                             @RequestParam(defaultValue = "") String keyword,
                             @RequestParam(defaultValue = "") String status,
                             @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "10") int size) {
        return users.list(accounts.current(principal), group, keyword, status, page, size);
    }

    @PostMapping("/users/staff")
    @ResponseStatus(CREATED)
    AdminUserCreatedVO create(Principal principal, @RequestBody StaffCreateRequest input) {
        return new AdminUserCreatedVO(Long.toString(users.create(accounts.current(principal), input)));
    }

    @GetMapping("/users/{id}/impact")
    AdminUserMapper.Impact impact(Principal principal, @PathVariable long id) {
        return users.impact(accounts.current(principal), id);
    }

    @GetMapping("/users/{id}/signups")
    List<AdminUserMapper.Signup> signups(Principal principal, @PathVariable long id) {
        return users.futureSignups(accounts.current(principal), id);
    }

    record Release(Integer revision, String reason) {}

    @PutMapping("/users/{id}/signups/{activity}/release")
    @ResponseStatus(NO_CONTENT)
    void release(Principal principal, @PathVariable long id, @PathVariable long activity, @RequestBody Release input) {
        users.release(accounts.current(principal), id, activity, input.revision(), input.reason());
    }

    @PutMapping("/users/{id}/status")
    @ResponseStatus(NO_CONTENT)
    void status(Principal principal, @PathVariable long id, @RequestBody AccountStatusRequest input) {
        users.changeStatus(accounts.current(principal), id, input.status());
    }

    @GetMapping("/users/{id}/venues")
    List<Long> venues(Principal principal, @PathVariable long id) {
        return users.venueIds(accounts.current(principal), id);
    }

    @PutMapping("/users/{id}/access")
    @ResponseStatus(NO_CONTENT)
    void access(Principal principal, @PathVariable long id, @RequestBody StaffAccessRequest input) {
        users.updateAccess(accounts.current(principal), id, input);
    }

    @GetMapping("/roles")
    AccessOptionsVO roles(Principal principal) {
        return roles.options(accounts.current(principal));
    }

    @PutMapping("/roles/VENUE_MANAGER/permissions")
    @ResponseStatus(NO_CONTENT)
    void permissions(Principal principal, @RequestBody PermissionsRequest input) {
        roles.configureManager(accounts.current(principal), input.permissions());
    }
}
