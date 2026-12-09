package com.walletforge.walletbackend.customer.infrastructure;

import com.walletforge.walletbackend.customer.domain.Customer;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

// This is only an interface — no class implements it anywhere in our code. At startup, Spring Data
// JPA reads it and generates a working implementation automatically: JpaRepository<Customer, UUID>
// already gives us save(...), findById(...), findAll(), deleteById(...), etc. for free.
//
// existsByEmail / existsByPhone are "query derivation": Spring Data JPA parses the METHOD NAME
// itself ("exists" + "By" + "Email") and builds the SQL (`SELECT EXISTS (SELECT 1 FROM customer
// WHERE email = ?)`) from it — no @Query annotation or hand-written SQL needed for something this
// simple. The name has to exactly match a field on Customer ("email", "phone").
public interface CustomerRepository extends JpaRepository<Customer, UUID> {

    boolean existsByEmail(String email);

    boolean existsByPhone(String phone);
}
