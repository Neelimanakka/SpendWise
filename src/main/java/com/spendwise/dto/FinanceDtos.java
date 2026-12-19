package com.spendwise.dto;

import com.spendwise.model.Category;
import com.spendwise.model.TransactionType;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class FinanceDtos {
    private FinanceDtos() {}

    public record TransactionInput(
            @NotNull TransactionType type,
            @NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = 16, fraction = 4) BigDecimal amount,
            Category category,
            @NotBlank @Size(max = 250) String description,
            @NotNull LocalDate date, String currency) {}

    public record TransactionView(Long id, TransactionType type, BigDecimal amount,
                                  Category category, String description, LocalDate date,
                                  BigDecimal originalAmount, String currency, String baseCurrency,
                                  String snapshotCurrency, BigDecimal exchangeRate, LocalDate rateDate) {}

    public record BudgetInput(
            @NotNull Category category,
            @NotBlank @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])") String month,
            @NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = 16, fraction = 4) BigDecimal amount,
            String currency) {}

    public record BudgetView(Long id, Category category, String month, BigDecimal amount,
                             BigDecimal spent, BigDecimal remaining, String status, int percent,
                             BigDecimal originalAmount, String currency) {}

    public record MonthPoint(String month, BigDecimal income, BigDecimal expenses) {}
    public record CategoryTotal(Category category, BigDecimal amount) {}
    public record Report(String month, BigDecimal income, BigDecimal expenses, BigDecimal savings,
                         List<CategoryTotal> categories) {}
    public record Dashboard(String month, BigDecimal totalIncome, BigDecimal totalExpenses,
                            BigDecimal balance, BigDecimal monthlySavings,
                            List<TransactionView> recent, List<MonthPoint> trend) {}
}
