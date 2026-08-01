package ca.demo.treasury.web;

import ca.demo.treasury.domain.TradeStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Request body for moving a trade to another lifecycle status. */
public record TransitionRequest(
        @NotNull TradeStatus targetStatus,
        @Size(max = 400) String comment) {
}
