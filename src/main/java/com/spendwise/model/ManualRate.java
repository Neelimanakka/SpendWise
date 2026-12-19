package com.spendwise.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "manual_rates", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "from_code", "to_code"}))
public class ManualRate {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "user_id", nullable = false)
    private AppUser owner;
    @Column(name = "from_code", nullable = false, length = 3) private String from;
    @Column(name = "to_code", nullable = false, length = 3) private String to;
    @Column(precision = 30, scale = 16, nullable = false) private BigDecimal rate;
    @Column(name = "rate_date", nullable = false) private LocalDate date;
    protected ManualRate() {}
    public ManualRate(AppUser owner, String from, String to, BigDecimal rate, LocalDate date) {
        this.owner = owner; this.from = from; this.to = to; update(rate, date);
    }
    public void update(BigDecimal rate, LocalDate date) { this.rate = rate; this.date = date; }
    public String getFrom() { return from; }
    public String getTo() { return to; }
    public BigDecimal getRate() { return rate; }
    public LocalDate getDate() { return date; }
}
