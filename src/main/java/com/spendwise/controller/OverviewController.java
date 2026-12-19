package com.spendwise.controller;

import com.spendwise.dto.FinanceDtos.Dashboard;
import com.spendwise.dto.FinanceDtos.Report;
import com.spendwise.model.Category;
import com.spendwise.service.Months;
import com.spendwise.service.ReportService;
import com.spendwise.security.CurrentUser;
import org.springframework.web.bind.annotation.*;
import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api")
public class OverviewController {
    private final ReportService reports;
    private final CurrentUser current;

    public record Metadata(String currency, List<Category> categories) {}

    public OverviewController(ReportService reports, CurrentUser current) {
        this.reports = reports;
        this.current = current;
    }

    @GetMapping("/meta")
    public Metadata metadata() {
        return new Metadata(current.get().getBaseCurrency(), Arrays.asList(Category.values()));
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
