package ca.demo.treasury.domain;

/** Thrown when a trade is asked to move to a state not allowed by the state machine. */
public class InvalidStateTransitionException extends RuntimeException {

    public InvalidStateTransitionException(TradeStatus from, TradeStatus to) {
        super("Cannot transition trade from " + from + " to " + to);
    }
}
