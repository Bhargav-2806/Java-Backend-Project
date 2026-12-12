package com.walletforge.walletbackend.customer.api;

import com.walletforge.walletbackend.customer.application.CustomerService;
import com.walletforge.walletbackend.customer.domain.Customer;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Thin on purpose: validate input, call one service method, map the result — no business logic,
 * never return a JPA entity directly (that's `CustomerResponse`'s job). `POST /customers` is
 * docs/api/api-contract.md §1. `POST /customers/kyc-decision` is the Day 3 KYC simulation
 * slice (LLD §2) — not one of the 8 graded endpoints; Day 6 will put this behind an
 * Operations/Admin role check. By request, `customerId` is read from the request body here (and
 * on every id-carrying endpoint in this codebase) rather than the URL path.
 */
@RestController // = @Controller + @ResponseBody: every method's return value is written straight
                 // into the HTTP response body as JSON, instead of being treated as a view name.
@RequestMapping("/api/v1/customers") // every method below is relative to this base path
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    // No path given to @PostMapping -> this handles POST /api/v1/customers exactly.
    @PostMapping
    public ResponseEntity<CustomerResponse> createCustomer(
            // @RequestBody: parse the JSON request body into this record.
            // @Valid: before this method even runs, check every constraint annotation on
            // CreateCustomerRequest's fields (@NotBlank, @Email, @Pattern, ...). If any fail,
            // Spring throws MethodArgumentNotValidException itself — our code below never sees an
            // invalid request; GlobalExceptionHandler turns that exception into 400 VALIDATION_FAILED.
            @Valid @RequestBody CreateCustomerRequest request) {
        Customer customer = customerService.createCustomer(request.fullName(), request.email(), request.phone());
        // Map the entity to the DTO the API actually returns — see CustomerResponse.from(...).
        CustomerResponse body = CustomerResponse.from(customer);
        // 201 Created, with a Location header pointing at the new resource's URL — standard REST
        // convention for "here is the thing you just created".
        return ResponseEntity.created(URI.create("/api/v1/customers/" + customer.getId())).body(body);
    }

    @PostMapping("/kyc-decision") // handles POST /api/v1/customers/kyc-decision
    public ResponseEntity<CustomerResponse> decideKyc(@Valid @RequestBody KycDecisionRequest request) {
        // "ops-simulation": a placeholder actor until Day 6 reads the real one from the JWT subject.
        Customer customer = customerService.decideKyc(request.customerId(), request.kycStatus(), "ops-simulation");
        return ResponseEntity.ok(CustomerResponse.from(customer)); // 200 OK, not 201 — nothing new was created
    }
}
