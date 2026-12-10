package com.walletforge.walletbackend.wallet.application;

import com.walletforge.walletbackend.customer.application.CustomerService;
import com.walletforge.walletbackend.customer.domain.Customer;
import com.walletforge.walletbackend.customer.domain.CustomerStatus;
import com.walletforge.walletbackend.customer.domain.KycStatus;
import com.walletforge.walletbackend.limit.application.LimitService;
import com.walletforge.walletbackend.wallet.domain.CustomerNotActiveException;
import com.walletforge.walletbackend.wallet.domain.KycNotVerifiedException;
import com.walletforge.walletbackend.wallet.domain.Wallet;
import com.walletforge.walletbackend.wallet.domain.WalletAlreadyExistsForCurrencyException;
import com.walletforge.walletbackend.wallet.domain.WalletNotFoundException;
import com.walletforge.walletbackend.wallet.infrastructure.WalletRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns the `wallet` use cases (docs/04-folder-structure.md). Calls into `customer` and `limit`
 * only through their own application services (CustomerService, LimitService) — never their
 * repositories or entities — per the module rule in that same doc.
 *
 * No security/role check here yet, same as CustomerService — Day 6 adds JWT + RBAC in front of
 * this service; until then anyone can call any method, including {@code lockForUpdate}/{@code
 * credit}/{@code debit} below, which only `ledger` is meant to call (and only from inside its own
 * {@code @Transactional} top-up/transfer method, so the lock they take is held for the whole
 * operation). Enforcing that boundary in code (not just in this comment) is a Day-11 ArchUnit
 * candidate, same as the general module rule.
 */
@Service
public class WalletService {

    private final WalletRepository walletRepository;
    private final CustomerService customerService;
    private final LimitService limitService;

    public WalletService(WalletRepository walletRepository, CustomerService customerService,
            LimitService limitService) {
        this.walletRepository = walletRepository;
        this.customerService = customerService;
        this.limitService = limitService;
    }

    @Transactional
    public Wallet createWallet(UUID customerId, String currency) {
        // Eligibility checks (LLD §2/§3): looked up through CustomerService, not CustomerRepository
        // directly, so `wallet` never reaches into `customer`'s persistence layer.
        Customer customer = customerService.getById(customerId);
        if (customer.getStatus() != CustomerStatus.ACTIVE) {
            throw new CustomerNotActiveException(customerId);
        }
        if (customer.getKycStatus() != KycStatus.VERIFIED) {
            throw new KycNotVerifiedException(customerId);
        }
        if (walletRepository.existsByCustomerIdAndCurrency(customerId, currency)) {
            throw new WalletAlreadyExistsForCurrencyException(customerId, currency);
        }

        Wallet wallet = walletRepository.save(new Wallet(customerId, currency));
        // Same transaction as the INSERT above (docs/database/queries-and-locking.md: "Create
        // wallet | One @Transactional method: check customer eligibility, INSERT wallet, INSERT
        // wallet_limit") — if either save fails, both roll back together.
        limitService.createDefaultLimit(wallet.getId());
        return wallet;
    }

    @Transactional(readOnly = true)
    public Wallet getWallet(UUID walletId) {
        return walletRepository.findById(walletId)
                .orElseThrow(() -> new WalletNotFoundException(walletId));
    }

    // Looked up by `ledger` to find the other side of a top-up (LLD §3 "system wallet"). Not a
    // caller-reachable error case — if it's missing, the local environment's seed data (or an AWS
    // environment's setup) is incomplete, which is a 500, not a documented 4xx.
    @Transactional(readOnly = true)
    public Wallet getSystemWallet(String currency) {
        return walletRepository.findByCurrencyAndIsSystemTrue(currency)
                .orElseThrow(() -> new IllegalStateException(
                        "No system wallet configured for currency '%s'.".formatted(currency)));
    }

    // Called by `ledger`'s top-up/transfer methods, which are themselves @Transactional — REQUIRED
    // propagation (the default) means this joins that same transaction, so the FOR UPDATE lock it
    // takes is held until the caller's transaction commits or rolls back, not released early.
    @Transactional
    public List<Wallet> lockForUpdate(List<UUID> walletIds) {
        return walletRepository.lockForUpdate(walletIds.stream().sorted().toList());
    }

    // No @Transactional of its own: must only ever be called on a Wallet already loaded (and
    // locked) inside the caller's own transaction. Mutating the field is enough — Hibernate's
    // dirty checking writes the UPDATE when that surrounding transaction commits, same pattern as
    // Customer.decideKyc.
    public void credit(Wallet wallet, BigDecimal amount) {
        wallet.credit(amount);
    }

    public void debit(Wallet wallet, BigDecimal amount) {
        wallet.debit(amount);
    }
}
