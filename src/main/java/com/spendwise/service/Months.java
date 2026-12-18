package com.spendwise.service;

import com.spendwise.exception.FinanceException;
import org.springframework.http.HttpStatus;
import java.time.DateTimeException;
import java.time.YearMonth;

public final class Months {
    private Months() {}

    public static YearMonth parse(String value) {
        if (value == null || value.isBlank()) return YearMonth.now();
        if (!value.matches("\\d{4}-(0[1-9]|1[0-2])") || value.startsWith("0000")) {
            throw new FinanceException(HttpStatus.BAD_REQUEST, "Month must use YYYY-MM format.");
        }
        try {
            return YearMonth.parse(value);
        } catch (DateTimeException ex) {
            throw new FinanceException(HttpStatus.BAD_REQUEST, "Month must use YYYY-MM format.");
        }
    }
}
