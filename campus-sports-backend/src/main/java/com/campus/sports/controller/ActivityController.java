package com.campus.sports.controller;

import com.campus.sports.dto.ActivityRequest;
import com.campus.sports.dto.ActivityChange;
import org.springframework.http.ResponseEntity;
import java.util.Map;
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

    @PutMapping("/admin/activities/{id}/arrangement")
    @ResponseStatus(NO_CONTENT)
    void change(Principal principal, @PathVariable long id, @RequestBody ActivityChange input) {
        service.change(accounts.current(principal), id, input);
    }

    @PutMapping("/activities/{id}/registration")
    ResponseEntity<?> join(Principal principal, @PathVariable long id,
            @RequestBody(required = false) ActivityService.Confirmation input) {
        var conflicts = service.register(accounts.current(principal), id, true, input);
        return conflicts.isEmpty() ? ResponseEntity.noContent().build()
                : ResponseEntity.status(CONFLICT).body(Map.of(
                        "message", "与已有安排冲突，请确认后再报名", "conflicts", conflicts));
    }

    @DeleteMapping("/activities/{id}/registration")
    @ResponseStatus(NO_CONTENT)
    void cancel(Principal principal, @PathVariable long id) {
        service.register(accounts.current(principal), id, false, null);
    }
}
