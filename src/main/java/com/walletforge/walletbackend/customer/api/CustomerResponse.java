package com.walletforge.walletbackend.customer.api;

import com.walletforge.walletbackend.customer.domain.Customer;
import com.walletforge.walletbackend.customer.domain.CustomerStatus;
import com.walletforge.walletbackend.customer.domain.KycStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * Response shape for both customer endpoints (docs/api/api-contract.md §1). `eligible` is an
 * addition beyond that contract, requested by the LLD ("exposed as a read-only field so the API
 * doesn't force clients to re-derive it", docs/design/low-level-design.md §2) — noted in
 * docs/study/D03-01 and added to api-contract.md.
 *
 * Deliberately does NOT include `phone` (the entity has it, the request has it) — the contract
 * doesn't ask for it in the response, and the fewer fields a response exposes, the less a client
 * has to assume will stay there forever.
 */
public record CustomerResponse(
        UUID id,
        String fullName,
        String email,
        CustomerStatus status,
        KycStatus kycStatus,
        boolean eligible,
        Instant createdAt) {

    // A small static "mapper" method: turns the internal entity into the external DTO. Keeping
    // this logic here (not in the controller, not in the entity) means there is exactly one place
    // that decides "this is what a Customer looks like over the wire".
    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getFullName(),
                customer.getEmail(),
                customer.getStatus(),
                customer.getKycStatus(),
                customer.isEligible(), // computed fresh every time, not stored anywhere
                customer.getCreatedAt());
    }
}
