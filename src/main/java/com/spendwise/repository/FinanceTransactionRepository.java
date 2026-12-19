package com.spendwise.repository;

import com.spendwise.model.FinanceTransaction;
import com.spendwise.model.TransactionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface FinanceTransactionRepository extends JpaRepository<FinanceTransaction, Long>,
        JpaSpecificationExecutor<FinanceTransaction> {
    List<FinanceTransaction> findByOwnerIdAndDateBetweenOrderByDateDescIdDesc(Long ownerId, LocalDate start, LocalDate end);
    List<FinanceTransaction> findTop5ByOwnerIdOrderByDateDescIdDesc(Long ownerId);
    Optional<FinanceTransaction> findByIdAndOwnerId(Long id, Long ownerId);
    List<FinanceTransaction> findAllByOwnerId(Long ownerId);

    @Query("select sum(t.amount) from FinanceTransaction t where t.owner.id = :ownerId and t.type = :type")
    BigDecimal sumByType(@Param("ownerId") Long ownerId, @Param("type") TransactionType type);
}
