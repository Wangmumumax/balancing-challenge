package com.example.balancing.controller;

import com.example.balancing.dto.BalanceResponse;
import com.example.balancing.dto.TransactionRequest;
import com.example.balancing.dto.TransactionResponse;
import com.example.balancing.service.BalanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/balance")
@RequiredArgsConstructor
public class BalanceController {

    private final BalanceService balanceService;

    /**
     * 发布交易（支持批量）
     * 
     * POST /api/balance/transactions
     * 
     * 请求体示例:
     * {
     *   "transactions": [
     *     {"userId": 1, "amount": 100},
     *     {"userId": 2, "amount": -50}
     *   ],
     *   "checkBalance": true
     * }
     */
    @PostMapping("/transactions")
    public ResponseEntity<List<TransactionResponse>> issueTransactions(
            @Valid @RequestBody TransactionRequest request) {
        
        List<TransactionResponse> responses = balanceService.issueTransactions(
                request.getTransactions(), 
                request.getCheckBalance());
        
        return ResponseEntity.status(HttpStatus.CREATED).body(responses);
    }

    /**
     * 获取指定用户的余额
     * 
     * GET /api/balance/{userId}
     */
    @GetMapping("/{userId}")
    public ResponseEntity<BalanceResponse> getBalance(@PathVariable Long userId) {
        BalanceResponse response = balanceService.getBalance(userId);
        return ResponseEntity.ok(response);
    }
}

