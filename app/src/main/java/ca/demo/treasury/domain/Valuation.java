package ca.demo.treasury.domain;

import java.math.BigDecimal;

/**
 * Cash-flow summary of a trade, all amounts in the trade currency with 2 decimals.
 *
 * @param days             actual number of days from settlement to maturity
 * @param settlementAmount cash exchanged on the settlement date
 * @param maturityAmount   cash exchanged on the maturity date
 * @param interest         maturityAmount minus settlementAmount
 */
public record Valuation(long days,
                        BigDecimal settlementAmount,
                        BigDecimal maturityAmount,
                        BigDecimal interest) {
}
