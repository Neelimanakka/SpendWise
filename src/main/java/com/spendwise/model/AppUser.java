package com.spendwise.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "users")
public class AppUser {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 100)
    private String name;
    @Column(nullable = false, unique = true, length = 254)
    private String email;
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
    @Column(name = "session_version", nullable = false)
    private long sessionVersion;
    @Column(name = "base_currency", length = 3, columnDefinition = "varchar(3) default 'INR'")
    private String baseCurrency = "INR";

    protected AppUser() {}
    public AppUser(String name, String email, String passwordHash) {
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
    }
    public Long getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public Instant getCreatedAt() { return createdAt; }
    public long getSessionVersion() { return sessionVersion; }
    public String getBaseCurrency() { return baseCurrency == null ? "INR" : baseCurrency; }
    public void setBaseCurrency(String currency) { baseCurrency = currency; }
    public void rename(String name) { this.name = name; }
    public void changeEmail(String email) { this.email = email; sessionVersion++; }
    public void changePassword(String hash) { passwordHash = hash; sessionVersion++; }
}
