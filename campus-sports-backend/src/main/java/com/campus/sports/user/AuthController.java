package com.campus.sports.user;

import java.security.Principal;
import org.springframework.context.annotation.*;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final Accounts accounts;
    public AuthController(Accounts accounts) { this.accounts = accounts; }

    @Bean @Profile("demo")
    ApplicationRunner demoUsers() { return args -> accounts.seedDemo(); }

    record Session(Accounts.Member user, String csrf) {}
    @GetMapping("/session")
    Session session(Principal principal, CsrfToken token) {
        return new Session(principal == null ? null : accounts.current(principal.getName()), token.getToken());
    }

    record Registration(String username, String name, String studentNo, String password) {}

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    void register(@RequestBody Registration input) {
        if (input.username == null || !input.username.matches("[a-zA-Z0-9_]{4,24}")
                || input.name == null || input.name.isBlank() || input.name.length() > 32
                || input.studentNo == null || !input.studentNo.matches("[a-zA-Z0-9]{4,24}")
                || input.password == null || input.password.length() < 8
                || input.password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请填写姓名、4–24 位账号和学号，密码至少 8 位且不超过 72 字节");
        }
        try {
            accounts.register(input.username, input.name.strip(), input.studentNo, input.password);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "用户名或学号已被注册");
        }
    }
}
