package com.walletforge.walletbackend.ledger.infrastructure;

import com.walletforge.walletbackend.ledger.domain.Transaction;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {
}
