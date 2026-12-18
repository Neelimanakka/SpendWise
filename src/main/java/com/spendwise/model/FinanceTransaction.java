package com.spendwise.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "transactions")
public class FinanceTransaction {
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private AppUser owner;

    public void assignOwner(AppUser owner) { this.owner = owner; }
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TransactionType type;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Category category;

    @Column(nullable = false, length = 250)
    private String description;

    @Column(name = "transaction_date", nullable = false)
    private LocalDate date;

    protected FinanceTransaction() {}

    public FinanceTransaction(TransactionType type, BigDecimal amount, Category category,
                              String description, LocalDate date) {
        update(type, amount, category, description, date);
    }

    public void update(TransactionType type, BigDecimal amount, Category category,
                       String description, LocalDate date) {
        this.type = type;
        this.amount = amount;
        this.category = category;
        this.description = description;
        this.date = date;
    }

    public Long getId() { return id; }
    public TransactionType getType() { return type; }
    public BigDecimal getAmount() { return amount; }
    public Category getCategory() { return category; }
    public String getDescription() { return description; }
    public LocalDate getDate() { return date; }
}
