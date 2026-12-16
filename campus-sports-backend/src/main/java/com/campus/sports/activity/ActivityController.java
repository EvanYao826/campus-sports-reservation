package com.campus.sports.activity;

import com.campus.sports.user.Accounts;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.activity.ActivityService.*;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api")
public class ActivityController {
    private final Accounts accounts;
    private final ActivityService service;

    public ActivityController(Accounts accounts, ActivityService service) {
        this.accounts = accounts;
        this.service = service;
    }

    @PostMapping("/activities")
    @ResponseStatus(CREATED)
    Map<String, Long> submit(Principal principal, @RequestBody Proposal proposal) {
        return Map.of("id", service.submit(accounts.current(principal.getName()), proposal));
    }

    @GetMapping("/activities")
    List<Activity> list(Principal principal, @RequestParam(defaultValue = "published") String scope) {
        var filter = switch (scope) {
            case "published" -> Scope.PUBLISHED;
            case "mine" -> Scope.MINE;
            case "joined" -> Scope.JOINED;
            default -> throw new ResponseStatusException(BAD_REQUEST, "未知的活动列表");
        };
        return service.list(viewer(principal), filter, null);
    }

    @GetMapping("/activities/{id}")
    Activity detail(Principal principal, @PathVariable long id) {
        return service.list(viewer(principal), Scope.DETAIL, id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "找不到该活动"));
    }

    private Accounts.Member viewer(Principal principal) {
        if (principal == null) return null;
        var member = accounts.current(principal.getName());
        return "PENDING".equals(member.role()) ? null : member;
    }

    @GetMapping("/admin/activities")
    List<Activity> reviewList(Principal principal) {
        return service.list(accounts.current(principal.getName()), Scope.ADMIN, null);
    }

    @PutMapping("/admin/activities/{id}/review")
    @ResponseStatus(NO_CONTENT)
    void review(Principal principal, @PathVariable long id, @RequestBody Review review) {
        service.review(accounts.current(principal.getName()), id, review);
    }

    @PutMapping("/activities/{id}/registration")
    @ResponseStatus(NO_CONTENT)
    void join(Principal principal, @PathVariable long id) {
        service.register(accounts.current(principal.getName()), id, true);
    }

    @DeleteMapping("/activities/{id}/registration")
    @ResponseStatus(NO_CONTENT)
    void cancel(Principal principal, @PathVariable long id) {
        service.register(accounts.current(principal.getName()), id, false);
    }
}
