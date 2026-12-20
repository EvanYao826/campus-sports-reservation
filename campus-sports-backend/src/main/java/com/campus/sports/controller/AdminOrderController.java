package com.campus.sports.controller;

import com.campus.sports.dto.AdminCancellation;
import com.campus.sports.service.*;
import com.campus.sports.vo.*;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminOrderController {
    private final AccountService accounts;
    private final AdminOrderService orders;
    private final CancellationService cancellations;
    private final RefundService refunds;

    public AdminOrderController(AccountService accounts, AdminOrderService orders,
                                CancellationService cancellations, RefundService refunds) {
        this.accounts = accounts;
        this.orders = orders;
        this.cancellations = cancellations;
        this.refunds = refunds;
    }

    @GetMapping("/orders")
    PageVO<AdminOrder> list(Principal principal, @RequestParam(defaultValue = "orders") String view,
                            @RequestParam(defaultValue = "") String keyword, @RequestParam(defaultValue = "") String status,
                            @RequestParam(required = false) Long venueId,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                            @RequestParam(defaultValue = "1") int page,
                            @RequestParam(defaultValue = "10") int size) {
        return orders.list(accounts.current(principal), view, keyword, status, venueId, from, to, page, size);
    }

    @GetMapping("/orders/venues")
    List<VenueOptionVO> venues(Principal principal) {
        return orders.venues(accounts.current(principal));
    }

    @GetMapping("/orders/{no}")
    AdminOrder.Detail detail(Principal principal, @PathVariable String no) {
        return orders.detail(accounts.current(principal), no);
    }

    @PutMapping("/orders/{no}/cancel")
    CancellationService.Result cancel(Principal principal, @PathVariable String no, @RequestBody AdminCancellation input) {
        return cancellations.cancel(accounts.current(principal), no, input, input.expectedStatus());
    }

    @PutMapping("/refunds/{no}/retry")
    StatusVO retry(Principal principal, @PathVariable String no) {
        return new StatusVO(refunds.retry(accounts.current(principal), no));
    }
}
