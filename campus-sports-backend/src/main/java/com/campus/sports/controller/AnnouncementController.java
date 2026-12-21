package com.campus.sports.controller;

import com.campus.sports.mapper.AnnouncementMapper;
import com.campus.sports.service.AccountService;
import com.campus.sports.service.AnnouncementService;
import com.campus.sports.vo.Announcement;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.utils.CampusTime.now;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api")
public class AnnouncementController {
    private final AccountService accounts;
    private final AnnouncementMapper data;
    private final AnnouncementService service;

    public AnnouncementController(AccountService accounts, AnnouncementMapper data, AnnouncementService service) {
        this.accounts = accounts;
        this.data = data;
        this.service = service;
    }

    @GetMapping("/venues/popular")
    List<AnnouncementMapper.Popular> popular() {
        return data.popular(now());
    }

    @GetMapping("/announcements")
    List<Announcement> published() {
        return data.published(now());
    }

    @GetMapping("/announcements/{id}")
    Announcement detail(@PathVariable long id) {
        var item = data.detail(id, now());
        if (item == null) throw new ResponseStatusException(NOT_FOUND, "公告已失效或不存在");
        return item;
    }

    @GetMapping("/admin/announcements")
    List<Announcement> manage() {
        return data.manage();
    }

    @PostMapping("/admin/announcements")
    @ResponseStatus(CREATED)
    void create(Principal principal, @RequestBody Announcement input) {
        service.save(accounts.current(principal), null, input);
    }

    @PutMapping("/admin/announcements/{id}")
    @ResponseStatus(NO_CONTENT)
    void edit(Principal principal, @PathVariable long id, @RequestBody Announcement input) {
        service.save(accounts.current(principal), id, input);
    }

    @PutMapping("/admin/announcements/{id}/withdraw")
    @ResponseStatus(NO_CONTENT)
    void withdraw(Principal principal, @PathVariable long id, @RequestParam int revision) {
        service.withdraw(accounts.current(principal), id, revision);
    }

    @DeleteMapping("/admin/announcements/{id}")
    @ResponseStatus(NO_CONTENT)
    void delete(Principal principal, @PathVariable long id, @RequestParam int revision) {
        service.delete(accounts.current(principal), id, revision);
    }
}
