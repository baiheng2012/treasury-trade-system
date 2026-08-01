package ca.demo.treasury.service;

/** Thrown when creating a trade whose business reference is already in use. */
public class DuplicateTradeException extends RuntimeException {

    public DuplicateTradeException(String tradeRef) {
        super("Trade reference already exists: " + tradeRef);
    }
}
