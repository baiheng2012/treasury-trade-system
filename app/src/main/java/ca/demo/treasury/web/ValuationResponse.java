package ca.demo.treasury.web;

import ca.demo.treasury.domain.Valuation;
import java.math.BigDecimal;

/** JSON view of a valuation, tagged with the trade it belongs to. */
public record ValuationResponse(
        String tradeRef,
        long days,
        BigDecimal settlementAmount,
        BigDecimal maturityAmount,
        BigDecimal interest) {

    public static ValuationResponse of(String tradeRef, Valuation valuation) {
        return new ValuationResponse(tradeRef, valuation.days(), valuation.settlementAmount(),
                valuation.maturityAmount(), valuation.interest());
    }
}
