package com.spendwise.service;

import com.spendwise.dto.FinanceDtos.TransactionInput;
import com.spendwise.dto.FinanceDtos.TransactionView;
import com.spendwise.exception.FinanceException;
import com.spendwise.model.*;
import com.spendwise.repository.FinanceTransactionRepository;
import com.spendwise.security.CurrentUser;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.List;

@Service
@Transactional
public class TransactionService {
    private final FinanceTransactionRepository repository;
    private final CurrentUser current;

    public TransactionService(FinanceTransactionRepository repository, CurrentUser current) {
        this.repository = repository;
        this.current = current;
    }

    @Transactional(readOnly = true)
    public List<TransactionView> list(LocalDate from, LocalDate to, Category category, TransactionType type) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new FinanceException(HttpStatus.BAD_REQUEST, "The start date must be before or on the end date.");
        }
        Long owner = current.id();
        Specification<FinanceTransaction> filters = (root, query, cb) -> cb.equal(root.get("owner").get("id"), owner);
        if (from != null) filters = filters.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("date"), from));
        if (to != null) filters = filters.and((root, query, cb) -> cb.lessThanOrEqualTo(root.get("date"), to));
        if (category != null) filters = filters.and((root, query, cb) -> cb.equal(root.get("category"), category));
        if (type != null) filters = filters.and((root, query, cb) -> cb.equal(root.get("type"), type));
        return repository.findAll(filters, Sort.by(Sort.Direction.DESC, "date", "id"))
                .stream().map(TransactionService::view).toList();
    }

    public TransactionView create(TransactionInput input) {
        validateCategory(input);
        FinanceTransaction item = new FinanceTransaction(input.type(), input.amount(), input.category(),
                input.description().trim(), input.date());
        item.assignOwner(current.get());
        return view(repository.save(item));
    }

    public TransactionView update(Long id, TransactionInput input) {
        validateCategory(input);
        FinanceTransaction item = find(id);
        item.update(input.type(), input.amount(), input.category(), input.description().trim(), input.date());
        return view(item);
    }

    public void delete(Long id) {
        repository.delete(find(id));
    }

    private FinanceTransaction find(Long id) {
        return repository.findByIdAndOwnerId(id, current.id()).orElseThrow(() ->
                new FinanceException(HttpStatus.NOT_FOUND, "Transaction not found."));
    }

    private void validateCategory(TransactionInput input) {
        if (input.type() == TransactionType.EXPENSE && input.category() == null) {
            throw new FinanceException(HttpStatus.BAD_REQUEST, "Choose a category for the expense.");
        }
        if (input.type() == TransactionType.INCOME && input.category() != null) {
            throw new FinanceException(HttpStatus.BAD_REQUEST, "Income does not use an expense category.");
        }
    }

    public static TransactionView view(FinanceTransaction item) {
        return new TransactionView(item.getId(), item.getType(), item.getAmount(), item.getCategory(),
                item.getDescription(), item.getDate());
    }
}
