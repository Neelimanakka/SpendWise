package com.spendwise.repository;

import com.spendwise.model.ResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface ResetTokenRepository extends JpaRepository<ResetToken, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ResetToken> findByDigest(String digest);
    void deleteByUserId(Long id);
}
