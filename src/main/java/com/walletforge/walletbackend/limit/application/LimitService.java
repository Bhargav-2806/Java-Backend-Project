package com.walletforge.walletbackend.limit.application;

import com.walletforge.walletbackend.limit.domain.WalletLimit;
import com.walletforge.walletbackend.limit.infrastructure.WalletLimitRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns the `limit` module's use cases (docs/04-folder-structure.md). Day 4 only needs the default
 * row created alongside a new wallet; atomically consuming the daily limit during a transfer
 * (docs/design/low-level-design.md §6) is Day 7.
 */
@Service
public class LimitService {

    private final WalletLimitRepository walletLimitRepository;

    public LimitService(WalletLimitRepository walletLimitRepository) {
        this.walletLimitRepository = walletLimitRepository;
    }

    // Called by WalletService.createWallet, inside its own transaction — REQUIRED propagation (the
    // default) means this joins that transaction rather than opening a new one, so "wallet created"
    // and "default limit created" either both commit or both roll back together.
    @Transactional
    public void createDefaultLimit(UUID walletId) {
        walletLimitRepository.save(new WalletLimit(walletId));
    }
}
