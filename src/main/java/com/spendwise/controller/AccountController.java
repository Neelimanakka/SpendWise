package com.spendwise.controller;

import com.spendwise.dto.AccountDtos.*;
import com.spendwise.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
public class AccountController {
    private final AccountService service;
    public AccountController(AccountService service) { this.service = service; }
    @GetMapping("/api/csrf")
    public void csrf(CsrfToken token) { token.getToken(); }
    @PostMapping("/api/account/register")
    public void register(@Valid @RequestBody Registration input) { service.register(input); }
    @PostMapping("/api/account/forgot")
    public void forgot(@Valid @RequestBody Forgot input) { service.forgot(input); }
    @PostMapping("/api/account/reset")
    public void reset(@Valid @RequestBody Reset input) { service.reset(input); }
    @GetMapping("/api/profile")
    public Profile profile() { return service.profile(); }
    @PutMapping("/api/profile")
    public Profile update(@Valid @RequestBody ProfileInput input) { return service.update(input); }
    @PostMapping("/api/profile/password")
    public void change(@Valid @RequestBody Change input) { service.change(input); }
}
