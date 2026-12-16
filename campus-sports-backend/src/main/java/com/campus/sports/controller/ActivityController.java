package com.campus.sports.controller;

import com.campus.sports.dto.ActivityRequest;
import com.campus.sports.dto.ActivityReviewRequest;
import com.campus.sports.service.AccountService;
import com.campus.sports.service.ActivityService;
import com.campus.sports.vo.ActivityCreatedVO;
import com.campus.sports.vo.ActivityVO;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api")
public class ActivityController {
    private final AccountService accounts;
    private final ActivityService service;

    public ActivityController(AccountService accounts, ActivityService service) {
        this.accounts = accounts;
        this.service = service;
    }

    @PostMapping("/activities")
    @ResponseStatus(CREATED)
    ActivityCreatedVO submit(Principal principal, @RequestBody ActivityRequest proposal) {
        return new ActivityCreatedVO(service.submit(accounts.current(principal), proposal));
    }

    @GetMapping("/activities")
    List<ActivityVO> list(Principal principal, @RequestParam(defaultValue = "published") String scope) {
        return service.list(accounts.viewer(principal), scope);
    }

    @GetMapping("/activities/{id}")
    ActivityVO detail(Principal principal, @PathVariable long id) {
        return service.detail(accounts.viewer(principal), id);
    }

    @GetMapping("/admin/activities")
    List<ActivityVO> reviewList(Principal principal) {
        return service.reviewList(accounts.current(principal));
    }

    @PutMapping("/admin/activities/{id}/review")
    @ResponseStatus(NO_CONTENT)
    void review(Principal principal, @PathVariable long id, @RequestBody ActivityReviewRequest review) {
        service.review(accounts.current(principal), id, review);
    }

    @PutMapping("/activities/{id}/registration")
    @ResponseStatus(NO_CONTENT)
    void join(Principal principal, @PathVariable long id) {
        service.register(accounts.current(principal), id, true);
    }

    @DeleteMapping("/activities/{id}/registration")
    @ResponseStatus(NO_CONTENT)
    void cancel(Principal principal, @PathVariable long id) {
        service.register(accounts.current(principal), id, false);
    }
}
