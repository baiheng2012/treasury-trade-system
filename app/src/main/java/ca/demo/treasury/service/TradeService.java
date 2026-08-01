package ca.demo.treasury.service;

import ca.demo.treasury.domain.InvalidStateTransitionException;
import ca.demo.treasury.domain.Trade;
import ca.demo.treasury.domain.TradeAudit;
import ca.demo.treasury.domain.TradeStatus;
import ca.demo.treasury.domain.Valuation;
import ca.demo.treasury.repository.TradeAuditRepository;
import ca.demo.treasury.repository.TradeRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business operations on trades: creation, lifecycle transitions with an audit trail,
 * and valuation.
 *
 * <p>Every state change and its audit record are written in one database transaction,
 * so a trade can never change status without leaving an audit entry (and vice versa).
 */
@Service
public class TradeService {

    private static final Logger log = LoggerFactory.getLogger(TradeService.class);

    private final TradeRepository tradeRepository;
    private final TradeAuditRepository auditRepository;
    private final Clock clock;

    // Constructor injection: Spring supplies the three collaborators. Tests pass mocks instead.
    public TradeService(TradeRepository tradeRepository,
                        TradeAuditRepository auditRepository,
                        Clock clock) {
        this.tradeRepository = tradeRepository;
        this.auditRepository = auditRepository;
        this.clock = clock;
    }

    /**
     * Creates a trade in status NEW and records the creation in the audit trail.
     *
     * @throws DuplicateTradeException if the reference is already used
     */
    @Transactional
    public Trade createTrade(CreateTradeCommand command, String user) {
        if (tradeRepository.existsByTradeRef(command.tradeRef())) {
            throw new DuplicateTradeException(command.tradeRef());
        }
        // The pre-check gives a friendly error; under a concurrent race the database
        // UNIQUE constraint remains the final guard.
        Trade trade = new Trade(command.tradeRef(), command.tradeType(), command.counterparty(),
                command.currency(), command.notional(), command.ratePct(),
                command.tradeDate(), command.settlementDate(), command.maturityDate());
        Trade saved = tradeRepository.save(trade);
        auditRepository.save(new TradeAudit(saved.getId(), null, TradeStatus.NEW, user, "Trade created"));
        log.info("Trade {} created by {}", saved.getTradeRef(), user);
        return saved;
    }

    /**
     * Moves a trade to a new status and records who did it.
     *
     * @throws TradeNotFoundException          if the reference is unknown
     * @throws InvalidStateTransitionException if the state machine forbids the move
     * @throws BusinessRuleException           if a business rule forbids it (e.g. early settlement)
     */
    @Transactional
    public Trade transition(String tradeRef, TradeStatus target, String user, String comment) {
        Trade trade = findByRef(tradeRef);
        TradeStatus oldStatus = trade.getStatus();

        // Check explicitly first so the state-machine error wins over business-rule errors.
        if (!oldStatus.canTransitionTo(target)) {
            throw new InvalidStateTransitionException(oldStatus, target);
        }
        enforceBusinessRules(trade, target);

        trade.transitionTo(target);
        // Flush now: the UPDATE runs inside this transaction and an optimistic-locking
        // conflict (concurrent modification) surfaces here rather than at commit time.
        tradeRepository.saveAndFlush(trade);
        auditRepository.save(new TradeAudit(trade.getId(), oldStatus, target, user, comment));
        log.info("Trade {} moved {} -> {} by {}", tradeRef, oldStatus, target, user);
        return trade;
    }


    /**
     * Lists trades, optionally filtered by status.
     *
     * @param status the status to filter on, or null for all trades
     */
    @Transactional(readOnly = true)
    public List<Trade> listTrades(TradeStatus status) {
        return status == null ? tradeRepository.findAll() : tradeRepository.findByStatus(status);
    }

    /** Returns the trade with the given reference. */
    @Transactional(readOnly = true)
    public Trade getByRef(String tradeRef) {
        return findByRef(tradeRef);
    }




    /** Returns the audit history of a trade, oldest first. */
    @Transactional(readOnly = true)
    public List<TradeAudit> getHistory(String tradeRef) {
        Trade trade = findByRef(tradeRef);
        return auditRepository.findByTradeIdOrderByChangedAtAscIdAsc(trade.getId());
    }

    /** Computes the cash flows of the trade. */
    @Transactional(readOnly = true)
    public Valuation valuate(String tradeRef) {
        return ValuationCalculator.value(findByRef(tradeRef));
    }

    private Trade findByRef(String tradeRef) {
        return tradeRepository.findByTradeRef(tradeRef)
                .orElseThrow(() -> new TradeNotFoundException(tradeRef));
    }

    /** Rules beyond the state machine. Currently: a trade cannot settle before its settlement date. */
    private void enforceBusinessRules(Trade trade, TradeStatus target) {
        if (target == TradeStatus.SETTLED && LocalDate.now(clock).isBefore(trade.getSettlementDate())) {
            throw new BusinessRuleException("Trade " + trade.getTradeRef()
                    + " cannot be settled before its settlement date " + trade.getSettlementDate());
        }
    }
}
