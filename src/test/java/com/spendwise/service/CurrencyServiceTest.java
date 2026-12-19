package com.spendwise.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spendwise.exception.FinanceException;
import com.spendwise.model.ManualRate;
import com.spendwise.repository.ManualRateRepository;
import com.spendwise.security.CurrentUser;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CurrencyServiceTest {
    private final ManualRateRepository manual = mock(ManualRateRepository.class);
    private final CurrentUser current = mock(CurrentUser.class);
    private final CurrencyService offline = new CurrencyService(manual, current, new ObjectMapper()) {
        @Override protected java.util.Map<String, BigDecimal> liveRates() {
            throw new IllegalStateException("Offline");
        }
    };

    @Test void usesOnlyAnExplicitManualRateWhenOffline() {
        when(current.id()).thenReturn(7L);
        when(manual.findByOwnerIdAndFromAndTo(7L, "USD", "INR")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> offline.quote("USD", "INR", BigDecimal.TEN))
                .isInstanceOf(FinanceException.class);
        var date = LocalDate.of(2025, 1, 1);
        var saved = mock(ManualRate.class);
        when(saved.getRate()).thenReturn(new BigDecimal("83.25"));
        when(saved.getDate()).thenReturn(date);
        when(manual.findByOwnerIdAndFromAndTo(7L, "USD", "INR")).thenReturn(Optional.of(saved));
        var quote = offline.quote("USD", "INR", BigDecimal.TEN);
        assertThat(quote.converted()).isEqualByComparingTo("832.50");
        assertThat(quote.date()).isEqualTo(date);
        assertThat(quote.source()).isEqualTo("manual");
    }

    @Test void roundsUsingCurrencyPrecision() {
        assertThat(offline.round(new BigDecimal("12.5"), "JPY")).isEqualByComparingTo("12");
        assertThat(offline.round(new BigDecimal("1.2345"), "KWD")).isEqualByComparingTo("1.234");
        assertThatThrownBy(() -> offline.quote("JPY", "INR", new BigDecimal("1.5")))
                .isInstanceOf(FinanceException.class);
    }
}
