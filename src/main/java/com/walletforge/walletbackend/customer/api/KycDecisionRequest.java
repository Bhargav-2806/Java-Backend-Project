package com.walletforge.walletbackend.customer.api;

import com.walletforge.walletbackend.customer.domain.KycStatus;
import jakarta.validation.constraints.NotNull;

// Body for the KYC simulation endpoint (`POST /api/v1/customers/{id}/kyc-decision`), e.g.
// {"kycStatus":"VERIFIED"}. Jackson matches the JSON field "kycStatus" to this component by name,
// and converts the string "VERIFIED" to the enum constant KycStatus.VERIFIED automatically.
public record KycDecisionRequest(@NotNull KycStatus kycStatus) {
}
