package com.walletforge.walletbackend.wallet.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.walletforge.walletbackend.wallet.application.WalletService;
import com.walletforge.walletbackend.wallet.domain.CustomerNotActiveException;
import com.walletforge.walletbackend.wallet.domain.KycNotVerifiedException;
import com.walletforge.walletbackend.wallet.domain.Wallet;
import com.walletforge.walletbackend.wallet.domain.WalletAlreadyExistsForCurrencyException;
import com.walletforge.walletbackend.wallet.domain.WalletNotFoundException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * Same shape as CustomerControllerTest: web layer only, CustomerService... here WalletService
 * replaced by a Mockito mock, no database.
 */
@WebMvcTest(WalletController.class)
class WalletControllerTest {

    @Autowired
    private MockMvcTester mockMvcTester;

    @MockitoBean
    private WalletService walletService;

    private Wallet walletWithId(UUID customerId, String currency) {
        Wallet wallet = new Wallet(customerId, currency);
        ReflectionTestUtils.setField(wallet, "id", UUID.randomUUID());
        return wallet;
    }

    @Test
    void createWallet_returns201WithLocationAndBody_onValidRequest() {
        UUID customerId = UUID.randomUUID();
        Wallet created = walletWithId(customerId, "PHP");
        when(walletService.createWallet(any(UUID.class), anyString())).thenReturn(created);

        assertThat(mockMvcTester.post().uri("/api/v1/wallets")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId":"%s","currency":"PHP"}""".formatted(customerId))
                .exchange())
                .hasStatus(201)
                .hasHeader("Location", "/api/v1/wallets/" + created.getId())
                .bodyJson().extractingPath("$.balance").isEqualTo("0.00");
    }

    @Test
    void createWallet_returns400VALIDATION_FAILED_whenCurrencyIsNotThreeUppercaseLetters() {
        assertThat(mockMvcTester.post().uri("/api/v1/wallets")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId":"%s","currency":"php"}""".formatted(UUID.randomUUID()))
                .exchange())
                .hasStatus(400)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void createWallet_returns403CUSTOMER_NOT_ACTIVE_whenServiceRejects() {
        UUID customerId = UUID.randomUUID();
        when(walletService.createWallet(any(UUID.class), anyString()))
                .thenThrow(new CustomerNotActiveException(customerId));

        assertThat(mockMvcTester.post().uri("/api/v1/wallets")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId":"%s","currency":"PHP"}""".formatted(customerId))
                .exchange())
                .hasStatus(403)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("CUSTOMER_NOT_ACTIVE");
    }

    @Test
    void createWallet_returns403KYC_NOT_VERIFIED_whenServiceRejects() {
        UUID customerId = UUID.randomUUID();
        when(walletService.createWallet(any(UUID.class), anyString()))
                .thenThrow(new KycNotVerifiedException(customerId));

        assertThat(mockMvcTester.post().uri("/api/v1/wallets")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId":"%s","currency":"PHP"}""".formatted(customerId))
                .exchange())
                .hasStatus(403)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("KYC_NOT_VERIFIED");
    }

    @Test
    void createWallet_returns409WALLET_ALREADY_EXISTS_FOR_CURRENCY_whenServiceRejects() {
        UUID customerId = UUID.randomUUID();
        when(walletService.createWallet(any(UUID.class), anyString()))
                .thenThrow(new WalletAlreadyExistsForCurrencyException(customerId, "PHP"));

        assertThat(mockMvcTester.post().uri("/api/v1/wallets")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId":"%s","currency":"PHP"}""".formatted(customerId))
                .exchange())
                .hasStatus(409)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("WALLET_ALREADY_EXISTS_FOR_CURRENCY");
    }

    @Test
    void getBalance_returns200WithBalance_onValidRequest() {
        Wallet wallet = walletWithId(UUID.randomUUID(), "PHP");
        wallet.credit(new java.math.BigDecimal("1500.00"));
        when(walletService.getWallet(wallet.getId())).thenReturn(wallet);

        assertThat(mockMvcTester.post().uri("/api/v1/wallets/balance")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"walletId":"%s"}""".formatted(wallet.getId()))
                .exchange())
                .hasStatus(200)
                .bodyJson().extractingPath("$.balance").isEqualTo("1500.00");
    }

    @Test
    void getBalance_returns404WALLET_NOT_FOUND_whenMissing() {
        UUID walletId = UUID.randomUUID();
        when(walletService.getWallet(walletId)).thenThrow(new WalletNotFoundException(walletId));

        assertThat(mockMvcTester.post().uri("/api/v1/wallets/balance")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"walletId":"%s"}""".formatted(walletId))
                .exchange())
                .hasStatus(404)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("WALLET_NOT_FOUND");
    }
}
