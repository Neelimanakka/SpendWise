package com.spendwise.controller;

import com.spendwise.dto.FinanceDtos.BudgetInput;
import com.spendwise.dto.FinanceDtos.BudgetView;
import com.spendwise.service.BudgetService;
import com.spendwise.service.Months;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/budgets")
public class BudgetController {
    private final BudgetService service;

    public BudgetController(BudgetService service) {
        this.service = service;
    }

    @GetMapping
    public List<BudgetView> list(@RequestParam(required = false) String month) {
        return service.list(Months.parse(month));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BudgetView create(@Valid @RequestBody BudgetInput input) {
        return service.create(input);
    }

    @PutMapping("/{id}")
    public BudgetView update(@PathVariable Long id, @Valid @RequestBody BudgetInput input) {
        return service.update(id, input);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
