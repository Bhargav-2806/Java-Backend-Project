package com.walletforge.walletbackend.ledger.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.walletforge.walletbackend.ledger.application.TopUpService;
import com.walletforge.walletbackend.ledger.domain.Transaction;
import com.walletforge.walletbackend.ledger.domain.TransactionType;
import com.walletforge.walletbackend.shared.money.InvalidAmountException;
import com.walletforge.walletbackend.wallet.domain.WalletNotActiveException;
import com.walletforge.walletbackend.wallet.domain.WalletNotFoundException;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(TopUpController.class)
class TopUpControllerTest {

    @Autowired
    private MockMvcTester mockMvcTester;

    @MockitoBean
    private TopUpService topUpService;

    private Transaction completedTopUp(String amount) {
        Transaction transaction = new Transaction(TransactionType.TOP_UP, new BigDecimal(amount), "PHP", "corr-test");
        ReflectionTestUtils.setField(transaction, "id", UUID.randomUUID());
        transaction.markCompleted();
        return transaction;
    }

    @Test
    void topUp_returns201WithCompletedTransaction_onValidRequest() {
        UUID walletId = UUID.randomUUID();
        when(topUpService.topUp(eq(walletId), any(BigDecimal.class))).thenReturn(completedTopUp("1000.00"));

        assertThat(mockMvcTester.post().uri("/api/v1/wallets/top-ups")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"walletId":"%s","amount":"1000.00"}""".formatted(walletId))
                .exchange())
                .hasStatus(201)
                .bodyJson().extractingPath("$.status").isEqualTo("COMPLETED");
    }

    @Test
    void topUp_returns400INVALID_AMOUNT_whenServiceRejectsTheAmount() {
        UUID walletId = UUID.randomUUID();
        when(topUpService.topUp(eq(walletId), any(BigDecimal.class)))
                .thenThrow(new InvalidAmountException("Amount must be strictly greater than 0; got '0.00'."));

        assertThat(mockMvcTester.post().uri("/api/v1/wallets/top-ups")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"walletId":"%s","amount":"0.00"}""".formatted(walletId))
                .exchange())
                .hasStatus(400)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("INVALID_AMOUNT");
    }

    @Test
    void topUp_returns404WALLET_NOT_FOUND_whenWalletDoesNotExist() {
        UUID walletId = UUID.randomUUID();
        when(topUpService.topUp(eq(walletId), any(BigDecimal.class)))
                .thenThrow(new WalletNotFoundException(walletId));

        assertThat(mockMvcTester.post().uri("/api/v1/wallets/top-ups")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"walletId":"%s","amount":"100.00"}""".formatted(walletId))
                .exchange())
                .hasStatus(404)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("WALLET_NOT_FOUND");
    }

    @Test
    void topUp_returns422WALLET_NOT_ACTIVE_whenWalletIsFrozen() {
        UUID walletId = UUID.randomUUID();
        when(topUpService.topUp(eq(walletId), any(BigDecimal.class)))
                .thenThrow(new WalletNotActiveException(walletId));

        assertThat(mockMvcTester.post().uri("/api/v1/wallets/top-ups")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"walletId":"%s","amount":"100.00"}""".formatted(walletId))
                .exchange())
                .hasStatus(422)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("WALLET_NOT_ACTIVE");
    }

    @Test
    void topUp_returns400VALIDATION_FAILED_whenAmountIsMissing() {
        UUID walletId = UUID.randomUUID();

        assertThat(mockMvcTester.post().uri("/api/v1/wallets/top-ups")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"walletId":"%s"}""".formatted(walletId))
                .exchange())
                .hasStatus(400)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("VALIDATION_FAILED");
    }
}
