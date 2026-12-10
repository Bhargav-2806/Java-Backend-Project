package com.walletforge.walletbackend.shared.money;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Wraps an amount + currency and enforces docs/design/low-level-design.md §1 in its compact
 * constructor, so an invalid Money object can never exist:
 * - amount must be present and strictly positive (> 0.00);
 * - amount must not carry more than 2 decimal places — we never silently round an input the
 *   customer didn't intend (a "10.555" top-up is rejected, not quietly turned into "10.56");
 * - the amount is normalized to exactly scale 2 (e.g. "10" -> "10.00") so every stored/returned
 *   value looks the same regardless of how the caller wrote it.
 *
 * A record, not a class: this is a pure value — two Moneys with the same amount/currency are
 * interchangeable, which is exactly what a record's generated equals()/hashCode() give for free.
 */
public record Money(BigDecimal amount, String currency) {

    public Money {
        if (amount == null) {
            throw new InvalidAmountException("Amount is required.");
        }
        if (currency == null || currency.isBlank()) {
            throw new InvalidAmountException("Currency is required.");
        }
        // scale() is the number of digits after the decimal point as the caller actually wrote
        // it — "10.555" has scale 3. Checked BEFORE normalizing, so we can tell the difference
        // between "the caller wrote 2 or fewer decimals" and "there was more precision we'd have
        // to throw away".
        if (amount.scale() > 2) {
            throw new InvalidAmountException(
                    "Amount must have at most 2 decimal places; got '%s'.".formatted(amount.toPlainString()));
        }
        if (amount.signum() <= 0) {
            throw new InvalidAmountException(
                    "Amount must be strictly greater than 0; got '%s'.".formatted(amount.toPlainString()));
        }
        // setScale(2, HALF_EVEN) here only pads trailing zeros (e.g. "10" -> "10.00", "10.5" ->
        // "10.50") — it can never round away precision, because the scale<=2 check above already
        // guaranteed there's nothing past the 2nd decimal place to round.
        amount = amount.setScale(2, RoundingMode.HALF_EVEN);
    }
}
