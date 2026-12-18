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

    @BeforeEach
    void clearRecords() {
        users.findByEmail("test@example.com").orElseGet(() -> users.save(new AppUser("Test", "test@example.com", "unused")));
        budgets.deleteAll();
        transactions.deleteAll();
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

