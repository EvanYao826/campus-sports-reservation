package com.campus.sports.reservation;

import com.campus.sports.user.Accounts;
import com.campus.sports.venue.VenueService;
import java.security.Principal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class ReservationController {
    private final Accounts accounts;
    private final VenueService venues;
    private final ReservationService reservations;
    private final JdbcTemplate db;

    public ReservationController(Accounts accounts, VenueService venues, ReservationService reservations, JdbcTemplate db) {
        this.accounts=accounts;
        this.venues=venues;
        this.reservations=reservations;
        this.db=db;
    }

    @GetMapping("/venues")
    Object venues() {
        var now=VenueService.now();
        return Map.of("now",now,"items",venues.list(null,now.toLocalDate()));
    }

    @GetMapping("/venues/{id}/availability")
    Object availability(Principal principal,@PathVariable long id,@RequestParam LocalDate date,@RequestParam int minutes) {
        long user=principal==null ? 0 : accounts.current(principal.getName()).id();
        return venues.availability(id,user,date,minutes,VenueService.now());
    }

    @PostMapping("/reservations")
    @ResponseStatus(HttpStatus.CREATED)
    Object create(Principal principal,@RequestBody ReservationService.Booking input) {
        return Map.of("reservationNo",reservations.reserve(accounts.current(principal.getName()).id(),input));
    }

    @GetMapping({"/reservations/my","/admin/reservations"})
    Object orders(Principal principal) {
        return reservations.orders(accounts.current(principal.getName()));
    }

    @PutMapping("/reservations/{no}/cancel")
    Object cancel(Principal principal,@PathVariable String no) {
        return Map.of("status",reservations.cancel(accounts.current(principal.getName()).id(),no));
    }

    @GetMapping("/admin/venues")
    Object managed(Principal principal) {
        return venues.list(accounts.current(principal.getName()),VenueService.now().toLocalDate());
    }

    record Opening(boolean open) {}
    @PutMapping("/admin/venues/{id}/opening")
    void opening(Principal principal,@PathVariable long id,@RequestBody Opening input) {
        var actor=accounts.current(principal.getName());
        if (!actor.role().equals("ADMIN"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"仅系统管理员可更改场地开放状态");
        db.update("UPDATE venue SET status=? WHERE id=?",input.open ? "OPEN" : "CLOSED",id);
    }
}

@RestController
@Profile("demo")
class MockPaymentController {
    private final Accounts accounts;
    private final ReservationService service;
    MockPaymentController(Accounts accounts, ReservationService service) {
        this.accounts=accounts;
        this.service=service;
    }

    record Attempt(String reservationNo,String paymentNo,boolean success) {}
    @PostMapping("/api/payments/mock")
    Object mock(Principal principal,@RequestBody Attempt input) {
        return Map.of("status",service.simulate(accounts.current(principal.getName()).id(),
                input.reservationNo,input.paymentNo,input.success));
    }
}
