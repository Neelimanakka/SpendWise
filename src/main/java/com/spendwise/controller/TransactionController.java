package com.spendwise.controller;

import com.spendwise.dto.FinanceDtos.TransactionInput;
import com.spendwise.dto.FinanceDtos.TransactionView;
import com.spendwise.model.Category;
import com.spendwise.model.TransactionType;
import com.spendwise.service.TransactionService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {
    private final TransactionService service;

    public TransactionController(TransactionService service) {
        this.service = service;
    }

    @GetMapping
    public List<TransactionView> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Category category,
            @RequestParam(required = false) TransactionType type) {
        return service.list(from, to, category, type);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionView create(@Valid @RequestBody TransactionInput input) {
        return service.create(input);
    }

    @PutMapping("/{id}")
    public TransactionView update(@PathVariable Long id, @Valid @RequestBody TransactionInput input) {
        return service.update(id, input);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
