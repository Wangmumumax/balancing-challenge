package com.example.balancing.exception;

public class InsufficientBalanceException extends RuntimeException {

    public InsufficientBalanceException(String message) {
        super(message);
    }

    public InsufficientBalanceException(Long userId, java.math.BigDecimal currentBalance, java.math.BigDecimal requiredAmount) {
        super(String.format("用户 %d 余额不足。当前余额: %s, 需要金额: %s", 
                userId, currentBalance, requiredAmount));
    }
}

