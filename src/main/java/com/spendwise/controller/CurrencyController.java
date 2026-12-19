package com.spendwise.controller;

import com.spendwise.service.CurrencyService;
import com.spendwise.security.CurrentUser;
import com.spendwise.repository.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/currencies")
public class CurrencyController {
    private final CurrencyService currencies;
    private final CurrentUser current;
    private final FinanceTransactionRepository transactions;
    private final BudgetRepository budgets;
    public CurrencyController(CurrencyService currencies, CurrentUser current,
                              FinanceTransactionRepository transactions, BudgetRepository budgets) {
        this.currencies = currencies; this.current = current; this.transactions = transactions; this.budgets = budgets;
    }
    public record Preference(String currency) {}
    public record QuoteInput(String from, String to, BigDecimal amount) {}
    public record ManualInput(String from, String to, BigDecimal rate, LocalDate date) {}
    @GetMapping public List<CurrencyService.Option> options() { return currencies.options(); }
    @GetMapping("/preference") public Preference preference() { return new Preference(current.get().getBaseCurrency()); }
    @PutMapping("/preference") @Transactional
    public Preference update(@RequestBody Preference input) {
        String target = currencies.validate(input.currency());
        Long owner = current.id();
        for (var item : transactions.findAllByOwnerId(owner))
            currencies.value(item.getAmount(), item.getCurrency(), item.getSnapshotCurrency(), item.getConvertedAmount(), target);
        for (var item : budgets.findAllByOwnerId(owner))
            currencies.value(item.getAmount(), item.getCurrency(), item.getSnapshotCurrency(), item.getConvertedAmount(), target);
        current.get().setBaseCurrency(target);
        return new Preference(target);
    }
    @PostMapping("/quote") public CurrencyService.Quote quote(@RequestBody QuoteInput input) {
        return currencies.quote(input.from(), input.to(), input.amount());
    }
    @GetMapping("/manual") public List<CurrencyService.ManualView> manual() { return currencies.manualRates(); }
    @PutMapping("/manual") public CurrencyService.Rate manual(@RequestBody ManualInput input) {
        return currencies.saveManual(input.from(), input.to(), input.rate(), input.date());
    }
}
