package com.spendwise;

import com.spendwise.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spendwise.mail.enabled=true", "spendwise.mail.from=test@example.com"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountApiTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ResetTokenRepository tokens;
    @Autowired FinanceTransactionRepository transactions;
    @Autowired BudgetRepository budgets;
    @Autowired ManualRateRepository manualRates;
    @Autowired PasswordEncoder encoder;
    @MockitoBean JavaMailSender mail;

    @BeforeEach void clean() {
        tokens.deleteAll(); manualRates.deleteAll(); budgets.deleteAll(); transactions.deleteAll(); users.deleteAll();
    }
    private void register(String email) throws Exception {
        mvc.perform(post("/api/account/register").with(csrf()).contentType("application/json")
            .content("""
                {"name":"Test User","email":"%s","password":"StrongPass@123","confirm":"StrongPass@123"}
                """.formatted(email))).andExpect(status().isOk());
    }
    private MockHttpSession login(String email, String password) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/login").with(csrf())
            .param("email", email).param("password", password))
            .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }
    @Test void authenticationAndIsolation() throws Exception {
        mvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get("/dashboard.html")).andExpect(status().is3xxRedirection());
        register("one@example.com"); register("two@example.com");
        assertThat(encoder.matches("StrongPass@123", users.findByEmail("one@example.com").orElseThrow().getPasswordHash())).isTrue();
        mvc.perform(post("/api/login").with(csrf()).param("email","one@example.com").param("password","wrong"))
            .andExpect(status().isUnauthorized());
        MockHttpSession one = login("one@example.com", "StrongPass@123");
        MockHttpSession two = login("two@example.com", "StrongPass@123");
        String created = mvc.perform(post("/api/transactions").session(one).with(csrf()).contentType("application/json")
            .content("""
                {"type":"INCOME","amount":100,"category":null,"description":"Salary","date":"2026-05-01"}
                """)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = new com.fasterxml.jackson.databind.ObjectMapper().readTree(created).get("id").asLong();
        mvc.perform(get("/api/transactions").session(two)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(delete("/api/transactions/{id}", id).session(two).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get("/api/dashboard").session(two)).andExpect(jsonPath("$.totalIncome").value(0));
        mvc.perform(post("/api/budgets").session(one).with(csrf()).contentType("application/json")
            .content("""
                {"category":"FOOD","month":"2026-05","amount":100}
                """)).andExpect(status().isCreated());
        mvc.perform(get("/api/budgets").session(two).param("month","2026-05"))
            .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post("/api/logout").session(one).with(csrf())).andExpect(status().isNoContent());
        assertThat(one.isInvalid()).isTrue();
        mvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
    }
    @Test void profilePasswordAndReset() throws Exception {
        register("one@example.com");
        MockHttpSession session = login("one@example.com", "StrongPass@123");
        mvc.perform(put("/api/profile").session(session).with(csrf()).contentType("application/json")
            .content("""
                {"name":"Updated Name","email":"one@example.com"}
                """)).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Updated Name"));
        mvc.perform(post("/api/profile/password").session(session).with(csrf()).contentType("application/json")
            .content("""
                {"currentPassword":"StrongPass@123","password":"NewPassWord@123","confirm":"NewPassWord@123"}
                """)).andExpect(status().isOk());
        mvc.perform(get("/api/profile").session(session)).andExpect(status().isUnauthorized());
        login("one@example.com", "NewPassWord@123");
        mvc.perform(post("/api/account/forgot").with(csrf()).contentType("application/json")
            .content("""
                {"email":"one@example.com"}
                """)).andExpect(status().isOk());
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(captor.capture());
        String token = captor.getValue().getText().split("reset=")[1];
        String body = """
            {"token":"%s","password":"ResetPass@123","confirm":"ResetPass@123"}
            """.formatted(token);
        mvc.perform(post("/api/account/reset").with(csrf()).contentType("application/json").content(body))
            .andExpect(status().isOk());
        mvc.perform(post("/api/account/reset").with(csrf()).contentType("application/json").content(body))
            .andExpect(status().isBadRequest());
        login("one@example.com", "ResetPass@123");
    }
    @Test void validationAndCsrf() throws Exception {
        mvc.perform(post("/api/account/register").contentType("application/json").content("{}"))
            .andExpect(status().isForbidden());
        register("one@example.com");
        mvc.perform(post("/api/account/register").with(csrf()).contentType("application/json")
            .content("""
                {"name":"Test","email":"one@example.com","password":"StrongPass@123","confirm":"StrongPass@123"}
                """)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/account/register").with(csrf()).contentType("application/json")
            .content("""
                {"name":"Test","email":"other@example.com","password":"weak","confirm":"weak"}
                """)).andExpect(status().isBadRequest());
    }
}
