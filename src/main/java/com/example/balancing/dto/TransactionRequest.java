package com.example.balancing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransactionRequest {

    @NotEmpty(message = "交易列表不能为空")
    @Valid
    private List<TransactionDto> transactions;

    private Boolean checkBalance = false;
}

