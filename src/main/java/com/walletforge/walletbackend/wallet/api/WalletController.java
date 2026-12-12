package com.walletforge.walletbackend.wallet.api;

import com.walletforge.walletbackend.wallet.application.WalletService;
import com.walletforge.walletbackend.wallet.domain.Wallet;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Thin on purpose, same rule as CustomerController. `POST /wallets` is docs/api/api-contract.md
 * §2, `POST /wallets/balance` is §3. Object-level authorization ("own wallet, or staff") is
 * Day 6 — until then, same as every Day-3/4 endpoint, anyone can call either method. By request,
 * `walletId` is read from the request body everywhere, including balance lookup — which is why
 * that endpoint is a `POST`, not a `GET` (a `GET` can't reliably carry a body).
 */
@RestController
@RequestMapping("/api/v1/wallets")
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @PostMapping
    public ResponseEntity<WalletResponse> createWallet(@Valid @RequestBody CreateWalletRequest request) {
        Wallet wallet = walletService.createWallet(request.customerId(), request.currency());
        return ResponseEntity.created(URI.create("/api/v1/wallets/" + wallet.getId()))
                .body(WalletResponse.from(wallet));
    }

    @PostMapping("/balance")
    public ResponseEntity<BalanceResponse> getBalance(@Valid @RequestBody BalanceRequest request) {
        Wallet wallet = walletService.getWallet(request.walletId());
        return ResponseEntity.ok(BalanceResponse.from(wallet));
    }
}
