package com.walletforge.walletbackend.ledger.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.walletforge.walletbackend.ledger.domain.LedgerDirection;
import com.walletforge.walletbackend.ledger.domain.LedgerEntry;
import com.walletforge.walletbackend.ledger.domain.Transaction;
import com.walletforge.walletbackend.ledger.domain.TransactionType;
import com.walletforge.walletbackend.ledger.infrastructure.LedgerEntryRepository;
import com.walletforge.walletbackend.ledger.infrastructure.TransactionRepository;
import com.walletforge.walletbackend.shared.money.Money;
import com.walletforge.walletbackend.shared.outbox.OutboxEvent;
import com.walletforge.walletbackend.shared.outbox.OutboxEventRepository;
import com.walletforge.walletbackend.shared.web.CorrelationIdFilter;
import com.walletforge.walletbackend.wallet.application.WalletService;
import com.walletforge.walletbackend.wallet.domain.Wallet;
import com.walletforge.walletbackend.wallet.domain.WalletNotActiveException;
import com.walletforge.walletbackend.wallet.domain.WalletStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns the `ledger` module's top-up use case (docs/04-folder-structure.md: "ledger: transfer,
 * transaction, ledger_entry, top-up, reversal, reconciliation job"). The REST endpoint lives at
 * {@code /api/v1/wallets/{walletId}/top-ups} (wallet-shaped URL, api-contract.md §4), but the
 * business logic belongs here, not in `wallet` — a deliberate split documented in
 * docs/study/D04-01, not an accident of where the controller happened to be written.
 *
 * Calls into `wallet` only through WalletService (lock + credit/debit), per the module rule in
 * docs/04-folder-structure.md: "ledger calls wallet (lock + update balance) ... inside one DB
 * transaction" — this method's single {@code @Transactional} boundary is that one DB transaction.
 *
 * Deliberately NOT built yet, and flagged here rather than silently missing:
 * - Idempotency-Key handling (api-contract.md says "required") — Day 7's idempotency lab.
 * - The simulated funding provider / PENDING-then-confirm flow (LLD §4 steps 3-7) — Day 10.
 * Every top-up here is synchronous and always COMPLETED, same spirit as the KYC endpoint's
 * "no role check yet" note in Day 3.
 */
@Service
public class TopUpService {

    private final WalletService walletService;
    private final TransactionRepository transactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public TopUpService(WalletService walletService, TransactionRepository transactionRepository,
            LedgerEntryRepository ledgerEntryRepository, OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper) {
        this.walletService = walletService;
        this.transactionRepository = transactionRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Transaction topUp(UUID walletId, BigDecimal rawAmount) {
        // Existence check first, outside the lock — a wallet that doesn't exist at all shouldn't
        // even attempt to take a lock.
        Wallet customerWallet = walletService.getWallet(walletId);
        // Money's compact constructor enforces LLD §1 (strictly positive, <= 2 decimals) and
        // throws InvalidAmountException (400) itself — nothing further to check here.
        Money money = new Money(rawAmount, customerWallet.getCurrency());
        Wallet systemWallet = walletService.getSystemWallet(customerWallet.getCurrency());

        // Lock both wallets, ascending id order, in one round trip (LLD §4 step 5,
        // docs/database/queries-and-locking.md Query 1) — deadlock-free regardless of which one
        // this method treats as "system" vs "customer".
        List<Wallet> locked = walletService.lockForUpdate(List.of(systemWallet.getId(), customerWallet.getId()));
        Wallet lockedSystemWallet = pick(locked, systemWallet.getId());
        Wallet lockedCustomerWallet = pick(locked, customerWallet.getId());

        // Re-check status under the lock (LLD §5.3 step 1's "re-check" rule applies here too — the
        // state may have changed between the first read above and taking the lock).
        if (lockedCustomerWallet.getStatus() != WalletStatus.ACTIVE) {
            throw new WalletNotActiveException(lockedCustomerWallet.getId());
        }

        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        Transaction transaction = transactionRepository.save(
                new Transaction(TransactionType.TOP_UP, money.amount(), money.currency(), correlationId));

        // Balanced by construction: one DEBIT, one CREDIT, same amount, same transaction_id — see
        // LLD §4 step 5 and the ledger_entry table comment (V6).
        walletService.debit(lockedSystemWallet, money.amount());
        ledgerEntryRepository.save(new LedgerEntry(transaction.getId(), lockedSystemWallet.getId(),
                LedgerDirection.DEBIT, money.amount(), money.currency(), lockedSystemWallet.getBalance()));

        walletService.credit(lockedCustomerWallet, money.amount());
        ledgerEntryRepository.save(new LedgerEntry(transaction.getId(), lockedCustomerWallet.getId(),
                LedgerDirection.CREDIT, money.amount(), money.currency(), lockedCustomerWallet.getBalance()));

        transaction.markCompleted();

        outboxEventRepository.save(fundsAddedEvent(lockedCustomerWallet, transaction, money, correlationId));

        return transaction;
    }

    private Wallet pick(List<Wallet> wallets, UUID id) {
        return wallets.stream()
                .filter(w -> w.getId().equals(id))
                .findFirst()
                // Can only happen if the wallet was deleted between the existence check above and
                // the lock query a moment later — not a documented client-facing error case.
                .orElseThrow(() -> new IllegalStateException("Wallet '%s' vanished under lock.".formatted(id)));
    }

    // Writes the "FundsAdded" outbox row in the SAME transaction as the balance change above
    // (docs/events/event-catalogue.md). Publishing it to Kafka is Day 8 — see this class's Javadoc.
    private OutboxEvent fundsAddedEvent(Wallet customerWallet, Transaction transaction, Money money,
            String correlationId) {
        Map<String, Object> payload = Map.of(
                "walletId", customerWallet.getId().toString(),
                "transactionId", transaction.getId().toString(),
                "amount", money.amount().toPlainString(),
                "currency", money.currency());
        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            // A Map of Strings/BigDecimal can never actually fail to serialize — this is here only
            // so the checked exception compiles, not a case we expect to hit.
            throw new IllegalStateException("Failed to serialize FundsAdded payload.", e);
        }
        return new OutboxEvent("WALLET", customerWallet.getId(), "FundsAdded", payloadJson, correlationId);
    }
}
