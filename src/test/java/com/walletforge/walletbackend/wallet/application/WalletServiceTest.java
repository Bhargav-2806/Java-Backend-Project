package com.walletforge.walletbackend.wallet.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private CustomerService customerService;

    @Mock
    private LimitService limitService;

    @InjectMocks
    private WalletService walletService;

    private Customer verifiedActiveCustomer(UUID customerId) {
        Customer customer = new Customer("Juan Dela Cruz", "juan@example.test", "+639171234567", "self-registration");
        customer.decideKyc(KycStatus.VERIFIED, "ops-simulation");
        when(customerService.getById(customerId)).thenReturn(customer);
        return customer;
    }

    @Test
    void createWallet_savesActiveWalletAndDefaultLimit_whenCustomerIsEligible() {
        UUID customerId = UUID.randomUUID();
        verifiedActiveCustomer(customerId);
        when(walletRepository.existsByCustomerIdAndCurrency(customerId, "PHP")).thenReturn(false);
        when(walletRepository.save(any(Wallet.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Wallet created = walletService.createWallet(customerId, "PHP");

        assertThat(created.getCustomerId()).isEqualTo(customerId);
        assertThat(created.getCurrency()).isEqualTo("PHP");
        assertThat(created.getBalance()).isEqualByComparingTo("0.00");
        verify(limitService).createDefaultLimit(any());
    }

    @Test
    void createWallet_throwsCustomerNotActive_whenCustomerIsNotActive() {
        UUID customerId = UUID.randomUUID();
        Customer customer = new Customer("Juan Dela Cruz", "juan@example.test", "+639171234567", "self-registration");
        ReflectionTestUtils.setField(customer, "status", CustomerStatus.SUSPENDED);
        when(customerService.getById(customerId)).thenReturn(customer);

        assertThatThrownBy(() -> walletService.createWallet(customerId, "PHP"))
                .isInstanceOf(CustomerNotActiveException.class);
        verify(walletRepository, never()).save(any());
    }

    @Test
    void createWallet_throwsKycNotVerified_whenCustomerKycIsPending() {
        UUID customerId = UUID.randomUUID();
        Customer customer = new Customer("Juan Dela Cruz", "juan@example.test", "+639171234567", "self-registration");
        when(customerService.getById(customerId)).thenReturn(customer); // starts ACTIVE/PENDING

        assertThatThrownBy(() -> walletService.createWallet(customerId, "PHP"))
                .isInstanceOf(KycNotVerifiedException.class);
        verify(walletRepository, never()).save(any());
    }

    @Test
    void createWallet_throwsWalletAlreadyExistsForCurrency_whenOneAlreadyExists() {
        UUID customerId = UUID.randomUUID();
        verifiedActiveCustomer(customerId);
        when(walletRepository.existsByCustomerIdAndCurrency(customerId, "PHP")).thenReturn(true);

        assertThatThrownBy(() -> walletService.createWallet(customerId, "PHP"))
                .isInstanceOf(WalletAlreadyExistsForCurrencyException.class);
        verify(walletRepository, never()).save(any());
    }

    @Test
    void getWallet_throwsWalletNotFound_whenMissing() {
        UUID walletId = UUID.randomUUID();
        when(walletRepository.findById(walletId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> walletService.getWallet(walletId))
                .isInstanceOf(WalletNotFoundException.class);
    }

    @Test
    void lockForUpdate_sortsIdsAscending_beforeQuerying() {
        UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID second = UUID.fromString("00000000-0000-0000-0000-000000000002");
        when(walletRepository.lockForUpdate(List.of(first, second))).thenReturn(List.of());

        walletService.lockForUpdate(List.of(second, first)); // deliberately passed out of order

        verify(walletRepository).lockForUpdate(List.of(first, second));
    }
}
