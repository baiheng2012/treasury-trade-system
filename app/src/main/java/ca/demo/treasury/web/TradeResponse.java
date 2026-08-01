package ca.demo.treasury.web;

import ca.demo.treasury.domain.Trade;
import ca.demo.treasury.domain.TradeStatus;
import ca.demo.treasury.domain.TradeType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** JSON view of a trade. The database id is intentionally not exposed; the business reference is the key. */
public record TradeResponse(
        String tradeRef,
        TradeType tradeType,
        String counterparty,
        String currency,
        BigDecimal notional,
        BigDecimal ratePct,
        LocalDate tradeDate,
        LocalDate settlementDate,
        LocalDate maturityDate,
        TradeStatus status,
        Long version,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    /** Maps a Trade entity to its response representation. */
    public static TradeResponse from(Trade trade) {
        return new TradeResponse(trade.getTradeRef(), trade.getTradeType(), trade.getCounterparty(),
                trade.getCurrency(), trade.getNotional(), trade.getRatePct(),
                trade.getTradeDate(), trade.getSettlementDate(), trade.getMaturityDate(),
                trade.getStatus(), trade.getVersion(), trade.getCreatedAt(), trade.getUpdatedAt());
    }
}
