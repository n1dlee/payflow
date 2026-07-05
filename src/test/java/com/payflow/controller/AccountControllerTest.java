package com.payflow.controller;

import com.payflow.entity.Account;
import com.payflow.entity.Currency;
import com.payflow.entity.User;
import com.payflow.exception.ResourceNotFoundException;
import com.payflow.service.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// @WebMvcTest loads only the web layer (this controller + the
// @RestControllerAdvice) — no repositories, no real database. AccountService
// is mocked, so this test exercises only the controller's own job: request
// mapping, validation, and exception-to-HTTP-status translation. Security
// filters are switched off (addFilters = false) because Spring Security is
// now on the classpath and would otherwise reject every unauthenticated
// MockMvc call with 401 before the controller ever runs — authentication
// and authorization are their own concern, not this test's.
@WebMvcTest(AccountController.class)
@AutoConfigureMockMvc(addFilters = false)
class AccountControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountService accountService;

    @Test
    void getByIdReturns200WithAccountBody() throws Exception {
        User user = new User("Jane", "jane@example.com", null, "irrelevant-hash");
        Account account = new Account(user, "PF-TEST123456", Currency.UZS);
        when(accountService.getByIdOrThrow(1L)).thenReturn(account);

        mockMvc.perform(get("/api/accounts/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountNumber").value("PF-TEST123456"))
                .andExpect(jsonPath("$.currency").value("UZS"))
                .andExpect(jsonPath("$.version").doesNotExist());
    }

    @Test
    void getByIdReturns404WhenAccountMissing() throws Exception {
        when(accountService.getByIdOrThrow(99L)).thenThrow(new ResourceNotFoundException("Account 99 not found"));

        mockMvc.perform(get("/api/accounts/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Account 99 not found"));
    }

    @Test
    void withdrawReturns400WhenAmountIsMissing() throws Exception {
        mockMvc.perform(post("/api/accounts/1/withdraw")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.amount").exists());
    }

    @Test
    void withdrawReturns400WhenAmountIsNegative() throws Exception {
        mockMvc.perform(post("/api/accounts/1/withdraw")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": -5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.amount").exists());
    }
}
