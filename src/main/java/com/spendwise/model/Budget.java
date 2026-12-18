package com.spendwise.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "budgets", uniqueConstraints = @UniqueConstraint(name = "uk_budget_owner_category_month", columnNames = {"user_id", "category", "month_start"}))
public class Budget {
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private AppUser owner;

    public void assignOwner(AppUser owner) { this.owner = owner; }
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Category category;

    @Column(name = "month_start", nullable = false)
    private LocalDate monthStart;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    protected Budget() {}

    public Budget(Category category, LocalDate monthStart, BigDecimal amount) {
        update(category, monthStart, amount);
    }

    public void update(Category category, LocalDate monthStart, BigDecimal amount) {
        this.category = category;
        this.monthStart = monthStart;
        this.amount = amount;
    }

    public Long getId() { return id; }
    public Category getCategory() { return category; }
    public LocalDate getMonthStart() { return monthStart; }
    public BigDecimal getAmount() { return amount; }
}
