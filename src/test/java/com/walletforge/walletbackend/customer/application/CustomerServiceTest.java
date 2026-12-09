package com.walletforge.walletbackend.customer.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.walletforge.walletbackend.customer.domain.Customer;
import com.walletforge.walletbackend.customer.domain.CustomerNotFoundException;
import com.walletforge.walletbackend.customer.domain.EmailAlreadyExistsException;
import com.walletforge.walletbackend.customer.domain.KycStatus;
import com.walletforge.walletbackend.customer.domain.PhoneAlreadyExistsException;
import com.walletforge.walletbackend.customer.infrastructure.CustomerRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Pure Mockito — no Spring context, no database — so this runs in milliseconds and tests only the
 * service's own logic (the uniqueness checks, the not-found case). The repository itself is tested
 * for real against Postgres separately, once Testcontainers is introduced later in the project.
 */
@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @InjectMocks
    private CustomerService customerService;

    @Test
    void createCustomer_savesActivePendingCustomer_whenEmailAndPhoneAreNew() {
        when(customerRepository.existsByEmail("juan@example.test")).thenReturn(false);
        when(customerRepository.existsByPhone("+639171234567")).thenReturn(false);
        when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Customer created = customerService.createCustomer("Juan Dela Cruz", "juan@example.test", "+639171234567");

        assertThat(created.getFullName()).isEqualTo("Juan Dela Cruz");
        assertThat(created.getKycStatus()).isEqualTo(KycStatus.PENDING);
        assertThat(created.isEligible()).isFalse(); // PENDING KYC is never eligible, even though ACTIVE
        verify(customerRepository).save(any(Customer.class));
    }

    @Test
    void createCustomer_throwsEmailAlreadyExists_whenEmailIsTaken() {
        when(customerRepository.existsByEmail("juan@example.test")).thenReturn(true);

        assertThatThrownBy(() -> customerService.createCustomer("Juan Dela Cruz", "juan@example.test", "+639171234567"))
                .isInstanceOf(EmailAlreadyExistsException.class);
    }

    @Test
    void createCustomer_throwsPhoneAlreadyExists_whenEmailIsNewButPhoneIsTaken() {
        when(customerRepository.existsByEmail("juan@example.test")).thenReturn(false);
        when(customerRepository.existsByPhone("+639171234567")).thenReturn(true);

        assertThatThrownBy(() -> customerService.createCustomer("Juan Dela Cruz", "juan@example.test", "+639171234567"))
                .isInstanceOf(PhoneAlreadyExistsException.class);
    }

    @Test
    void decideKyc_updatesKycStatus_whenCustomerExists() {
        Customer existing = new Customer("Juan Dela Cruz", "juan@example.test", "+639171234567", "self-registration");
        UUID customerId = UUID.randomUUID();
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(existing));

        Customer decided = customerService.decideKyc(customerId, KycStatus.VERIFIED, "ops-simulation");

        assertThat(decided.getKycStatus()).isEqualTo(KycStatus.VERIFIED);
        assertThat(decided.isEligible()).isTrue(); // ACTIVE + VERIFIED now
    }

    @Test
    void decideKyc_throwsCustomerNotFound_whenCustomerDoesNotExist() {
        UUID missingId = UUID.randomUUID();
        when(customerRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> customerService.decideKyc(missingId, KycStatus.VERIFIED, "ops-simulation"))
                .isInstanceOf(CustomerNotFoundException.class);
    }
}
