package ca.demo.treasury.service;

/** Thrown when no trade exists for the given business reference. */
public class TradeNotFoundException extends RuntimeException {

    public TradeNotFoundException(String tradeRef) {
        super("Trade not found: " + tradeRef);
    }
}
