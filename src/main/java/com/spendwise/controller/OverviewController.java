package com.spendwise.controller;

import com.spendwise.dto.FinanceDtos.Dashboard;
import com.spendwise.dto.FinanceDtos.Report;
import com.spendwise.model.Category;
import com.spendwise.service.Months;
import com.spendwise.service.ReportService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import java.util.Arrays;
import java.util.Currency;
import java.util.List;

@RestController
@RequestMapping("/api")
public class OverviewController {
    private final ReportService reports;
    private final String currency;

    public record Metadata(String currency, List<Category> categories) {}

    public OverviewController(ReportService reports, @Value("${spendwise.currency}") String currency) {
        this.reports = reports;
        this.currency = Currency.getInstance(currency).getCurrencyCode();
    }

    @GetMapping("/meta")
    public Metadata metadata() {
        return new Metadata(currency, Arrays.asList(Category.values()));
    }

    @GetMapping("/dashboard")
    public Dashboard dashboard(@RequestParam(required = false) String month) {
        return reports.dashboard(Months.parse(month));
    }

    @GetMapping("/reports")
    public Report report(@RequestParam(required = false) String month) {
        return reports.report(Months.parse(month));
    }
}
