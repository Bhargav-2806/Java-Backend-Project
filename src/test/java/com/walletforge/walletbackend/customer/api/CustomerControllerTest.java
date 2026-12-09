package com.walletforge.walletbackend.customer.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.walletforge.walletbackend.customer.application.CustomerService;
import com.walletforge.walletbackend.customer.domain.Customer;
import com.walletforge.walletbackend.customer.domain.EmailAlreadyExistsException;
import com.walletforge.walletbackend.customer.domain.KycStatus;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
// Spring Boot 4 moved @WebMvcTest out of spring-boot-test-autoconfigure and into its own
// spring-boot-webmvc-test module, under this new package.
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * @WebMvcTest loads only the web layer (controller + GlobalExceptionHandler + CorrelationIdFilter)
 * — no database, no full application context — with CustomerService replaced by a Mockito mock.
 * This is what proves validation, status codes and the error body shape without needing Postgres
 * running, which matters on Day 3 before docker-compose has even been started yet.
 */
@WebMvcTest(CustomerController.class)
class CustomerControllerTest {

    @Autowired
    private MockMvcTester mockMvcTester;

    @MockitoBean
    private CustomerService customerService;

    private Customer customerWithId(String fullName, String email, String phone) {
        Customer customer = new Customer(fullName, email, phone, "self-registration");
        // Customer.id is only assigned by Hibernate on persist (@GeneratedValue). CustomerService is
        // mocked here, so nothing ever persists it — ReflectionTestUtils fills it in for the test,
        // the standard Spring way to give a detached entity an id it would otherwise only get from the DB.
        ReflectionTestUtils.setField(customer, "id", UUID.randomUUID());
        return customer;
    }

    @Test
    void createCustomer_returns201WithLocationAndBody_onValidRequest() {
        Customer created = customerWithId("Juan Dela Cruz", "juan@example.test", "+639171234567");
        when(customerService.createCustomer(anyString(), anyString(), anyString())).thenReturn(created);

        assertThat(mockMvcTester.post().uri("/api/v1/customers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName":"Juan Dela Cruz","email":"juan@example.test","phone":"+639171234567"}""")
                .exchange())
                .hasStatus(201)
                .hasHeader("Location", "/api/v1/customers/" + created.getId())
                .bodyJson().extractingPath("$.kycStatus").isEqualTo("PENDING");
    }

    @Test
    void createCustomer_returns400VALIDATION_FAILED_whenFullNameIsBlank() {
        assertThat(mockMvcTester.post().uri("/api/v1/customers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName":"","email":"juan@example.test","phone":"+639171234567"}""")
                .exchange())
                .hasStatus(400)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void createCustomer_returns409EMAIL_ALREADY_EXISTS_whenServiceRejectsDuplicateEmail() {
        when(customerService.createCustomer(anyString(), anyString(), anyString()))
                .thenThrow(new EmailAlreadyExistsException("juan@example.test"));

        assertThat(mockMvcTester.post().uri("/api/v1/customers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName":"Juan Dela Cruz","email":"juan@example.test","phone":"+639171234567"}""")
                .exchange())
                .hasStatus(409)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("EMAIL_ALREADY_EXISTS");
    }

    @Test
    void decideKyc_returns200WithUpdatedStatus() {
        Customer decided = customerWithId("Juan Dela Cruz", "juan@example.test", "+639171234567");
        decided.decideKyc(KycStatus.VERIFIED, "ops-simulation");
        when(customerService.decideKyc(any(UUID.class), any(KycStatus.class), anyString())).thenReturn(decided);

        assertThat(mockMvcTester.post().uri("/api/v1/customers/{id}/kyc-decision", decided.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"kycStatus":"VERIFIED"}""")
                .exchange())
                .hasStatus(200)
                .bodyJson().extractingPath("$.kycStatus").isEqualTo("VERIFIED");
    }
}
