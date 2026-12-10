package com.walletforge.walletbackend.ledger.infrastructure;

import com.walletforge.walletbackend.ledger.domain.LedgerEntry;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {
}
