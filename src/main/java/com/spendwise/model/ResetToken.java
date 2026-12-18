package com.spendwise.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "password_reset_tokens")
public class ResetToken {
    @Id @Column(length = 64)
    private String digest;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;
    @Column(nullable = false)
    private Instant expires;
    protected ResetToken() {}
    public ResetToken(String digest, AppUser user, Instant expires) {
        this.digest = digest;
        this.user = user;
        this.expires = expires;
    }
    public AppUser getUser() { return user; }
    public Instant getExpires() { return expires; }
}
