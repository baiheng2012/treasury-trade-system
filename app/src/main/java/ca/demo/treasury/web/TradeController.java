package ca.demo.treasury.web;

import ca.demo.treasury.domain.Trade;
import ca.demo.treasury.domain.TradeStatus;
import ca.demo.treasury.service.TradeService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST endpoints for trades. Deliberately thin: it only converts HTTP to service calls and back.
 * Business logic lives in TradeService; error translation lives in ApiExceptionHandler.
 *
 * <p>The acting user is taken from the X-User header. This is a placeholder for real
 * authentication (e.g. Spring Security + SSO), which is out of scope for this project.
 */
@RestController
@RequestMapping("/api/trades")
public class TradeController {

    private static final String USER_HEADER = "X-User";
    /** Matches the length of the trade_audit.changed_by column. */
    private static final int MAX_USER_LENGTH = 50;

    private final TradeService tradeService;

    public TradeController(TradeService tradeService) {
        this.tradeService = tradeService;
    }

    /** POST /api/trades: creates a trade; responds 201 with a Location header. */
    @PostMapping
    public ResponseEntity<TradeResponse> create(@Valid @RequestBody CreateTradeRequest request,
                                                @RequestHeader(USER_HEADER) String user) {
        requireValidUser(user);
        Trade trade = tradeService.createTrade(request.toCommand(), user);
        // Builds http://host/api/trades/{ref} from the current request URL
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{tradeRef}")
                .buildAndExpand(trade.getTradeRef())
                .toUri();
        return ResponseEntity.created(location).body(TradeResponse.from(trade));
    }

    /** GET /api/trades/{tradeRef}: one trade. */
    @GetMapping("/{tradeRef}")
    public TradeResponse get(@PathVariable String tradeRef) {
        return TradeResponse.from(tradeService.getByRef(tradeRef));
    }

    /** GET /api/trades?status=NEW: all trades, optionally filtered by status. */
    @GetMapping
    public List<TradeResponse> list(@RequestParam(required = false) TradeStatus status) {
        return tradeService.listTrades(status).stream().map(TradeResponse::from).toList();
    }

    /** POST /api/trades/{tradeRef}/transitions: moves the trade to another status. */
    @PostMapping("/{tradeRef}/transitions")
    public TradeResponse transition(@PathVariable String tradeRef,
                                    @Valid @RequestBody TransitionRequest request,
                                    @RequestHeader(USER_HEADER) String user) {
        requireValidUser(user);
        Trade trade = tradeService.transition(tradeRef, request.targetStatus(), user, request.comment());
        return TradeResponse.from(trade);
    }

    /** GET /api/trades/{tradeRef}/history: audit trail, oldest first. */
    @GetMapping("/{tradeRef}/history")
    public List<AuditResponse> history(@PathVariable String tradeRef) {
        return tradeService.getHistory(tradeRef).stream().map(AuditResponse::from).toList();
    }

    /** GET /api/trades/{tradeRef}/valuation: cash flows of the trade. */
    @GetMapping("/{tradeRef}/valuation")
    public ValuationResponse valuation(@PathVariable String tradeRef) {
        return ValuationResponse.of(tradeRef, tradeService.valuate(tradeRef));
    }

    /** Rejects blank or over-long user names before they reach the database (changed_by is VARCHAR2(50)). */
    private static void requireValidUser(String user) {
        if (user == null || user.isBlank()) {
            throw new BadRequestException("Header " + USER_HEADER + " must not be blank");
        }
        if (user.length() > MAX_USER_LENGTH) {
            throw new BadRequestException(
                    "Header " + USER_HEADER + " must be at most " + MAX_USER_LENGTH + " characters");
        }
    }
}
