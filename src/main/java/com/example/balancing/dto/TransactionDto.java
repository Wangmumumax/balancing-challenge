package com.example.balancing.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransactionDto {

    @NotNull(message = "用户ID不能为空")
    private Long userId;

    @NotNull(message = "交易金额不能为空")
    private BigDecimal amount;
}

