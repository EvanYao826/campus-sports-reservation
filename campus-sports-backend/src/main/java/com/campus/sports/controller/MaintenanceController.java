package com.campus.sports.controller;

import com.campus.sports.dto.MaintenanceRequest;
import com.campus.sports.service.AccountService;
import com.campus.sports.service.MaintenanceService;
import com.campus.sports.service.UserNoticeService;
import com.campus.sports.vo.MaintenanceVO;
import com.campus.sports.vo.UserNoticeVO;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api")
public class MaintenanceController {
    private final AccountService accounts;
    private final MaintenanceService maintenance;
    private final UserNoticeService notices;

    public MaintenanceController(AccountService accounts, MaintenanceService maintenance, UserNoticeService notices) {
        this.accounts = accounts;
        this.maintenance = maintenance;
        this.notices = notices;
    }

    @GetMapping("/admin/maintenance")
    List<MaintenanceVO> list(Principal principal) {
        return maintenance.list(accounts.current(principal));
    }

    @PostMapping("/admin/maintenance/preview")
    MaintenanceVO.Preview preview(Principal principal, @RequestBody MaintenanceRequest request) {
        return maintenance.preview(accounts.current(principal), request);
    }

    @PostMapping("/admin/maintenance")
    @ResponseStatus(CREATED)
    MaintenanceVO.Created save(Principal principal, @RequestBody MaintenanceRequest request) {
        return maintenance.save(accounts.current(principal), request);
    }

    @PutMapping("/admin/maintenance/{id}/revoke")
    @ResponseStatus(NO_CONTENT)
    void revoke(Principal principal, @PathVariable long id) {
        maintenance.revoke(accounts.current(principal), id);
    }

    @GetMapping("/notices/my")
    List<UserNoticeVO> mine(Principal principal) {
        return notices.mine(accounts.current(principal).id());
    }

    @GetMapping("/notices/unread")
    int unread(Principal principal) {
        return notices.unread(accounts.current(principal).id());
    }

    record ReadNotice(Integer revision) {}

    @PutMapping("/notices/{id}/read")
    @ResponseStatus(NO_CONTENT)
    void read(Principal principal, @PathVariable long id, @RequestBody ReadNotice input) {
        notices.read(accounts.current(principal).id(), id, input.revision());
    }
}
