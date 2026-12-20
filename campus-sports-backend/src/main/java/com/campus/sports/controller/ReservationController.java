package com.campus.sports.controller;

import com.campus.sports.dto.ReservationRequest;
import com.campus.sports.service.AccountService;
import com.campus.sports.service.CancellationService;
import com.campus.sports.service.ReservationService;
import com.campus.sports.vo.ReservationCreatedVO;
import com.campus.sports.vo.ReservationVO;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ReservationController {
    private final AccountService accounts;
    private final ReservationService reservations;
    private final CancellationService cancellations;

    public ReservationController(AccountService accounts, ReservationService reservations, CancellationService cancellations) {
        this.cancellations = cancellations;
        this.accounts = accounts;
        this.reservations = reservations;
    }

    @PostMapping("/reservations")
    @ResponseStatus(HttpStatus.CREATED)
    ReservationCreatedVO create(Principal principal, @RequestBody ReservationRequest input) {
        return new ReservationCreatedVO(reservations.reserve(accounts.current(principal).id(), input));
    }

    @GetMapping({"/reservations/my", "/admin/reservations"})
    List<ReservationVO> orders(Principal principal) {
        return reservations.orders(accounts.current(principal));
    }

    @PutMapping("/reservations/{no}/cancel")
    CancellationService.Result cancel(Principal principal, @PathVariable String no) {
        return cancellations.cancel(accounts.current(principal), no, null);
    }

    record Bookings(java.time.LocalDateTime now, List<ReservationVO> items) {}

    @GetMapping("/reservations/mine")
    Bookings mine(Principal principal) {
        return new Bookings(com.campus.sports.utils.CampusTime.now(), orders(principal));
    }
}
