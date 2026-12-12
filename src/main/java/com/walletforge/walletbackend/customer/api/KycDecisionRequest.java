package com.walletforge.walletbackend.customer.api;

import com.walletforge.walletbackend.customer.domain.KycStatus;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

// Body for the KYC simulation endpoint (`POST /api/v1/customers/kyc-decision`), e.g.
// {"customerId":"...","kycStatus":"VERIFIED"}. customerId identifies which customer, in the body
// rather than the URL path, by request. Jackson matches each JSON field to this component by name,
// and converts the string "VERIFIED" to the enum constant KycStatus.VERIFIED automatically.
public record KycDecisionRequest(@NotNull UUID customerId, @NotNull KycStatus kycStatus) {
}
