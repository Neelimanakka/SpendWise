package com.spendwise.security;

import com.spendwise.repository.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.FilterChain;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import java.util.UUID;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }

    @Bean
    UserDetailsService users(UserRepository repository) {
        return email -> repository.findByEmail(email.trim().toLowerCase(java.util.Locale.ROOT))
                .map(user -> User.withUsername(user.getEmail()).password(user.getPasswordHash()).roles("USER").build())
                .orElseThrow(() -> new UsernameNotFoundException("Account not found"));
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, UserDetailsService users, UserRepository accounts) throws Exception {
        var csrf = CookieCsrfTokenRepository.withHttpOnlyFalse();
        var handler = new CsrfTokenRequestAttributeHandler();
        http.userDetailsService(users)
            .csrf(config -> config.csrfTokenRepository(csrf).csrfTokenRequestHandler(handler))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/", "/index.html", "/auth.js", "/auth.css", "/styles.css", "/favicon.svg", "/api/csrf",
                        "/api/account/register", "/api/account/forgot", "/api/account/reset").permitAll()
                .anyRequest().authenticated())
            .formLogin(form -> form.loginProcessingUrl("/api/login")
                .usernameParameter("email")
                .successHandler((req, res, auth) -> {
                    accounts.findByEmail(auth.getName()).ifPresent(u ->
                        req.getSession().setAttribute("accountVersion", u.getSessionVersion()));
                    res.setStatus(200);
                })
                .failureHandler((req, res, ex) -> { res.setStatus(401); res.setContentType("application/json");
                    res.getWriter().write("{\"message\":\"Invalid email or password.\"}"); }))
            .rememberMe(remember -> remember.key(UUID.randomUUID().toString())
                .userDetailsService(users).rememberMeParameter("remember")
                .tokenValiditySeconds(1209600))
            .logout(logout -> logout.logoutUrl("/api/logout").deleteCookies("JSESSIONID", "remember-me", "XSRF-TOKEN")
                .logoutSuccessHandler((req, res, auth) -> res.setStatus(204)))
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((req, res, ex) -> {
                    if (req.getRequestURI().startsWith("/api/")) res.setStatus(401);
                    else res.sendRedirect("/");
                }))
            .requestCache(cache -> cache.disable())
            .headers(headers -> headers.cacheControl(cache -> {}));
        http.addFilterBefore(new OncePerRequestFilter() {
            @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res,
                    FilterChain chain) throws java.io.IOException, jakarta.servlet.ServletException {
                var auth = SecurityContextHolder.getContext().getAuthentication();
                if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
                    var account = accounts.findByEmail(auth.getName());
                    var session = req.getSession(false);
                    Object version = session == null ? null : session.getAttribute("accountVersion");
                    if (account.isEmpty() || (version != null && !version.equals(account.get().getSessionVersion()))) {
                        if (session != null) session.invalidate();
                        SecurityContextHolder.clearContext();
                        res.setStatus(401);
                        return;
                    }
                    if (version == null) req.getSession().setAttribute("accountVersion", account.get().getSessionVersion());
                }
                chain.doFilter(req, res);
            }
        }, AuthorizationFilter.class);
        return http.build();
    }
}
