package com.spendwise.repository;

import com.spendwise.model.Budget;
import com.spendwise.model.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface BudgetRepository extends JpaRepository<Budget, Long> {
    List<Budget> findAllByOwnerId(Long ownerId);
    List<Budget> findByOwnerIdAndMonthStartOrderByCategoryAsc(Long ownerId, LocalDate monthStart);
    Optional<Budget> findByOwnerIdAndCategoryAndMonthStart(Long ownerId, Category category, LocalDate monthStart);
    Optional<Budget> findByIdAndOwnerId(Long id, Long ownerId);
}
