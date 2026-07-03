package com.dawit.payments.web;

import com.dawit.payments.security.AuthenticatedUser;
import com.dawit.payments.service.AuthService;
import com.dawit.payments.service.WalletService;
import com.dawit.payments.web.dto.AccountResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AuthService authService;
    private final WalletService walletService;

    public AccountController(AuthService authService, WalletService walletService) {
        this.authService = authService;
        this.walletService = walletService;
    }

    @GetMapping("/me")
    public AccountResponse me(@AuthenticationPrincipal AuthenticatedUser principal) {
        AuthenticatedUser user = authService.requireUser(principal);
        return walletService.getAccount(user.getId());
    }
}
