package com.walletforge.walletbackend.ledger.api;

import com.walletforge.walletbackend.ledger.application.TopUpService;
import com.walletforge.walletbackend.ledger.domain.Transaction;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * `POST /api/v1/wallets/{walletId}/top-ups` (docs/api/api-contract.md §4). Lives in `ledger`'s
 * `api` package, not `wallet`'s, even though the URL is wallet-shaped — see TopUpService's
 * Javadoc and docs/study/D04-01 for why the module split puts top-up here.
 */
@RestController
@RequestMapping("/api/v1/wallets/{walletId}/top-ups")
public class TopUpController {

    private final TopUpService topUpService;

    public TopUpController(TopUpService topUpService) {
        this.topUpService = topUpService;
    }

    @PostMapping
    public ResponseEntity<TopUpResponse> topUp(@PathVariable UUID walletId,
            @Valid @RequestBody TopUpRequest request) {
        Transaction transaction = topUpService.topUp(walletId, request.amount());
        return ResponseEntity.status(HttpStatus.CREATED).body(TopUpResponse.from(transaction, walletId));
    }
}
