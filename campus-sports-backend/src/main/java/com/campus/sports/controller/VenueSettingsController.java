package com.campus.sports.controller;

import com.campus.sports.dto.VenueSettings.*;
import com.campus.sports.service.AccountService;
import com.campus.sports.service.VenueSettingsService;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/admin")
public class VenueSettingsController {
    private final AccountService accounts;
    private final VenueSettingsService service;

    public VenueSettingsController(AccountService accounts, VenueSettingsService service) {
        this.accounts = accounts;
        this.service = service;
    }

    @GetMapping("/categories")
    List<CategoryItem> categories(Principal principal) {
        return service.categories(accounts.current(principal));
    }

    @PostMapping("/categories")
    @ResponseStatus(CREATED)
    Created createCategory(Principal principal, @RequestBody Category item) {
        return service.category(accounts.current(principal), null, item);
    }

    @PutMapping("/categories/{id}")
    Created editCategory(Principal principal, @PathVariable long id, @RequestBody Category item) {
        return service.category(accounts.current(principal), id, item);
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(NO_CONTENT)
    void remove(Principal principal, @PathVariable long id) {
        service.remove(accounts.current(principal), id);
    }

    @PostMapping(value = "/venues", consumes = APPLICATION_JSON_VALUE)
    @ResponseStatus(CREATED)
    Created createVenue(Principal principal, @RequestBody Details item) {
        return service.venue(accounts.current(principal), null, item, null);
    }

    @PutMapping(value = "/venues/{id}", consumes = APPLICATION_JSON_VALUE)
    Created editVenue(Principal principal, @PathVariable long id, @RequestBody Details item) {
        return service.venue(accounts.current(principal), id, item, null);
    }

    @PostMapping(value = "/venues", consumes = MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(CREATED)
    Created createWithPhoto(Principal principal, @RequestPart Details details, @RequestPart MultipartFile photo) {
        return service.venue(accounts.current(principal), null, details, photo);
    }

    @PutMapping(value = "/venues/{id}", consumes = MULTIPART_FORM_DATA_VALUE)
    Created editWithPhoto(Principal principal, @PathVariable long id, @RequestPart Details details,
                          @RequestPart MultipartFile photo) {
        return service.venue(accounts.current(principal), id, details, photo);
    }

    @GetMapping("/venues/{id}/settings")
    Configuration settings(Principal principal, @PathVariable long id) {
        return service.configuration(accounts.current(principal), id);
    }

    @PutMapping("/venues/{id}/schedule")
    @ResponseStatus(NO_CONTENT)
    void schedule(Principal principal, @PathVariable long id, @RequestBody Calendar input) {
        service.schedule(accounts.current(principal), id, input);
    }

    @PutMapping("/venues/{id}/prices")
    @ResponseStatus(NO_CONTENT)
    void prices(Principal principal, @PathVariable long id, @RequestBody Prices input) {
        service.prices(accounts.current(principal), id, input);
    }

    @PutMapping("/venues/{id}/policy")
    @ResponseStatus(NO_CONTENT)
    void policy(Principal principal, @PathVariable long id, @RequestBody Policy input) {
        service.policy(accounts.current(principal), id, input);
    }
}
