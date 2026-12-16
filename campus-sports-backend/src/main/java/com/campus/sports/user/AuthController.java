package com.campus.sports.user;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import jakarta.servlet.http.*;
import org.springframework.context.annotation.*;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final Accounts accounts;
    private final RegistrationCodes codes;
    private final CodeDelivery delivery;

    public AuthController(Accounts accounts, RegistrationCodes codes, CodeDelivery delivery) {
        this.accounts = accounts;
        this.codes = codes;
        this.delivery = delivery;
    }

    @Bean @Profile("demo")
    ApplicationRunner demoUsers() { return args -> accounts.seedDemo(); }

    record Session(Accounts.Member user, String csrf, boolean profileRequired, boolean demoCodes) {}
    @GetMapping("/session")
    Session session(Principal principal, CsrfToken token, HttpServletRequest request) {
        boolean pending = request.isUserInRole("PENDING");
        return new Session(principal == null || pending ? null : accounts.current(principal.getName()),
                token.getToken(), pending, delivery.demo());
    }

    record Destination(String contact) {}
    @PostMapping("/code")
    RegistrationCodes.Receipt send(@RequestBody Destination input, HttpServletRequest request) {
        String contact = RegistrationCodes.normalize(input.contact);
        accounts.checkAvailable(contact);
        return codes.send(contact, request.getSession().getId(), request.getRemoteAddr());
    }

    record Registration(String contact, String code, String password) {}
    @PostMapping("/register")
    @ResponseStatus(CREATED)
    void register(@RequestBody Registration input, HttpSession session) {
        String contact = RegistrationCodes.normalize(input.contact);
        if (input.password == null || input.password.isBlank() || input.password.length() < 8
                || input.password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(BAD_REQUEST, "密码至少 8 位且不超过 72 字节");
        codes.consume(contact, session.getId(), input.code);
        try {
            accounts.register(contact, input.password);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(CONFLICT, "账号已注册，请直接登录");
        }
    }

    @PostMapping("/profile")
    @ResponseStatus(NO_CONTENT)
    void complete(Principal principal, @RequestBody Accounts.ProfileData input,
                  HttpServletRequest request, HttpServletResponse response) {
        String username;
        try {
            username = accounts.completeProfile(principal.getName(), input);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(CONFLICT, "用户名或学号已被使用，请核对后重新提交");
        }

        // The verified session gains student permissions only after the profile transaction commits.
        var student = accounts.loadUserByUsername(username);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                username, null, student.getAuthorities()));
        request.changeSessionId();
        SecurityContextHolder.setContext(context);
        new HttpSessionSecurityContextRepository().saveContext(context, request, response);
    }
}
