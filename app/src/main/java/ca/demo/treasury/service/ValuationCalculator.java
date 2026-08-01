package ca.demo.treasury.service;

import ca.demo.treasury.domain.Trade;
import ca.demo.treasury.domain.Valuation;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;

/**
 * Pure valuation formulas (no Spring, no database), using a simplified
 * ACT/365 simple-interest convention.
 *
 * <ul>
 *   <li>T-Bill: cash paid = face / (1 + rate * days / 365); face value is received at maturity.</li>
 *   <li>Repo: interest = cash * rate * days / 365; cash plus interest is returned at maturity.</li>
 * </ul>
 */
public final class ValuationCalculator {

    /** 365 days per year times 100, because rates are stored as percentages. */
    private static final BigDecimal DAY_COUNT_BASIS_PCT = BigDecimal.valueOf(36_500);
    private static final int MONEY_SCALE = 2;
    /** Extra precision for the intermediate factor, so rounding happens only once at the end. */
    private static final int FACTOR_SCALE = 12;

    private ValuationCalculator() {
        // utility class
    }

    /** Computes the cash flows of the given trade. */
    public static Valuation value(Trade trade) {
        long days = ChronoUnit.DAYS.between(trade.getSettlementDate(), trade.getMaturityDate());
        // Switch expression over the enum: adding a new TradeType without handling it will not compile.
        return switch (trade.getTradeType()) {
            case T_BILL -> valueTBill(trade, days);
            case REPO -> valueRepo(trade, days);
        };
    }

    private static Valuation valueTBill(Trade trade, long days) {
        BigDecimal face = trade.getNotional().setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal accrual = trade.getRatePct()
                .multiply(BigDecimal.valueOf(days))
                .divide(DAY_COUNT_BASIS_PCT, FACTOR_SCALE, RoundingMode.HALF_UP);
        BigDecimal factor = BigDecimal.ONE.add(accrual);
        BigDecimal cash = face.divide(factor, MONEY_SCALE, RoundingMode.HALF_UP);
        return new Valuation(days, cash, face, face.subtract(cash));
    }

    private static Valuation valueRepo(Trade trade, long days) {
        BigDecimal cash = trade.getNotional().setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal interest = trade.getNotional()
                .multiply(trade.getRatePct())
                .multiply(BigDecimal.valueOf(days))
                .divide(DAY_COUNT_BASIS_PCT, MONEY_SCALE, RoundingMode.HALF_UP);
        return new Valuation(days, cash, cash.add(interest), interest);
    }
}
