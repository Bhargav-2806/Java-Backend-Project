package com.walletforge.walletbackend.wallet.api;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * `POST /api/v1/wallets/balance` request body (docs/api/api-contract.md §3). Balance lookup is a
 * `POST`, not a `GET`, so that `walletId` can be read from the request body by request, same as
 * every other id-carrying endpoint in this codebase — a `GET` request conventionally never carries
 * a body, so it couldn't do this as a `GET`.
 */
public record BalanceRequest(@NotNull UUID walletId) {
}
