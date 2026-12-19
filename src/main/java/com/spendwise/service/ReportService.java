package com.spendwise.service;

import com.spendwise.dto.FinanceDtos.*;
import com.spendwise.model.*;
import com.spendwise.repository.FinanceTransactionRepository;
import com.spendwise.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class ReportService {
    private final FinanceTransactionRepository repository;
    private final CurrentUser current;
    private final TransactionService transactions;

    public ReportService(FinanceTransactionRepository repository, CurrentUser current, TransactionService transactions) {
        this.repository = repository;
        this.current = current;
        this.transactions = transactions;
    }

    public Report report(YearMonth month) {
        return summarize(month, transactionsFor(month));
    }

    public Dashboard dashboard(YearMonth month) {
        BigDecimal income = BigDecimal.ZERO;
        BigDecimal expenses = BigDecimal.ZERO;
        for (FinanceTransaction item : repository.findAllByOwnerId(current.id())) {
            if (item.getType() == TransactionType.INCOME) income = income.add(transactions.value(item));
            else expenses = expenses.add(transactions.value(item));
        }
        List<MonthPoint> trend = java.util.stream.IntStream.rangeClosed(0, 5)
                .mapToObj(offset -> month.minusMonths(5L - offset))
                .map(this::report)
                .map(report -> new MonthPoint(report.month(), report.income(), report.expenses()))
                .toList();
        MonthPoint selected = trend.getLast();
        return new Dashboard(month.toString(), income, expenses, income.subtract(expenses),
                selected.income().subtract(selected.expenses()),
                repository.findTop5ByOwnerIdOrderByDateDescIdDesc(current.id()).stream().map(transactions::view).toList(), trend);
    }

    public List<FinanceTransaction> transactionsFor(YearMonth month) {
        return repository.findByOwnerIdAndDateBetweenOrderByDateDescIdDesc(current.id(), month.atDay(1), month.atEndOfMonth());
    }

    private Report summarize(YearMonth month, List<FinanceTransaction> items) {
        BigDecimal income = BigDecimal.ZERO;
        BigDecimal expenses = BigDecimal.ZERO;
        Map<Category, BigDecimal> categories = new EnumMap<>(Category.class);
        for (FinanceTransaction item : items) {
            if (item.getType() == TransactionType.INCOME) {
                income = income.add(transactions.value(item));
            } else {
                expenses = expenses.add(transactions.value(item));
                categories.merge(item.getCategory(), transactions.value(item), BigDecimal::add);
            }
        }
        List<CategoryTotal> totals = categories.entrySet().stream()
                .map(entry -> new CategoryTotal(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparing(CategoryTotal::amount).reversed())
                .toList();
        return new Report(month.toString(), income, expenses, income.subtract(expenses), totals);
    }

    private BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
