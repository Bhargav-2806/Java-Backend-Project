package com.walletforge.walletbackend.ledger.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.walletforge.walletbackend.ledger.domain.Transaction;
import com.walletforge.walletbackend.ledger.domain.TransactionStatus;
import com.walletforge.walletbackend.ledger.infrastructure.LedgerEntryRepository;
import com.walletforge.walletbackend.ledger.infrastructure.TransactionRepository;
import com.walletforge.walletbackend.shared.money.InvalidAmountException;
import com.walletforge.walletbackend.shared.outbox.OutboxEvent;
import com.walletforge.walletbackend.shared.outbox.OutboxEventRepository;
import com.walletforge.walletbackend.wallet.application.WalletService;
import com.walletforge.walletbackend.wallet.domain.Wallet;
import com.walletforge.walletbackend.wallet.domain.WalletNotActiveException;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

/**
 * Pure Mockito, same reasoning as CustomerServiceTest/WalletServiceTest — WalletService is mocked
 * here too (TopUpService must never reach into WalletRepository directly, per the module rule in
 * docs/04-folder-structure.md), with debit/credit wired via doAnswer to actually mutate the wallet,
 * the same way the real WalletService.debit/credit would.
 */
@ExtendWith(MockitoExtension.class)
class TopUpServiceTest {

    @Mock
    private WalletService walletService;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private LedgerEntryRepository ledgerEntryRepository;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    private TopUpService topUpService;

    private Wallet systemWallet;
    private Wallet customerWallet;

    @BeforeEach
    void setUp() {
        // A real ObjectMapper (not mocked) so the outbox payload actually serializes.
        topUpService = new TopUpService(walletService, transactionRepository, ledgerEntryRepository,
                outboxEventRepository, new ObjectMapper());

        systemWallet = new Wallet(UUID.randomUUID(), "PHP");
        ReflectionTestUtils.setField(systemWallet, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(systemWallet, "isSystem", true);

        customerWallet = new Wallet(UUID.randomUUID(), "PHP");
        ReflectionTestUtils.setField(customerWallet, "id", UUID.randomUUID());
    }

    @Test
    void topUp_completesAndWritesBalancedLedgerEntriesAndOutboxEvent_whenWalletIsActive() {
        // Only this test exercises debit/credit, so the stubs live here, not in setUp() — a mock
        // stub registered in @BeforeEach but never invoked by a test fails Mockito's strict
        // stubbing check (UnnecessaryStubbingException), which the three exception-path tests
        // below hit since they throw before debit/credit are ever called.
        doAnswer(invocation -> {
            Wallet wallet = invocation.getArgument(0);
            BigDecimal amount = invocation.getArgument(1);
            wallet.debit(amount);
            return null;
        }).when(walletService).debit(any(Wallet.class), any(BigDecimal.class));

        doAnswer(invocation -> {
            Wallet wallet = invocation.getArgument(0);
            BigDecimal amount = invocation.getArgument(1);
            wallet.credit(amount);
            return null;
        }).when(walletService).credit(any(Wallet.class), any(BigDecimal.class));

        when(walletService.getWallet(customerWallet.getId())).thenReturn(customerWallet);
        when(walletService.getSystemWallet("PHP")).thenReturn(systemWallet);
        when(walletService.lockForUpdate(List.of(systemWallet.getId(), customerWallet.getId())))
                .thenReturn(List.of(systemWallet, customerWallet));
        // Mirrors what Hibernate really does on save() — assigns the @GeneratedValue id — since
        // fundsAddedEvent() (TopUpService.java) reads transaction.getId() right after this save.
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> {
            Transaction transaction = invocation.getArgument(0);
            ReflectionTestUtils.setField(transaction, "id", UUID.randomUUID());
            return transaction;
        });

        Transaction result = topUpService.topUp(customerWallet.getId(), new BigDecimal("1000.00"));

        assertThat(result.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(customerWallet.getBalance()).isEqualByComparingTo("1000.00");
        assertThat(systemWallet.getBalance()).isEqualByComparingTo("-1000.00"); // system wallet may go negative
        verify(ledgerEntryRepository, org.mockito.Mockito.times(2)).save(any());
        verify(outboxEventRepository).save(any(OutboxEvent.class));
    }

    @Test
    void topUp_throwsWalletNotActive_whenCustomerWalletIsFrozen() {
        ReflectionTestUtils.setField(customerWallet, "status", com.walletforge.walletbackend.wallet.domain.WalletStatus.FROZEN);
        when(walletService.getWallet(customerWallet.getId())).thenReturn(customerWallet);
        when(walletService.getSystemWallet("PHP")).thenReturn(systemWallet);
        when(walletService.lockForUpdate(List.of(systemWallet.getId(), customerWallet.getId())))
                .thenReturn(List.of(systemWallet, customerWallet));

        assertThatThrownBy(() -> topUpService.topUp(customerWallet.getId(), new BigDecimal("1000.00")))
                .isInstanceOf(WalletNotActiveException.class);
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void topUp_throwsInvalidAmount_whenAmountHasMoreThanTwoDecimalPlaces() {
        when(walletService.getWallet(customerWallet.getId())).thenReturn(customerWallet);

        assertThatThrownBy(() -> topUpService.topUp(customerWallet.getId(), new BigDecimal("10.555")))
                .isInstanceOf(InvalidAmountException.class);
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void topUp_throwsInvalidAmount_whenAmountIsZeroOrNegative() {
        when(walletService.getWallet(customerWallet.getId())).thenReturn(customerWallet);

        assertThatThrownBy(() -> topUpService.topUp(customerWallet.getId(), new BigDecimal("0.00")))
                .isInstanceOf(InvalidAmountException.class);
    }
}
