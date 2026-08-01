package ca.demo.treasury.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Unit tests for the trade lifecycle state machine.
 * Pure Java: no Spring context and no database, so these run in milliseconds.
 */
class TradeStatusTest {

    // @ParameterizedTest runs the same test body once per CSV row.
    // JUnit converts the text "NEW" into TradeStatus.NEW automatically.
    @ParameterizedTest(name = "{0} -> {1} is allowed")
    @CsvSource({
            "NEW,VALIDATED",
            "NEW,CANCELLED",
            "VALIDATED,CONFIRMED",
            "VALIDATED,CANCELLED",
            "CONFIRMED,SETTLED",
            "CONFIRMED,CANCELLED"
    })
    void allowsForwardAndCancelTransitions(TradeStatus from, TradeStatus to) {
        assertThat(from.canTransitionTo(to)).isTrue();
    }

    @ParameterizedTest(name = "{0} -> {1} is rejected")
    @CsvSource({
            "NEW,NEW",
            "NEW,CONFIRMED",
            "NEW,SETTLED",
            "VALIDATED,NEW",
            "VALIDATED,SETTLED",
            "CONFIRMED,VALIDATED",
            "SETTLED,CANCELLED",
            "SETTLED,NEW",
            "CANCELLED,NEW",
            "CANCELLED,VALIDATED"
    })
    void rejectsSkippingBackwardAndOutOfTerminalTransitions(TradeStatus from, TradeStatus to) {
        assertThat(from.canTransitionTo(to)).isFalse();
    }

    @Test
    void settledAndCancelledAreTerminal() {
        assertThat(TradeStatus.SETTLED.isTerminal()).isTrue();
        assertThat(TradeStatus.CANCELLED.isTerminal()).isTrue();
        assertThat(TradeStatus.NEW.isTerminal()).isFalse();
        assertThat(TradeStatus.CONFIRMED.isTerminal()).isFalse();
    }
}
