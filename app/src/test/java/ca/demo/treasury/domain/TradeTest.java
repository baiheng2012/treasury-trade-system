package ca.demo.treasury.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Unit tests for Trade business rules (no database involved). */
class TradeTest {

    @Test
    void newTradeStartsInNewStatus() {
        Trade trade = TradeFixtures.aTBill("TB-001");

        assertThat(trade.getStatus()).isEqualTo(TradeStatus.NEW);
    }

    @Test
    void walksThroughFullLifecycle() {
        Trade trade = TradeFixtures.aTBill("TB-002");

        trade.transitionTo(TradeStatus.VALIDATED);
        trade.transitionTo(TradeStatus.CONFIRMED);
        trade.transitionTo(TradeStatus.SETTLED);

        assertThat(trade.getStatus()).isEqualTo(TradeStatus.SETTLED);
    }

    @Test
    void rejectsInvalidTransitionAndKeepsOldStatus() {
        Trade trade = TradeFixtures.aTBill("TB-003");

        assertThatThrownBy(() -> trade.transitionTo(TradeStatus.SETTLED))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("NEW")
                .hasMessageContaining("SETTLED");
        assertThat(trade.getStatus()).isEqualTo(TradeStatus.NEW);
    }

    @Test
    void cannotLeaveTerminalState() {
        Trade trade = TradeFixtures.aTBill("TB-004");
        trade.transitionTo(TradeStatus.CANCELLED);

        assertThatThrownBy(() -> trade.transitionTo(TradeStatus.VALIDATED))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void rejectsNonPositiveNotional() {
        assertThatThrownBy(() -> newTradeWith(BigDecimal.ZERO,
                LocalDate.of(2026, 11, 27), LocalDate.of(2026, 11, 28), LocalDate.of(2027, 2, 26)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("notional");
    }

    @Test
    void rejectsSettlementBeforeTradeDate() {
        assertThatThrownBy(() -> newTradeWith(new BigDecimal("100.00"),
                LocalDate.of(2026, 11, 27), LocalDate.of(2026, 11, 26), LocalDate.of(2027, 2, 26)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("settlement");
    }

    @Test
    void rejectsMaturityNotAfterSettlement() {
        assertThatThrownBy(() -> newTradeWith(new BigDecimal("100.00"),
                LocalDate.of(2026, 11, 27), LocalDate.of(2026, 11, 28), LocalDate.of(2026, 11, 28)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maturity");
    }

    /** Small helper so each test only spells out the values it cares about. */
    private Trade newTradeWith(BigDecimal notional, LocalDate tradeDate,
                               LocalDate settlementDate, LocalDate maturityDate) {
        return new Trade("TB-X", TradeType.T_BILL, "Test Bank", "CAD",
                notional, new BigDecimal("2.5"), tradeDate, settlementDate, maturityDate);
    }
}
