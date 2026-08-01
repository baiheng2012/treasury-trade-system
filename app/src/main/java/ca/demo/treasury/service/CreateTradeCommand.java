package ca.demo.treasury.service;

import ca.demo.treasury.domain.TradeType;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Input for creating a trade. A plain immutable carrier so the service does not depend
 * on web-layer classes; Step 4 will map the REST request body onto it.
 */
public record CreateTradeCommand(String tradeRef,
                                 TradeType tradeType,
                                 String counterparty,
                                 String currency,
                                 BigDecimal notional,
                                 BigDecimal ratePct,
                                 LocalDate tradeDate,
                                 LocalDate settlementDate,
                                 LocalDate maturityDate) {
}
