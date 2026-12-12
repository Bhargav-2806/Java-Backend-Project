package com.walletforge.walletbackend.customer.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.walletforge.walletbackend.customer.application.CustomerService;
import com.walletforge.walletbackend.customer.domain.Customer;
import com.walletforge.walletbackend.customer.domain.CustomerNotFoundException;
import com.walletforge.walletbackend.customer.domain.EmailAlreadyExistsException;
import com.walletforge.walletbackend.customer.domain.KycStatus;
import com.walletforge.walletbackend.customer.domain.PhoneAlreadyExistsException;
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
    void createCustomer_returns400VALIDATION_FAILED_whenEmailIsNotWellFormed() {
        assertThat(mockMvcTester.post().uri("/api/v1/customers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName":"Juan Dela Cruz","email":"not-an-email","phone":"+639171234567"}""")
                .exchange())
                .hasStatus(400)
                .bodyJson().extractingPath("$.fieldErrors[0].field").isEqualTo("email");
    }

    @Test
    void createCustomer_returns400VALIDATION_FAILED_whenPhoneIsNotE164() {
        // Missing the leading '+' is the most common mistake, so it's the one worth a named test.
        assertThat(mockMvcTester.post().uri("/api/v1/customers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName":"Juan Dela Cruz","email":"juan@example.test","phone":"639171234567"}""")
                .exchange())
                .hasStatus(400)
                .bodyJson().extractingPath("$.fieldErrors[0].field").isEqualTo("phone");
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
    void createCustomer_returns409PHONE_ALREADY_EXISTS_whenServiceRejectsDuplicatePhone() {
        when(customerService.createCustomer(anyString(), anyString(), anyString()))
                .thenThrow(new PhoneAlreadyExistsException("+639171234567"));

        assertThat(mockMvcTester.post().uri("/api/v1/customers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName":"Juan Dela Cruz","email":"someone.else@example.test","phone":"+639171234567"}""")
                .exchange())
                .hasStatus(409)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("PHONE_ALREADY_EXISTS");
    }

    // Was 500 INTERNAL_ERROR (see docs/study/D03-02-testing-sample-cases.md §7 and
    // D03-03-code-review-against-requirements.md §3) until GlobalExceptionHandler grew a
    // HttpMessageNotReadableException handler — Spring's own JSON parsing throws that before our
    // controller method ever runs, so it used to fall through to the Exception catch-all.
    @Test
    void createCustomer_returns400VALIDATION_FAILED_whenJsonBodyIsMalformed() {
        assertThat(mockMvcTester.post().uri("/api/v1/customers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{not valid json")
                .exchange())
                .hasStatus(400)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void decideKyc_returns200WithUpdatedStatus_forVerified() {
        Customer decided = customerWithId("Juan Dela Cruz", "juan@example.test", "+639171234567");
        decided.decideKyc(KycStatus.VERIFIED, "ops-simulation");
        when(customerService.decideKyc(any(UUID.class), any(KycStatus.class), anyString())).thenReturn(decided);

        assertThat(mockMvcTester.post().uri("/api/v1/customers/kyc-decision")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId":"%s","kycStatus":"VERIFIED"}""".formatted(decided.getId()))
                .exchange())
                .hasStatus(200)
                .bodyJson().extractingPath("$.kycStatus").isEqualTo("VERIFIED");
    }

    @Test
    void decideKyc_returns200WithUpdatedStatus_forRejected() {
        Customer decided = customerWithId("Juan Dela Cruz", "juan@example.test", "+639171234567");
        decided.decideKyc(KycStatus.REJECTED, "ops-simulation");
        when(customerService.decideKyc(any(UUID.class), any(KycStatus.class), anyString())).thenReturn(decided);

        assertThat(mockMvcTester.post().uri("/api/v1/customers/kyc-decision")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId":"%s","kycStatus":"REJECTED"}""".formatted(decided.getId()))
                .exchange())
                .hasStatus(200)
                .bodyJson().extractingPath("$.kycStatus").isEqualTo("REJECTED");
    }

    @Test
    void decideKyc_returns400VALIDATION_FAILED_whenKycStatusIsMissing() {
        assertThat(mockMvcTester.post().uri("/api/v1/customers/kyc-decision")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId":"%s"}""".formatted(UUID.randomUUID()))
                .exchange())
                .hasStatus(400)
                .bodyJson().extractingPath("$.fieldErrors[0].field").isEqualTo("kycStatus");
    }

    @Test
    void decideKyc_returns404CUSTOMER_NOT_FOUND_whenCustomerDoesNotExist() {
        UUID missingId = UUID.randomUUID();
        when(customerService.decideKyc(any(UUID.class), any(KycStatus.class), anyString()))
                .thenThrow(new CustomerNotFoundException(missingId));

        assertThat(mockMvcTester.post().uri("/api/v1/customers/kyc-decision")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId":"%s","kycStatus":"VERIFIED"}""".formatted(missingId))
                .exchange())
                .hasStatus(404)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("CUSTOMER_NOT_FOUND");
    }

    // Same root cause as the malformed-JSON test: Jackson can't convert the string "not-a-uuid"
    // into customerId's UUID type while deserializing the body, throwing a
    // HttpMessageNotReadableException that GlobalExceptionHandler maps to 400.
    @Test
    void decideKyc_returns400VALIDATION_FAILED_whenCustomerIdIsNotAUuid() {
        assertThat(mockMvcTester.post().uri("/api/v1/customers/kyc-decision")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId":"not-a-uuid","kycStatus":"VERIFIED"}""")
                .exchange())
                .hasStatus(400)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("VALIDATION_FAILED");
    }

    // Same root cause as the malformed-JSON test: Jackson can't convert the string "NOT_A_STATUS"
    // into the KycStatus enum, throwing a HttpMessageNotReadableException that's now handled too.
    @Test
    void decideKyc_returns400VALIDATION_FAILED_whenKycStatusIsNotARecognizedEnumValue() {
        assertThat(mockMvcTester.post().uri("/api/v1/customers/kyc-decision")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId":"%s","kycStatus":"NOT_A_STATUS"}""".formatted(UUID.randomUUID()))
                .exchange())
                .hasStatus(400)
                .bodyJson().extractingPath("$.errorCode").isEqualTo("VALIDATION_FAILED");
    }
}
