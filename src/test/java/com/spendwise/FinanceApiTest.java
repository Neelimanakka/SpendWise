package com.spendwise;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spendwise.repository.BudgetRepository;
import com.spendwise.repository.FinanceTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import java.util.Map;
import com.spendwise.model.AppUser;
import com.spendwise.repository.UserRepository;
import com.spendwise.repository.ManualRateRepository;
import com.spendwise.service.CurrencyService;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.assertj.core.api.Assertions.assertThat;
import org.springframework.security.test.context.support.WithMockUser;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(username="test@example.com")
class FinanceApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired FinanceTransactionRepository transactions;
    @Autowired BudgetRepository budgets;
    @Autowired UserRepository users;
    @Autowired ManualRateRepository manualRates;
    @MockitoSpyBean CurrencyService currencies;

    @BeforeEach
    void clearRecords() {
        manualRates.deleteAll();
        AppUser user = users.findByEmail("test@example.com").orElseGet(() -> users.save(new AppUser("Test", "test@example.com", "unused")));
        user.setBaseCurrency("INR");
        users.save(user);
        budgets.deleteAll();
        transactions.deleteAll();
    }

    @Test
    void mixedCurrenciesAndPreferencesKeepOriginalSnapshots() throws Exception {
        doAnswer(call -> {
            String from = call.getArgument(0), to = call.getArgument(1);
            BigDecimal rate = from.equals(to) ? BigDecimal.ONE :
                    from.equals("USD") && to.equals("INR") ? new BigDecimal("80") :
                    from.equals("INR") && to.equals("USD") ? new BigDecimal("0.0125") : null;
            if (rate == null) throw new IllegalStateException("Unexpected currency pair");
            return new CurrencyService.Rate(rate, LocalDate.of(2026, 5, 1), "test");
        }).when(currencies).rate(anyString(), anyString());
        mvc.perform(get("/api/currencies/preference")).andExpect(jsonPath("$.currency").value("INR"));
        String created = mvc.perform(post("/api/transactions").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"type":"INCOME","amount":10,"currency":"USD","description":"Salary","date":"2026-05-01"}
                    """)).andExpect(status().isCreated()).andExpect(jsonPath("$.amount").value(800))
                .andExpect(jsonPath("$.originalAmount").value(10)).andExpect(jsonPath("$.currency").value("USD"))
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(created).get("id").asLong();
        mvc.perform(post("/api/transactions").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"type":"EXPENSE","amount":100,"currency":"INR","category":"FOOD","description":"Food","date":"2026-05-02"}
                    """)).andExpect(status().isCreated());
        mvc.perform(post("/api/budgets").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"category":"FOOD","month":"2026-05","amount":5,"currency":"USD"}
                    """)).andExpect(status().isCreated()).andExpect(jsonPath("$.amount").value(400))
                .andExpect(jsonPath("$.spent").value(100));
        mvc.perform(get("/api/dashboard").param("month","2026-05")).andExpect(jsonPath("$.balance").value(700));
        mvc.perform(put("/api/currencies/preference").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"currency\":\"USD\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/dashboard").param("month","2026-05"))
                .andExpect(jsonPath("$.totalIncome").value(10)).andExpect(jsonPath("$.totalExpenses").value(1.25))
                .andExpect(jsonPath("$.balance").value(8.75));
        mvc.perform(get("/api/budgets").param("month","2026-05")).andExpect(jsonPath("$[0].remaining").value(3.75));
        var stored = transactions.findById(id).orElseThrow();
        assertThat(stored.getSnapshotCurrency()).isEqualTo("INR");
        assertThat(stored.getExchangeRate()).isEqualByComparingTo("80");
        assertThat(stored.getConvertedAmount()).isEqualByComparingTo("800");
        mvc.perform(post("/api/currencies/quote").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"from\":\"INR\",\"to\":\"USD\",\"amount\":100}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.converted").value(1.25));
        mvc.perform(put("/api/currencies/preference").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"currency\":\"INVALID\"}")).andExpect(status().isBadRequest());
        users.findByEmail("test@example.com").ifPresent(user -> {
            user.setBaseCurrency("INR"); users.save(user);
        });
    }

    @Test
    void manualRatesAreStoredForTheCurrentUser() throws Exception {
        mvc.perform(put("/api/currencies/manual").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"from\":\"USD\",\"to\":\"INR\",\"rate\":83.25,\"date\":\"2025-01-01\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/currencies/manual")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rate").value(83.25));
        mvc.perform(put("/api/currencies/manual").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"from\":\"USD\",\"to\":\"INR\",\"rate\":-1,\"date\":\"2025-01-01\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void transactionLifecycleAndFilters() throws Exception {
        long income = createTransaction("INCOME", 3000, null, "Salary", "2026-05-01");
        long expense = createTransaction("EXPENSE", 120, "FOOD", "Groceries", "2026-05-10");

        mvc.perform(get("/api/transactions").param("type", "EXPENSE").param("category", "FOOD")
                        .param("from", "2026-05-01").param("to", "2026-05-31"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].description").value("Groceries"));

        mvc.perform(put("/api/transactions/{id}", expense).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"EXPENSE","amount":150,"category":"FOOD","description":"Weekly groceries","date":"2026-05-11"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.amount").value(150));
        mvc.perform(put("/api/transactions/{id}", income).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"INCOME","amount":3200,"category":null,"description":"Salary","date":"2026-05-01"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.amount").value(3200));

        mvc.perform(delete("/api/transactions/{id}", expense).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/transactions/{id}", income).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/transactions")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(delete("/api/transactions/{id}", expense).with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void budgetsAndDashboardUseActualTransactions() throws Exception {
        createTransaction("INCOME", 3000, null, "Salary", "2026-05-01");
        createTransaction("EXPENSE", 80, "FOOD", "Groceries", "2026-05-10");
        createTransaction("EXPENSE", 20, "TRAVEL", "Train", "2026-05-11");
        createTransaction("EXPENSE", 50, "FOOD", "April food", "2026-04-10");

        String budget = """
                {"category":"FOOD","month":"2026-05","amount":100}
                """;
        String created = mvc.perform(post("/api/budgets").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(budget))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.spent").value(80))
                .andExpect(jsonPath("$.remaining").value(20)).andExpect(jsonPath("$.status").value("NEAR"))
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(created).get("id").asLong();
        mvc.perform(post("/api/budgets").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(budget))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/budgets/{id}", id).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"FOOD","month":"2026-05","amount":60}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("EXCEEDED"))
                .andExpect(jsonPath("$.remaining").value(-20));
        mvc.perform(get("/api/budgets").param("month", "2026-05"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/dashboard").param("month", "2026-05"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalIncome").value(3000))
                .andExpect(jsonPath("$.totalExpenses").value(150)).andExpect(jsonPath("$.balance").value(2850))
                .andExpect(jsonPath("$.monthlySavings").value(2900)).andExpect(jsonPath("$.trend.length()").value(6));
        mvc.perform(get("/api/reports").param("month", "2026-05"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.expenses").value(100))
                .andExpect(jsonPath("$.savings").value(2900)).andExpect(jsonPath("$.categories.length()").value(2));
        mvc.perform(delete("/api/budgets/{id}", id).with(csrf())).andExpect(status().isNoContent());
    }

    @Test
    void invalidInputsReturnHelpfulErrors() throws Exception {
        mvc.perform(post("/api/transactions").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"EXPENSE","amount":-1,"description":"","date":"2026-05-10"}
                                """))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.amount").exists());
        mvc.perform(post("/api/transactions").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"EXPENSE","amount":10,"description":"Food","date":"2026-05-10"}
                                """))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/reports").param("month", "2026-13")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/transactions").param("from", "2026-06-01").param("to", "2026-05-01"))
                .andExpect(status().isBadRequest());
    }

    private long createTransaction(String type, int amount, String category, String description, String date) throws Exception {
        String body = json.writeValueAsString(Map.of(
                "type", type, "amount", amount, "category", category == null ? "" : category,
                "description", description, "date", date));
        if (category == null) {
            var node = json.readTree(body);
            ((com.fasterxml.jackson.databind.node.ObjectNode) node).putNull("category");
            body = json.writeValueAsString(node);
        }
        String response = mvc.perform(post("/api/transactions").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("id").asLong();
    }
}

