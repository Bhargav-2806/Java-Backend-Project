package com.walletforge.walletbackend.customer.application;

import com.walletforge.walletbackend.customer.domain.Customer;
import com.walletforge.walletbackend.customer.domain.CustomerNotFoundException;
import com.walletforge.walletbackend.customer.domain.EmailAlreadyExistsException;
import com.walletforge.walletbackend.customer.domain.KycStatus;
import com.walletforge.walletbackend.customer.domain.PhoneAlreadyExistsException;
import com.walletforge.walletbackend.customer.infrastructure.CustomerRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns the `customer` use cases and their transaction boundaries. "Use case" just means: one thing
 * a caller wants to get done ("register a customer", "decide their KYC"). Everything the
 * controller needs is one call to a method here.
 *
 * No security/role check here yet — Day 6 adds JWT + RBAC in front of this service; until then
 * anyone can call either endpoint. Flagging that clearly so it isn't mistaken for a finished state.
 */
@Service // tells Spring "create one instance of this and make it injectable elsewhere" (a "bean")
public class CustomerService {

    // A named constant instead of a magic string repeated in code — also documents, in one place,
    // that this value is a placeholder until real authentication exists.
    private static final String SELF_REGISTRATION = "self-registration";

    // Constructor injection: Spring sees this constructor, notices it needs a CustomerRepository,
    // and passes in the one it already created (repositories are auto-implemented by Spring Data
    // JPA — see CustomerRepository.java, there's no class body to write). We could instead write
    // `@Autowired private CustomerRepository customerRepository;` (field injection), but
    // constructor injection is preferred: it makes "this class cannot exist without a repository"
    // visible in the type signature, and it lets a test construct a CustomerService with a mock
    // repository with no Spring involved at all (see CustomerServiceTest).
    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    // @Transactional = everything inside this method runs as one database transaction: either
    // every change commits, or (if an exception is thrown) every change rolls back. Nothing here
    // can leave the database with half of a customer saved.
    @Transactional
    public Customer createCustomer(String fullName, String email, String phone) {
        // Checked here (not just left to the DB's UNIQUE constraint) so we can return the specific,
        // documented 409 error code instead of a generic constraint-violation 500. The UNIQUE
        // constraint in V1__create_customer.sql is still the real safety net for the rare case
        // where two requests both pass this check at almost the same instant (see the study note,
        // §8, question 2) — this check is what makes the *normal* case return the right error.
        if (customerRepository.existsByEmail(email)) {
            throw new EmailAlreadyExistsException(email);
        }
        if (customerRepository.existsByPhone(phone)) {
            throw new PhoneAlreadyExistsException(phone);
        }

        // Build the entity in memory first (nothing touches the database yet)...
        Customer customer = new Customer(fullName, email, phone, SELF_REGISTRATION);
        // ...then save() is what actually issues the INSERT and returns the entity with its
        // generated id/createdAt/version filled in.
        return customerRepository.save(customer);
    }

    // Read-only lookup for another module to use (wallet.application.WalletService checks
    // eligibility before creating a wallet) — exposed here, not CustomerRepository directly, so
    // `wallet` never reaches past this module's own service (docs/04-folder-structure.md's module
    // rule: "a module may call another module only through its application service").
    @Transactional(readOnly = true)
    public Customer getById(UUID customerId) {
        return customerRepository.findById(customerId)
                .orElseThrow(() -> new CustomerNotFoundException(customerId));
    }

    @Transactional
    public Customer decideKyc(UUID customerId, KycStatus newStatus, String decidedBy) {
        // findById returns Optional<Customer> — "maybe there, maybe not" — because a lookup by id
        // can always fail to find a row. orElseThrow turns the "not found" case into our own
        // exception instead of letting callers deal with an Optional.
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new CustomerNotFoundException(customerId));

        // `customer` is "managed" by this transaction's persistence context (Hibernate is watching
        // it because we just loaded it inside this same @Transactional method). So just mutating
        // its field through decideKyc(...) is enough — Hibernate compares the object's state to
        // what it loaded and writes the UPDATE automatically when the transaction commits
        // ("dirty checking"). Calling customerRepository.save(customer) here would do no harm, but
        // would also do nothing extra — it's already going to be saved.
        customer.decideKyc(newStatus, decidedBy);
        return customer;
    }
}
