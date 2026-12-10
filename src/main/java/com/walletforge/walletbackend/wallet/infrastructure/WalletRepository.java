package com.walletforge.walletbackend.wallet.infrastructure;

import com.walletforge.walletbackend.wallet.domain.Wallet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletRepository extends JpaRepository<Wallet, UUID> {

    boolean existsByCustomerIdAndCurrency(UUID customerId, String currency);

    Optional<Wallet> findByCurrencyAndIsSystemTrue(String currency);

    // Exactly the locking query from docs/database/queries-and-locking.md Query 1: lock every
    // wallet in the id list, in ascending id order, in one round trip — deadlock-free regardless
    // of which caller treats which wallet as "source" and which as "destination"/"system". Native
    // SQL (not JPQL + @Lock) so the statement on the wire is literally the one the docs specify.
    @Query(value = "SELECT * FROM wallet WHERE id IN (:ids) ORDER BY id FOR UPDATE", nativeQuery = true)
    List<Wallet> lockForUpdate(@Param("ids") List<UUID> ids);
}
