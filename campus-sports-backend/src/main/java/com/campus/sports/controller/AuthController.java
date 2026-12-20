package com.campus.sports.controller;

import com.campus.sports.dto.*;
import com.campus.sports.service.AccountService;
import com.campus.sports.service.CheckinPolicy;
import com.campus.sports.service.CodeDeliveryService;
import com.campus.sports.service.RegistrationService;
import com.campus.sports.vo.CodeReceiptVO;
import com.campus.sports.vo.SessionVO;
import jakarta.servlet.http.*;
import java.security.Principal;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final AccountService accounts;
    private final RegistrationService registration;
    private final CodeDeliveryService delivery;
    private final CheckinPolicy checkin;
    private final boolean demoPayment;
    private final HttpSessionSecurityContextRepository sessions = new HttpSessionSecurityContextRepository();

    public AuthController(AccountService accounts, RegistrationService registration, CodeDeliveryService delivery,
                          CheckinPolicy checkin, org.springframework.core.env.Environment environment) {
        this.demoPayment = environment.matchesProfiles("demo");
        this.checkin = checkin;
        this.accounts = accounts;
        this.registration = registration;
        this.delivery = delivery;
    }

    @GetMapping({"/auth/session", "/admin/auth/session"})
    SessionVO session(Principal principal, CsrfToken token, HttpServletRequest request) {
        boolean pending = request.isUserInRole("PENDING");
        return new SessionVO(pending ? null : accounts.viewer(principal), token.getToken(), pending,
                delivery.demo(), checkin.demo(), demoPayment, com.campus.sports.utils.CampusTime.now());
    }

    record PasswordChange(String current, String replacement) {}

    @PutMapping("/auth/password")
    @ResponseStatus(NO_CONTENT)
    void changePassword(Principal principal, @RequestBody PasswordChange input) {
        registration.changePassword(principal.getName(), input.current(), input.replacement());
    }

    @PostMapping("/auth/code")
    CodeReceiptVO send(@RequestBody CodeRequest input, HttpServletRequest request) {
        return registration.send(input.contact(), request.getSession().getId(), request.getRemoteAddr());
    }

    @PostMapping("/auth/register")
    @ResponseStatus(CREATED)
    void register(@RequestBody RegistrationRequest input, HttpSession session) {
        registration.register(input, session.getId());
    }

    @PostMapping("/auth/profile")
    @ResponseStatus(NO_CONTENT)
    void complete(Principal principal, @RequestBody ProfileRequest input,
                  HttpServletRequest request, HttpServletResponse response) {
        String username = registration.completeProfile(principal.getName(), input);

        // 资料事务提交后再更新会话身份，原有的待完善会话不会自动获得学生权限。
        var student = accounts.loadUserByUsername(username);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                username, null, student.getAuthorities()));
        request.changeSessionId();
        SecurityContextHolder.setContext(context);
        sessions.saveContext(context, request, response);
    }
}
