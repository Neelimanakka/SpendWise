package com.spendwise.dto;

import com.spendwise.model.AppUser;
import jakarta.validation.constraints.*;
import java.time.Instant;

public final class AccountDtos {
    private AccountDtos() {}
    public record Registration(@NotBlank @Size(max=100) String name,
        @NotBlank @Email @Size(max=254) String email, @NotBlank String password, @NotBlank String confirm) {}
    public record ProfileInput(@NotBlank @Size(max=100) String name, @NotBlank @Email @Size(max=254) String email) {}
    public record Profile(String name, String email, Instant createdAt) {
        public static Profile of(AppUser user) { return new Profile(user.getName(), user.getEmail(), user.getCreatedAt()); }
    }
    public record Forgot(@NotBlank @Email @Size(max=254) String email) {}
    public record Reset(@NotBlank String token, @NotBlank String password, @NotBlank String confirm) {}
    public record Change(@NotBlank String currentPassword, @NotBlank String password, @NotBlank String confirm) {}
}
