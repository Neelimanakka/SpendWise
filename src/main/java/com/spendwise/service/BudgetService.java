package com.spendwise.service;

import com.spendwise.dto.FinanceDtos.BudgetInput;
import com.spendwise.dto.FinanceDtos.BudgetView;
import com.spendwise.exception.FinanceException;
import com.spendwise.model.*;
import com.spendwise.repository.BudgetRepository;
import com.spendwise.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional
public class BudgetService {
    private final BudgetRepository repository;
    private final ReportService reports;
    private final CurrentUser current;

    public BudgetService(BudgetRepository repository, ReportService reports, CurrentUser current) {
        this.repository = repository;
        this.reports = reports;
        this.current = current;
    }

    @Transactional(readOnly = true)
    public List<BudgetView> list(YearMonth month) {
        Map<Category, BigDecimal> spending = spending(month);
        return repository.findByOwnerIdAndMonthStartOrderByCategoryAsc(current.id(), month.atDay(1)).stream()
                .map(budget -> view(budget, spending)).toList();
    }

    public BudgetView create(BudgetInput input) {
        YearMonth month = Months.parse(input.month());
        checkDuplicate(input.category(), month.atDay(1), null);
        Budget budget = new Budget(input.category(), month.atDay(1), input.amount());
        budget.assignOwner(current.get());
        repository.save(budget);
        return view(budget, spending(month));
    }

    public BudgetView update(Long id, BudgetInput input) {
        Budget budget = find(id);
        YearMonth month = Months.parse(input.month());
        checkDuplicate(input.category(), month.atDay(1), id);
        budget.update(input.category(), month.atDay(1), input.amount());
        return view(budget, spending(month));
    }

    public void delete(Long id) {
        repository.delete(find(id));
    }

    private Budget find(Long id) {
        return repository.findByIdAndOwnerId(id, current.id()).orElseThrow(() ->
                new FinanceException(HttpStatus.NOT_FOUND, "Budget not found."));
    }

    private void checkDuplicate(Category category, LocalDate month, Long id) {
        repository.findByOwnerIdAndCategoryAndMonthStart(current.id(), category, month)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new FinanceException(HttpStatus.CONFLICT, "A budget already exists for this category and month.");
                });
    }

    private Map<Category, BigDecimal> spending(YearMonth month) {
        Map<Category, BigDecimal> result = new EnumMap<>(Category.class);
        for (FinanceTransaction item : reports.transactionsFor(month)) {
            if (item.getType() == TransactionType.EXPENSE) {
                result.merge(item.getCategory(), item.getAmount(), BigDecimal::add);
            }
        }
        return result;
    }

    private BudgetView view(Budget budget, Map<Category, BigDecimal> spending) {
        BigDecimal spent = spending.getOrDefault(budget.getCategory(), BigDecimal.ZERO);
        BigDecimal amount = budget.getAmount();
        BigDecimal ratio = spent.multiply(BigDecimal.valueOf(100)).divide(amount, 0, RoundingMode.DOWN);
        int percent = ratio.min(BigDecimal.valueOf(9999)).intValue();
        String status = spent.compareTo(amount) > 0 ? "EXCEEDED"
                : spent.compareTo(amount) == 0 ? "REACHED"
                : percent >= 80 ? "NEAR" : "ON_TRACK";
        return new BudgetView(budget.getId(), budget.getCategory(), YearMonth.from(budget.getMonthStart()).toString(),
                amount, spent, amount.subtract(spent), status, percent);
    }
}
