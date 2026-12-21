package com.campus.sports.controller;

import com.campus.sports.service.AccountService;
import com.campus.sports.service.DashboardService;
import com.campus.sports.vo.DashboardVO;
import java.security.Principal;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DashboardController {
    private final AccountService accounts;
    private final DashboardService dashboard;

    public DashboardController(AccountService accounts, DashboardService dashboard) {
        this.accounts = accounts;
        this.dashboard = dashboard;
    }

    @GetMapping("/api/admin/overview")
    DashboardVO overview(Principal principal, @RequestParam(required = false) Integer days,
                         @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
                         @RequestParam(required = false) Long venueId) {
        return dashboard.overview(accounts.current(principal), days, from, to, venueId);
    }
}
