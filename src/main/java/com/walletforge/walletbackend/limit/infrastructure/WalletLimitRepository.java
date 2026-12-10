package com.walletforge.walletbackend.limit.infrastructure;

import com.walletforge.walletbackend.limit.domain.WalletLimit;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletLimitRepository extends JpaRepository<WalletLimit, UUID> {
}
