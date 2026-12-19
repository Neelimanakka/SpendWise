package com.spendwise.repository;

import com.spendwise.model.ManualRate;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.List;

public interface ManualRateRepository extends JpaRepository<ManualRate, Long> {
    Optional<ManualRate> findByOwnerIdAndFromAndTo(Long owner, String from, String to);
    List<ManualRate> findByOwnerId(Long owner);
}
