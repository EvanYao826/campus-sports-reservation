package com.campus.sports.controller;

import com.campus.sports.dto.ReservationRequest;
import com.campus.sports.service.AccountService;
import com.campus.sports.service.ReservationLifecycleService;
import com.campus.sports.service.ReservationService;
import com.campus.sports.vo.ReservationCreatedVO;
import com.campus.sports.vo.ReservationVO;
import com.campus.sports.vo.StatusVO;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ReservationController {
    private final AccountService accounts;
    private final ReservationService reservations;
    private final ReservationLifecycleService lifecycle;

    public ReservationController(AccountService accounts, ReservationService reservations, ReservationLifecycleService lifecycle) {
        this.lifecycle = lifecycle;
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
    StatusVO cancel(Principal principal, @PathVariable String no) {
        return new StatusVO(lifecycle.cancel(accounts.current(principal).id(), no).name());
    }
}
