package com.spendwise.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.spendwise.exception.FinanceException;
import com.spendwise.model.ManualRate;
import com.spendwise.repository.ManualRateRepository;
import com.spendwise.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.*;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;

@Service
public class CurrencyService {
    private static final Set<String> CODES = new TreeSet<>(List.of(
        "INR","USD","EUR","GBP","AED","CAD","AUD","SGD","JPY","SAR","CHF","CNY","NZD","QAR","KWD",
        "BHD","OMR","HKD","KRW","THB","MYR","IDR","PHP","PKR","BDT","LKR","NPR","ZAR","BRL","MXN",
        "SEK","NOK","DKK","PLN","TRY","EGP","ILS","TWD","VND"));
    private final ManualRateRepository manual;
    private final CurrentUser current;
    private final ObjectMapper json;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private Map<String, BigDecimal> usdRates = Map.of();
    private Instant nextUpdate = Instant.EPOCH;
    private Instant retryAfter = Instant.EPOCH;
    private LocalDate rateDate;

    public CurrencyService(ManualRateRepository manual, CurrentUser current, ObjectMapper json) {
        this.manual = manual; this.current = current; this.json = json;
    }
    public record Option(String code, String name, String symbol, int decimals) {}
    public record Rate(BigDecimal rate, LocalDate date, String source) {}
    public record Quote(String from, String to, BigDecimal amount, BigDecimal converted,
                        BigDecimal rate, LocalDate date, String source) {}
    public List<Option> options() {
        return CODES.stream().map(code -> {
            Currency c = Currency.getInstance(code);
            return new Option(code, c.getDisplayName(Locale.ENGLISH), c.getSymbol(Locale.ENGLISH), c.getDefaultFractionDigits());
        }).toList();
    }
    public String validate(String code) {
        if (code == null || !CODES.contains(code))
            throw new FinanceException(HttpStatus.BAD_REQUEST, "Choose a supported currency.");
        return code;
    }
    public BigDecimal round(BigDecimal amount, String code) {
        return amount.setScale(Currency.getInstance(validate(code)).getDefaultFractionDigits(), RoundingMode.HALF_EVEN);
    }
    public void validateAmount(BigDecimal amount, String code) {
        validate(code);
        if (amount == null || amount.signum() <= 0 || amount.precision() - amount.scale() > 16
            || amount.stripTrailingZeros().scale() > Currency.getInstance(code).getDefaultFractionDigits())
            throw new FinanceException(HttpStatus.BAD_REQUEST, "Amount exceeds the currency's decimal precision or range.");
    }
    public Quote quote(String from, String to, BigDecimal amount) {
        validateAmount(amount, from); validate(to);
        Rate rate = rate(from, to);
        BigDecimal converted = round(amount.multiply(rate.rate()), to);
        if (converted.precision() - converted.scale() > 18)
            throw new FinanceException(HttpStatus.BAD_REQUEST, "Converted amount exceeds the supported range.");
        return new Quote(from, to, amount, converted, rate.rate(), rate.date(), rate.source());
    }
    public Rate rate(String from, String to) {
        validate(from); validate(to);
        if (from.equals(to)) return new Rate(BigDecimal.ONE, LocalDate.now(ZoneOffset.UTC), "identity");
        try {
            Map<String, BigDecimal> rates = liveRates();
            BigDecimal a = rates.get(from), b = rates.get(to);
            if (a != null && b != null && a.signum() > 0 && b.signum() > 0)
                return new Rate(b.divide(a, 16, RoundingMode.HALF_EVEN), rateDate, "ExchangeRate-API");
        } catch (RuntimeException ignored) {
            // An explicitly saved manual rate is the only fallback.
        }
        return manual.findByOwnerIdAndFromAndTo(current.id(), from, to)
            .map(r -> new Rate(r.getRate(), r.getDate(), "manual"))
            .orElseThrow(() -> new FinanceException(HttpStatus.SERVICE_UNAVAILABLE,
                "Exchange rates unavailable. Save a manual rate for this currency pair in Settings."));
    }
    protected synchronized Map<String, BigDecimal> liveRates() {
        Instant now = Instant.now();
        if (now.isBefore(nextUpdate) && !usdRates.isEmpty()) return usdRates;
        if (now.isBefore(retryAfter)) throw new IllegalStateException("Rate service temporarily unavailable");
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://open.er-api.com/v6/latest/USD"))
                .timeout(Duration.ofSeconds(8)).GET().build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            var root = json.reader().with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).readTree(response.body());
            if (response.statusCode() != 200 || !"success".equals(root.path("result").asText())
                || !"USD".equals(root.path("base_code").asText()))
                throw new IllegalStateException("Invalid rate response");
            Map<String, BigDecimal> parsed = new HashMap<>();
            root.path("rates").fields().forEachRemaining(e -> {
                if (e.getValue().isNumber()) parsed.put(e.getKey(), e.getValue().decimalValue());
            });
            long updated = root.path("time_last_update_unix").asLong();
            long next = root.path("time_next_update_unix").asLong();
            if (parsed.isEmpty() || updated <= 0 || next <= now.getEpochSecond())
                throw new IllegalStateException("Stale rate response");
            rateDate = Instant.ofEpochSecond(updated).atZone(ZoneOffset.UTC).toLocalDate();
            usdRates = Map.copyOf(parsed);
            nextUpdate = Instant.ofEpochSecond(next);
            return usdRates;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt(); retryAfter = now.plusSeconds(60);
            throw new IllegalStateException("Rate request interrupted", ex);
        } catch (Exception ex) {
            retryAfter = now.plusSeconds(60);
            throw new IllegalStateException("Rate service unavailable", ex);
        }
    }
    @Transactional
    public Rate saveManual(String from, String to, BigDecimal rate, LocalDate date) {
        validate(from); validate(to);
        if (from.equals(to) || rate == null || rate.signum() <= 0 || rate.scale() > 16
            || rate.precision() - rate.scale() > 14 || date == null || date.isAfter(LocalDate.now(ZoneOffset.UTC)))
            throw new FinanceException(HttpStatus.BAD_REQUEST, "Enter a positive rate and a valid past or current date.");
        var record = manual.findByOwnerIdAndFromAndTo(current.id(), from, to)
            .orElseGet(() -> new ManualRate(current.get(), from, to, rate, date));
        record.update(rate, date); manual.save(record);
        return new Rate(rate, date, "manual");
    }
    public List<ManualView> manualRates() {
        return manual.findByOwnerId(current.id()).stream().map(r ->
            new ManualView(r.getFrom(), r.getTo(), r.getRate(), r.getDate())).toList();
    }
    public record ManualView(String from, String to, BigDecimal rate, LocalDate date) {}
    public BigDecimal value(BigDecimal original, String originalCode, String snapshotCode,
                            BigDecimal snapshotAmount, String target) {
        if (originalCode == null || snapshotCode == null || snapshotAmount == null)
            throw new FinanceException(HttpStatus.CONFLICT, "Legacy currency is unassigned. Complete the currency migration.");
        if (target.equals(snapshotCode)) return round(snapshotAmount, target);
        if (target.equals(originalCode)) return round(original, target);
        return quote(originalCode, target, original).converted();
    }
}
