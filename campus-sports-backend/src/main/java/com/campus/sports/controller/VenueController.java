package com.campus.sports.controller;

import com.campus.sports.dto.VenueOpeningRequest;
import com.campus.sports.service.AccountService;
import com.campus.sports.service.VenueService;
import com.campus.sports.vo.*;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.*;

import static com.campus.sports.utils.CampusTime.now;

@RestController
@RequestMapping("/api")
public class VenueController {
    private final AccountService accounts;
    private final VenueService venues;

    public VenueController(AccountService accounts, VenueService venues) {
        this.accounts = accounts;
        this.venues = venues;
    }

    @GetMapping("/venues")
    VenueListVO list(Principal principal, @RequestParam(required = false) LocalDate date,
                     @RequestParam(required = false) Integer minutes) {
        var viewer = accounts.viewer(principal);
        return venues.browse(date, minutes, viewer == null ? 0 : viewer.id());
    }

    @GetMapping("/venues/{id}/availability")
    ScheduleVO availability(Principal principal, @PathVariable long id, @RequestParam LocalDate date,
                          @RequestParam int minutes) {
        var viewer = accounts.viewer(principal);
        return venues.availability(id, viewer == null ? 0 : viewer.id(), date, minutes, now());
    }

    @GetMapping("/admin/venues")
    List<VenueDayVO> managed(Principal principal) {
        return venues.managed(accounts.current(principal));
    }

    @PutMapping("/admin/venues/{id}/opening")
    void opening(Principal principal, @PathVariable long id, @RequestBody VenueOpeningRequest input) {
        venues.changeOpening(accounts.current(principal), id, input.open());
    }

    @GetMapping("/venues/{id}/reviews")
    VenueService.Reviews reviews(@PathVariable long id, @RequestParam(defaultValue="0") int rating,
                                 @RequestParam(defaultValue="1") int page) {
        return venues.reviews(null, id, rating, page);
    }

    @GetMapping("/admin/venues/{id}/reviews")
    VenueService.Reviews managedReviews(Principal principal, @PathVariable long id,
                                       @RequestParam(defaultValue="0") int rating, @RequestParam(defaultValue="1") int page) {
        return venues.reviews(accounts.current(principal), id, rating, page);
    }
}
