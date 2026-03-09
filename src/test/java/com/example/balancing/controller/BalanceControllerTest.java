package com.example.balancing.controller;

import com.example.balancing.dto.BalanceResponse;
import com.example.balancing.dto.TransactionDto;
import com.example.balancing.dto.TransactionRequest;
import com.example.balancing.dto.TransactionResponse;
import com.example.balancing.service.BalanceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BalanceController.class)
class BalanceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private BalanceService balanceService;

    @Test
    @DisplayName("GET /api/balance/{userId} 应该返回余额信息")
    void getBalance_shouldReturnBalance() throws Exception {
        Long userId = 1L;
        BalanceResponse response = new BalanceResponse(userId, new BigDecimal("100.00"));

        Mockito.when(balanceService.getBalance(userId)).thenReturn(response);

        mockMvc.perform(get("/api/balance/{userId}", userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.balance").value(100.00));
    }

    @Test
    @DisplayName("POST /api/balance/transactions 应该返回交易结果列表")
    void issueTransactions_shouldReturnTransactionResponses() throws Exception {
        Long userId = 1L;

        TransactionDto dto = new TransactionDto(userId, new BigDecimal("50.00"));
        TransactionRequest request = new TransactionRequest(
                Collections.singletonList(dto),
                true
        );

        TransactionResponse txResponse = new TransactionResponse(
                1L,
                userId,
                new BigDecimal("50.00"),
                new BigDecimal("150.00"),
                LocalDateTime.now()
        );

        Mockito.when(balanceService.issueTransactions(
                        Mockito.anyList(),
                        Mockito.eq(true)))
                .thenReturn(List.of(txResponse));

        mockMvc.perform(post("/api/balance/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].userId").value(userId))
                .andExpect(jsonPath("$[0].amount").value(50.00))
                .andExpect(jsonPath("$[0].endingBalance").value(150.00));
    }
}


