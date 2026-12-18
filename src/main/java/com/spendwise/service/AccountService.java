package com.spendwise.service;

import com.spendwise.dto.AccountDtos.*;
import com.spendwise.exception.FinanceException;
import com.spendwise.model.*;
import com.spendwise.repository.*;
import com.spendwise.security.CurrentUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.security.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.nio.charset.StandardCharsets;

@Service
@Transactional
public class AccountService {
    private final UserRepository users;
    private final ResetTokenRepository tokens;
    private final PasswordEncoder passwords;
    private final CurrentUser current;
    private final JavaMailSender mail;
    private final SecureRandom random = new SecureRandom();
    @Value("${spendwise.mail.enabled}") private boolean mailEnabled;
    @Value("${spendwise.mail.from}") private String sender;
    @Value("${spendwise.public-url}") private String publicUrl;

    public AccountService(UserRepository users, ResetTokenRepository tokens, PasswordEncoder passwords,
                          CurrentUser current, JavaMailSender mail) {
        this.users = users; this.tokens = tokens; this.passwords = passwords;
        this.current = current; this.mail = mail;
    }
    private String email(String value) { return value.trim().toLowerCase(Locale.ROOT); }
    private void fail(String message) { throw new FinanceException(HttpStatus.BAD_REQUEST, message); }
    private void checkPassword(String password, String confirm) {
        if (!password.equals(confirm)) fail("Passwords do not match.");
        if (password.length() < 10 || password.getBytes(StandardCharsets.UTF_8).length > 72
            || !password.matches("(?s).*[A-Z].*") || !password.matches("(?s).*[a-z].*")
            || !password.matches("(?s).*[0-9].*") || !password.matches("(?s).*[^A-Za-z0-9].*"))
            fail("Use 10–72 bytes with uppercase, lowercase, a number and a symbol.");
    }
    public void register(Registration input) {
        checkPassword(input.password(), input.confirm());
        String email = email(input.email());
        if (users.findByEmail(email).isPresent()) fail("An account with this email already exists.");
        users.saveAndFlush(new AppUser(input.name().trim(), email, passwords.encode(input.password())));
    }
    public Profile profile() { return Profile.of(current.get()); }
    public Profile update(ProfileInput input) {
        AppUser user = current.get();
        String email = email(input.email());
        users.findByEmail(email).filter(other -> !other.getId().equals(user.getId()))
            .ifPresent(other -> fail("An account with this email already exists."));
        user.rename(input.name().trim());
        if (!email.equals(user.getEmail())) { user.changeEmail(email); tokens.deleteByUserId(user.getId()); }
        return Profile.of(user);
    }
    public void change(Change input) {
        AppUser user = current.get();
        if (!passwords.matches(input.currentPassword(), user.getPasswordHash())) fail("Current password is incorrect.");
        checkPassword(input.password(), input.confirm());
        user.changePassword(passwords.encode(input.password()));
        tokens.deleteByUserId(user.getId());
    }
    public void forgot(Forgot input) {
        if (!mailEnabled || sender.isBlank())
            throw new FinanceException(HttpStatus.SERVICE_UNAVAILABLE, "Password email delivery is not configured.");
        users.findByEmail(email(input.email())).ifPresent(user -> {
            tokens.deleteByUserId(user.getId());
            byte[] bytes = new byte[32]; random.nextBytes(bytes);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            tokens.save(new ResetToken(digest(token), user, Instant.now().plus(20, ChronoUnit.MINUTES)));
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(sender); message.setTo(user.getEmail()); message.setSubject("SpendWise password reset");
            message.setText("Reset your password within 20 minutes: " + publicUrl + "/?reset=" + token);
            try { mail.send(message); }
            catch (RuntimeException ex) {
                org.slf4j.LoggerFactory.getLogger(AccountService.class).warn("Password reset email delivery failed");
                throw new FinanceException(HttpStatus.SERVICE_UNAVAILABLE, "Email delivery failed. Try again later.");
            }
        });
    }
    public void reset(Reset input) {
        checkPassword(input.password(), input.confirm());
        ResetToken token = tokens.findByDigest(digest(input.token())).orElseThrow(() ->
            new FinanceException(HttpStatus.BAD_REQUEST, "Reset link is invalid or expired."));
        if (!token.getExpires().isAfter(Instant.now())) fail("Reset link is invalid or expired.");
        AppUser user = token.getUser();
        user.changePassword(passwords.encode(input.password()));
        tokens.delete(token);
    }
    private String digest(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
}
