package com.walletforge.walletbackend.ledger.api;

import com.walletforge.walletbackend.ledger.application.TopUpService;
import com.walletforge.walletbackend.ledger.domain.Transaction;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * `POST /api/v1/wallets/top-ups` (docs/api/api-contract.md §4). Lives in `ledger`'s `api`
 * package, not `wallet`'s — see TopUpService's Javadoc and docs/study/D04-01 for why the module
 * split puts top-up here. `walletId` is read from the body by request, rather than the URL path.
 */
@RestController
@RequestMapping("/api/v1/wallets/top-ups")
public class TopUpController {

    private final TopUpService topUpService;

    public TopUpController(TopUpService topUpService) {
        this.topUpService = topUpService;
    }

    @PostMapping
    public ResponseEntity<TopUpResponse> topUp(@Valid @RequestBody TopUpRequest request) {
        Transaction transaction = topUpService.topUp(request.walletId(), request.amount());
        return ResponseEntity.status(HttpStatus.CREATED).body(TopUpResponse.from(transaction, request.walletId()));
    }
}
