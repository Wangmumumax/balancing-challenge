package com.example.balancing.repository;

import com.example.balancing.entity.Balance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.Optional;

@Repository
public interface BalanceRepository extends JpaRepository<Balance, Long> {

    /**
     * 使用悲观锁查询余额
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Balance b WHERE b.userId = :userId")
    Optional<Balance> findByUserIdWithLock(@Param("userId") Long userId);

    /**
     * 查询余额（不加锁）
     */
    Optional<Balance> findByUserId(Long userId);

    /**
     * 更新余额
     */
    @Modifying
    @Query("UPDATE Balance b SET b.balance = :balance, b.updatedAt = CURRENT_TIMESTAMP WHERE b.userId = :userId")
    int updateBalance(@Param("userId") Long userId, @Param("balance") BigDecimal balance);
}

