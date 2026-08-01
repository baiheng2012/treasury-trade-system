package ca.demo.treasury.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Lifecycle states of a trade.
 *
 * <pre>
 * NEW -> VALIDATED -> CONFIRMED -> SETTLED
 *   \        \            \
 *    +--------+------------+--> CANCELLED   (any non-terminal state)
 * </pre>
 *
 * SETTLED and CANCELLED are terminal: no further transitions are allowed.
 * The transition rules live here so there is a single source of truth.
 */
public enum TradeStatus {
    NEW,
    VALIDATED,
    CONFIRMED,
    SETTLED,
    CANCELLED;

    /** Returns the set of states reachable directly from this state. */
    public Set<TradeStatus> allowedNext() {
        // A switch expression: every enum constant must be covered, otherwise compile error.
        return switch (this) {
            case NEW -> EnumSet.of(VALIDATED, CANCELLED);
            case VALIDATED -> EnumSet.of(CONFIRMED, CANCELLED);
            case CONFIRMED -> EnumSet.of(SETTLED, CANCELLED);
            case SETTLED, CANCELLED -> EnumSet.noneOf(TradeStatus.class);
        };
    }

    /** True if a trade in this state may move to the target state. */
    public boolean canTransitionTo(TradeStatus target) {
        return allowedNext().contains(target);
    }

    /** True if no further transition is possible from this state. */
    public boolean isTerminal() {
        return allowedNext().isEmpty();
    }
}
