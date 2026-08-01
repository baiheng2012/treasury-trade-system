package ca.demo.treasury.web;

import ca.demo.treasury.domain.TradeType;
import ca.demo.treasury.service.CreateTradeCommand;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Request body for creating a trade. Validation here covers format and size limits that
 * match the database columns; business rules (date ordering etc.) are enforced by the domain.
 */
public record CreateTradeRequest(
        // The reference ends up in URLs, so only URL-safe characters are accepted.
        @NotBlank @Size(max = 30)
        @Pattern(regexp = "[A-Za-z0-9_-]*", message = "may only contain letters, digits, '_' and '-'")
        String tradeRef,

        @NotNull TradeType tradeType,

        @NotBlank @Size(max = 100) String counterparty,

        @NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter uppercase ISO currency code")
        String currency,

        // NUMBER(18,2) in the database: at most 16 integer digits and 2 decimals
        @NotNull @Positive @Digits(integer = 16, fraction = 2) BigDecimal notional,

        // NUMBER(9,6) in the database: at most 3 integer digits and 6 decimals
        @NotNull @Digits(integer = 3, fraction = 6) BigDecimal ratePct,

        @NotNull LocalDate tradeDate,
        @NotNull LocalDate settlementDate,
        @NotNull LocalDate maturityDate) {

    /** Converts the web-layer request into the service-layer command. */
    public CreateTradeCommand toCommand() {
        return new CreateTradeCommand(tradeRef, tradeType, counterparty, currency,
                notional, ratePct, tradeDate, settlementDate, maturityDate);
    }
}
