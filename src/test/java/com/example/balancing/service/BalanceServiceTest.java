package com.example.balancing.service;

import com.example.balancing.dto.TransactionDto;
import com.example.balancing.dto.TransactionResponse;
import com.example.balancing.entity.Balance;
import com.example.balancing.entity.Transaction;
import com.example.balancing.exception.InsufficientBalanceException;
import com.example.balancing.repository.BalanceRepository;
import com.example.balancing.repository.TransactionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BalanceServiceTest {

    @Mock
    private BalanceRepository balanceRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private RedissonClient redissonClient;

    @Mock
    private RLock rLock;

    @InjectMocks
    private BalanceService balanceService;

    @Test
    @DisplayName("issueTransactions: 正常情况下应按顺序处理同一用户的多笔交易并正确计算 endingBalance")
    void issueTransactions_shouldProcessTransactionsAndUpdateBalance() throws Exception {
        Long userId = 1L;

        // 准备请求：同一用户两笔交易 +100, -30
        List<TransactionDto> dtos = List.of(
                new TransactionDto(userId, new BigDecimal("100.00")),
                new TransactionDto(userId, new BigDecimal("-30.00"))
        );

        // 模拟 Redis 分布式锁
        when(redissonClient.getLock("balance:lock:" + userId)).thenReturn(rLock);
        when(rLock.tryLock(anyLong(), anyLong(), any())).thenReturn(true);
        when(rLock.isHeldByCurrentThread()).thenReturn(true);

        // 初始余额为 0
        Balance initialBalance = new Balance(userId, BigDecimal.ZERO, LocalDateTime.now());
        when(balanceRepository.findByUserIdWithLock(userId)).thenReturn(Optional.of(initialBalance));

        // 保存交易时，直接返回带 id 的对象
        when(transactionRepository.save(any(Transaction.class)))
                .thenAnswer(invocation -> {
                    Transaction tx = invocation.getArgument(0);
                    if (tx.getId() == null) {
                        tx.setId(1L);
                    }
                    if (tx.getCreatedAt() == null) {
                        tx.setCreatedAt(LocalDateTime.now());
                    }
                    return tx;
                });

        // 捕获保存的余额对象，方便断言最终余额
        List<Balance> savedBalances = new ArrayList<>();
        when(balanceRepository.save(any(Balance.class)))
                .thenAnswer(invocation -> {
                    Balance b = invocation.getArgument(0);
                    savedBalances.add(new Balance(b.getUserId(), b.getBalance(), b.getUpdatedAt()));
                    return b;
                });

        List<TransactionResponse> responses = balanceService.issueTransactions(dtos, true);

        // 应该返回两笔交易结果
        assertThat(responses).hasSize(2);

        // 第一笔交易后余额 100.00
        assertThat(responses.get(0).getEndingBalance())
                .isEqualByComparingTo(new BigDecimal("100.00"));

        // 第二笔交易后余额 70.00
        assertThat(responses.get(1).getEndingBalance())
                .isEqualByComparingTo(new BigDecimal("70.00"));

        // 最终保存的余额也应该是 70.00
        Balance lastSaved = savedBalances.get(savedBalances.size() - 1);
        assertThat(lastSaved.getBalance())
                .isEqualByComparingTo(new BigDecimal("70.00"));

        // 校验锁的调用
        verify(redissonClient).getLock("balance:lock:" + userId);
        verify(rLock).tryLock(anyLong(), anyLong(), any());
        verify(rLock).unlock();
    }

    @Test
    @DisplayName("issueTransactions: checkBalance=true 且余额不足时应抛出 InsufficientBalanceException")
    void issueTransactions_shouldThrowWhenInsufficientBalance() throws Exception {
        Long userId = 1L;

        // 一笔扣款 -50，初始余额 0
        List<TransactionDto> dtos = List.of(
                new TransactionDto(userId, new BigDecimal("-50.00"))
        );

        when(redissonClient.getLock("balance:lock:" + userId)).thenReturn(rLock);
        when(rLock.tryLock(anyLong(), anyLong(), any())).thenReturn(true);
        when(rLock.isHeldByCurrentThread()).thenReturn(true);

        Balance initialBalance = new Balance(userId, BigDecimal.ZERO, LocalDateTime.now());
        when(balanceRepository.findByUserIdWithLock(userId)).thenReturn(Optional.of(initialBalance));

        assertThatThrownBy(() -> balanceService.issueTransactions(dtos, true))
                .isInstanceOf(CompletionException.class)
                .hasCauseInstanceOf(InsufficientBalanceException.class);

        // 余额不足时，不应该保存交易记录
        verify(transactionRepository, never()).save(any(Transaction.class));
    }
}


