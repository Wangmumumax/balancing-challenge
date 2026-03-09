package com.example.balancing.service;

import com.example.balancing.dto.BalanceResponse;
import com.example.balancing.dto.TransactionDto;
import com.example.balancing.dto.TransactionResponse;
import com.example.balancing.entity.Balance;
import com.example.balancing.entity.Transaction;
import com.example.balancing.exception.InsufficientBalanceException;
import com.example.balancing.repository.BalanceRepository;
import com.example.balancing.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BalanceService {

    private final BalanceRepository balanceRepository;
    private final TransactionRepository transactionRepository;
    private final RedissonClient redissonClient;

    private static final String LOCK_PREFIX = "balance:lock:";
    private static final int LOCK_WAIT_TIME = 10; // 锁等待时间（秒）
    private static final int LOCK_LEASE_TIME = 30; // 锁持有时间（秒）

    /**
     * 发布交易（支持批量、并发安全、余额检查）
     *
     * @param transactions 交易列表
     * @param checkBalance 是否检查余额（不允许负余额）
     * @return 交易结果列表
     */
    public List<TransactionResponse> issueTransactions(List<TransactionDto> transactions, Boolean checkBalance) {
        if (transactions == null || transactions.isEmpty()) {
            return Collections.emptyList();
        }

        // 按 userId 分组，相同用户的交易需要串行处理
        Map<Long, List<TransactionDto>> transactionsByUser = transactions.stream()
                .collect(Collectors.groupingBy(TransactionDto::getUserId));

        // 使用 CompletableFuture 并行处理不同用户的交易
        List<CompletableFuture<List<TransactionResponse>>> futures = transactionsByUser.entrySet().stream()
                .map(entry -> CompletableFuture.supplyAsync(() -> 
                    processTransactionsForUser(entry.getKey(), entry.getValue(), checkBalance)))
                .collect(Collectors.toList());

        // 等待所有任务完成并收集结果
        List<TransactionResponse> allResults = futures.stream()
                .map(CompletableFuture::join)
                .flatMap(List::stream)
                .collect(Collectors.toList());

        return allResults;
    }

    /**
     * 处理单个用户的交易（使用 Redis 分布式锁保证并发安全）
     */
    private List<TransactionResponse> processTransactionsForUser(
            Long userId, List<TransactionDto> userTransactions, Boolean checkBalance) {
        
        String lockKey = LOCK_PREFIX + userId;
        RLock lock = redissonClient.getLock(lockKey);

        try {
            // 尝试获取锁，最多等待 LOCK_WAIT_TIME 秒
            boolean acquired = lock.tryLock(LOCK_WAIT_TIME, LOCK_LEASE_TIME, TimeUnit.SECONDS);
            
            if (!acquired) {
                throw new RuntimeException("无法获取用户 " + userId + " 的分布式锁，请稍后重试");
            }

            log.debug("获取到锁: {}", lockKey);

            // 在锁内执行交易处理
            return processTransactionsWithLock(userId, userTransactions, checkBalance);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("获取分布式锁时被中断", e);
        } finally {
            // 释放锁
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
                log.debug("释放锁: {}", lockKey);
            }
        }
    }

    /**
     * 在锁内处理交易（已获取分布式锁）
     */
    @Transactional(rollbackFor = Exception.class)
    private List<TransactionResponse> processTransactionsWithLock(
            Long userId, List<TransactionDto> userTransactions, Boolean checkBalance) {

        // 获取或创建余额记录
        Balance balance = balanceRepository.findByUserIdWithLock(userId)
                .orElseGet(() -> {
                    Balance newBalance = new Balance();
                    newBalance.setUserId(userId);
                    newBalance.setBalance(BigDecimal.ZERO);
                    newBalance.setUpdatedAt(LocalDateTime.now());
                    return balanceRepository.save(newBalance);
                });

        BigDecimal currentBalance = balance.getBalance();
        List<TransactionResponse> results = new ArrayList<>();

        // 处理该用户的所有交易
        for (TransactionDto transactionDto : userTransactions) {
            BigDecimal amount = transactionDto.getAmount();
            BigDecimal newBalance = currentBalance.add(amount);

            // 检查余额（如果启用）
            if (Boolean.TRUE.equals(checkBalance) && newBalance.compareTo(BigDecimal.ZERO) < 0) {
                throw new InsufficientBalanceException(userId, currentBalance, amount.negate());
            }

            // 创建交易记录
            Transaction transaction = new Transaction();
            transaction.setUserId(userId);
            transaction.setAmount(amount);
            transaction.setEndingBalance(newBalance);
            transaction.setCreatedAt(LocalDateTime.now());
            transaction = transactionRepository.save(transaction);

            // 更新余额
            balance.setBalance(newBalance);
            balance.setUpdatedAt(LocalDateTime.now());
            balanceRepository.save(balance);

            // 更新当前余额（用于下一个交易）
            currentBalance = newBalance;

            // 构建响应
            TransactionResponse response = new TransactionResponse();
            response.setId(transaction.getId());
            response.setUserId(transaction.getUserId());
            response.setAmount(transaction.getAmount());
            response.setEndingBalance(transaction.getEndingBalance());
            response.setCreatedAt(transaction.getCreatedAt());
            results.add(response);

            log.debug("处理交易: userId={}, amount={}, endingBalance={}", 
                    userId, amount, newBalance);
        }

        return results;
    }

    /**
     * 获取指定用户的余额
     *
     * @param userId 用户ID
     * @return 余额信息
     */
    public BalanceResponse getBalance(Long userId) {
        Optional<Balance> balanceOpt = balanceRepository.findByUserId(userId);

        BalanceResponse response = new BalanceResponse();
        response.setUserId(userId);
        
        if (balanceOpt.isPresent()) {
            response.setBalance(balanceOpt.get().getBalance());
        } else {
            // 如果不存在，返回余额为0
            response.setBalance(BigDecimal.ZERO);
        }
        
        return response;
    }
}

