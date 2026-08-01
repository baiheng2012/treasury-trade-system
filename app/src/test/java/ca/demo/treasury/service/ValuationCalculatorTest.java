package ca.demo.treasury.service;

import static org.assertj.core.api.Assertions.assertThat;

import ca.demo.treasury.domain.Trade;
import ca.demo.treasury.domain.TradeFixtures;
import ca.demo.treasury.domain.TradeType;
import ca.demo.treasury.domain.Valuation;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the valuation formulas. The inputs are chosen so the expected results
 * can be verified by hand: 3.65% * 10 / 365 = 0.1% and 3.65% * 100 / 365 = 1%.
 */
class ValuationCalculatorTest {

    private static final LocalDate SETTLEMENT = LocalDate.of(2026, 12, 1);

    @Test
    void repoInterestIsSimpleActual365() {
        // 1,000,000 * 3.65% * 10 / 365 = 1,000.00 exactly
        Trade repo = aTrade(TradeType.REPO, "1000000.00", "3.65", SETTLEMENT.plusDays(10));

        Valuation valuation = ValuationCalculator.value(repo);

        assertThat(valuation.interest()).isEqualByComparingTo("1000.00");
        assertThat(valuation.settlementAmount()).isEqualByComparingTo("1000000.00");
        assertThat(valuation.maturityAmount()).isEqualByComparingTo("1001000.00");
    }

    @Test
    void tBillCashIsFaceValueDiscountedAtYield() {
        // factor = 1 + 3.65% * 100 / 365 = 1.01, so cash = 1,000,000 / 1.01 = 990,099.0099... -> 990,099.01
        Trade bill = aTrade(TradeType.T_BILL, "1000000.00", "3.65", SETTLEMENT.plusDays(100));

        Valuation valuation = ValuationCalculator.value(bill);

        assertThat(valuation.settlementAmount()).isEqualByComparingTo("990099.01");
        assertThat(valuation.maturityAmount()).isEqualByComparingTo("1000000.00");
        assertThat(valuation.interest()).isEqualByComparingTo("9900.99");
    }

    @Test
    void interestIsAlwaysMaturityMinusSettlement() {
        Valuation valuation = ValuationCalculator.value(TradeFixtures.aTBill("TB-V-001"));

        assertThat(valuation.settlementAmount().add(valuation.interest()))
                .isEqualByComparingTo(valuation.maturityAmount());
    }

    @Test
    void amountsAreRoundedToCents() {
        Trade bill = aTrade(TradeType.T_BILL, "1000000.00", "2.75", SETTLEMENT.plusDays(90));
        Trade repo = aTrade(TradeType.REPO, "1234567.89", "2.75", SETTLEMENT.plusDays(33));

        for (Valuation v : new Valuation[] {ValuationCalculator.value(bill), ValuationCalculator.value(repo)}) {
            assertThat(v.settlementAmount().scale()).isEqualTo(2);
            assertThat(v.maturityAmount().scale()).isEqualTo(2);
            assertThat(v.interest().scale()).isEqualTo(2);
        }
    }

    @Test
    void reportsActualDayCount() {
        Trade bill = aTrade(TradeType.T_BILL, "1000000.00", "3.65", SETTLEMENT.plusDays(100));

        assertThat(ValuationCalculator.value(bill).days()).isEqualTo(100);
    }

    /** Builds a trade whose trade date equals the settlement date, which the rules allow. */
    private Trade aTrade(TradeType type, String notional, String ratePct, LocalDate maturity) {
        return new Trade("V-1", type, "Test Bank", "CAD",
                new BigDecimal(notional), new BigDecimal(ratePct),
                SETTLEMENT, SETTLEMENT, maturity);
    }
}
