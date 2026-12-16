package com.campus.sports.controller;

import com.campus.sports.dto.PaymentRequest;
import com.campus.sports.service.AccountService;
import com.campus.sports.service.PaymentService;
import com.campus.sports.vo.StatusVO;
import java.security.Principal;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("demo")
public class MockPaymentController {
    private final AccountService accounts;
    private final PaymentService payments;

    public MockPaymentController(AccountService accounts, PaymentService payments) {
        this.accounts = accounts;
        this.payments = payments;
    }

    @PostMapping("/api/payments/mock")
    StatusVO mock(Principal principal, @RequestBody PaymentRequest input) {
        return new StatusVO(payments.simulate(accounts.current(principal).id(), input));
    }
}
