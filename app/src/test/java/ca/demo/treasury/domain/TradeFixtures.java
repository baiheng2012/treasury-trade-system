package ca.demo.treasury.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Factory methods that build valid Trade objects for tests. */
public final class TradeFixtures {

    private TradeFixtures() {
        // utility class, not meant to be instantiated
    }

    /** A valid 90-day T-Bill with the given business reference. */
    public static Trade aTBill(String tradeRef) {
        return new Trade(
                tradeRef,
                TradeType.T_BILL,
                "RBC Capital Markets",
                "CAD",
                new BigDecimal("1000000.00"),
                new BigDecimal("2.750000"),
                LocalDate.of(2026, 11, 27),   // trade date
                LocalDate.of(2026, 11, 28),   // settlement date
                LocalDate.of(2027, 2, 26));   // maturity date
    }
}
