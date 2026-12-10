package com.walletforge.walletbackend.shared.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** docs/design/low-level-design.md §1 — the rules a Money value is never allowed to violate. */
class MoneyTest {

    @Test
    void normalizesScaleTo2_whenFewerThan2DecimalsAreGiven() {
        assertThat(new Money(new BigDecimal("10"), "PHP").amount()).isEqualByComparingTo("10.00");
        assertThat(new Money(new BigDecimal("10.5"), "PHP").amount()).isEqualByComparingTo("10.50");
    }

    @Test
    void throwsInvalidAmount_whenMoreThan2DecimalsAreGiven() {
        assertThatThrownBy(() -> new Money(new BigDecimal("10.555"), "PHP"))
                .isInstanceOf(InvalidAmountException.class);
    }

    @Test
    void throwsInvalidAmount_whenAmountIsZeroOrNegative() {
        assertThatThrownBy(() -> new Money(new BigDecimal("0.00"), "PHP"))
                .isInstanceOf(InvalidAmountException.class);
        assertThatThrownBy(() -> new Money(new BigDecimal("-5.00"), "PHP"))
                .isInstanceOf(InvalidAmountException.class);
    }

    @Test
    void throwsInvalidAmount_whenAmountIsNull() {
        assertThatThrownBy(() -> new Money(null, "PHP")).isInstanceOf(InvalidAmountException.class);
    }
}
