package com.spendwise.security;

import com.spendwise.model.AppUser;
import com.spendwise.repository.UserRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;

@Component
public class CurrentUser {
    private final UserRepository users;
    public CurrentUser(UserRepository users) { this.users = users; }
    public AppUser get() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName()))
            throw new AuthenticationCredentialsNotFoundException("Sign in required");
        return users.findByEmail(auth.getName()).orElseThrow(() ->
                new AuthenticationCredentialsNotFoundException("Account unavailable"));
    }
    public Long id() { return get().getId(); }
}
