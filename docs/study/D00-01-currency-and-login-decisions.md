# D00-01 · Two early decisions: currency and login (Keycloak)

**Date:** 2026-12-08 · **Day:** 0 (planning) · **Status:** decided for now, can be revisited before Day 3

You asked whether to discuss questions 8 and 9 now or later. Short answer: **we go with the simple,
safe choice now** (one currency, Keycloak), and you can change your mind before we write the code that
depends on it (currency: Day 3 migrations; Keycloak: Day 6 security). Here is what each choice means.

---

## Decision 8 · Single currency (PHP) or multi-currency?

### The concept in plain words
Every wallet holds money in some currency, like Philippine Peso (PHP) or US Dollar (USD).
- **Single currency** means every wallet is in PHP. A transfer moves PHP from one wallet to another.
- **Multi-currency** means a customer could have a PHP wallet *and* a USD wallet, and a transfer from
  USD to PHP would need an **exchange rate** (FX), a rate source, rate expiry, rounding of the converted
  amount, and a ledger with an extra "FX conversion" account so debits still equal credits.

### Why money needs care either way
- We never use `double` for money: `0.1 + 0.2` in `double` is `0.30000000000000004`.
- We use `BigDecimal` and store it as `NUMERIC(19,2)` in PostgreSQL. "Scale 2" means 2 digits after the
  decimal point (centavos).
- Rounding rule: `RoundingMode.HALF_EVEN` ("banker's rounding"). But for customer input we prefer to
  **reject** an amount with more than 2 decimals rather than silently round it.
- Compare amounts with `compareTo`, not `equals` (`new BigDecimal("1.0").equals(new BigDecimal("1.00"))`
  is `false`!).

### What we chose and why
**Single currency per wallet, default PHP, scale 2. Transfers only between wallets with the same
currency.**
- The assignment asks for "BigDecimal and explicit currency scale/rounding". It does **not** ask for
  currency exchange. We still store a `currency` column everywhere and check that both wallets match,
  so the design is ready for more currencies later.
- PHP fits the client context (GCash is a Philippine wallet).
- FX would add a lot of rules that aren't graded, and it would make the ledger harder to explain.

### What the code will look like (preview)
```java
/** A money amount that is always in one currency and always has exactly 2 decimal places. */
public record Money(BigDecimal amount, String currency) {
    public Money {
        // Reject 10.555 instead of silently rounding it: the customer must see exactly what moves.
        if (amount.scale() > 2) throw new InvalidAmountException("Max 2 decimal places");
        amount = amount.setScale(2, RoundingMode.HALF_EVEN); // 10 → 10.00, so all amounts look the same
    }
}
```

### Reviewer question you should be able to answer
*"Why didn't you support currency conversion?"* → It isn't in the 3.1 scope; we kept a currency column
and a same-currency check so the model is extensible, and avoided FX rules that would complicate the
balanced-ledger guarantee.

---

## Decision 9 · Keycloak or a simple token simulator?

### The concept in plain words
- A **JWT** (JSON Web Token) is a signed "ID card" that the client sends with every request in the
  `Authorization: Bearer <token>` header. It says who you are (`sub`), your roles, who issued it (`iss`),
  who it's meant for (`aud`) and when it expires (`exp`).
- Our wallet backend is a **resource server**: it does not log people in. It only **checks** the ID card:
  is the signature valid, is the issuer the one we trust, is the audience us, has it expired?
- Someone has to **issue** those tokens. That's the **identity provider** (IdP).

### The two options
| | Keycloak (in Docker) | Simple token simulator |
|-|----------------------|------------------------|
| What it is | A real, free, open-source OAuth2/OpenID Connect server | A small endpoint or script in our project that signs tokens with a test key |
| Realism | Same as production: real issuer, real key rotation (JWKS), real login flow | "Fake" but acceptable — the assignment allows "an approved OAuth2 identity-provider simulator" |
| Effort | ~1–2 hours to set up a realm, client, roles and users (we export it to a file so it's repeatable) | ~1 hour of code |
| Testing bad tokens | Expired/wrong-audience tokens are harder to make from Keycloak, so tests use generated tokens anyway | Easy |
| Interview value | High: Keycloak is widely used | Lower |

### What we chose and why
**Keycloak in Docker Compose for running the app, plus test-generated tokens in automated tests.**
- Running against Keycloak proves real JWT validation (signature via JWKS, issuer, audience, expiry),
  which is graded under Security (10%).
- For automated tests (expired, malformed, wrong issuer, wrong audience), we sign our own test tokens,
  because that's the easiest way to produce every bad case.
- Roles we'll create: `CUSTOMER`, `OPERATIONS`, `ADMIN`.
- If Keycloak setup becomes a time sink, the fallback is the simulator. Your code doesn't change much,
  because Spring Security only needs an issuer URL / public key.

### Reviewer question you should be able to answer
*"Do you just decode the token?"* → No. Spring Security's resource server verifies the signature with
the issuer's public keys (JWKS), and we added validators for issuer, audience and expiry. Tests prove a
token that fails any of these gets `401`.
