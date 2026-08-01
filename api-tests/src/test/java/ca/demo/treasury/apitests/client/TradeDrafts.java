package ca.demo.treasury.apitests.client;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Builds valid create-trade request bodies with a unique business reference. */
public final class TradeDrafts {

    private TradeDrafts() {
        // utility class
    }

    /**
     * @param refPrefix            prefix of the generated reference, e.g. "BDD-"; lets test data be cleaned up by prefix
     * @param settlementOffsetDays 0 = settles today, 1 = settles tomorrow
     * @param days                 days between settlement and maturity
     */
    public static Map<String, Object> draft(String refPrefix, String type, BigDecimal notional,
                                            BigDecimal ratePct, int settlementOffsetDays, int days) {
        LocalDate today = LocalDate.now();
        LocalDate settlement = today.plusDays(settlementOffsetDays);
        Map<String, Object> draft = new LinkedHashMap<>();
        draft.put("tradeRef", refPrefix + UUID.randomUUID().toString().substring(0, 8));
        draft.put("tradeType", type);
        draft.put("counterparty", "BDD Test Bank");
        draft.put("currency", "CAD");
        draft.put("notional", notional);
        draft.put("ratePct", ratePct);
        // ISO strings: the API expects yyyy-MM-dd
        draft.put("tradeDate", today.toString());
        draft.put("settlementDate", settlement.toString());
        draft.put("maturityDate", settlement.plusDays(days).toString());
        return draft;
    }
}
