package ca.demo.treasury.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ca.demo.treasury.domain.InvalidStateTransitionException;
import ca.demo.treasury.domain.Trade;
import ca.demo.treasury.domain.TradeAudit;
import ca.demo.treasury.domain.TradeFixtures;
import ca.demo.treasury.domain.TradeStatus;
import ca.demo.treasury.domain.TradeType;
import ca.demo.treasury.domain.Valuation;
import ca.demo.treasury.repository.TradeAuditRepository;
import ca.demo.treasury.repository.TradeRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Unit tests for TradeService with mocked repositories: no Spring context, no database.
 * "Today" is fixed to 2026-11-27 so the settlement-date rule is deterministic.
 */
@ExtendWith(MockitoExtension.class)
class TradeServiceTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-11-27T12:00:00Z"), ZoneOffset.UTC);

    @Mock
    private TradeRepository tradeRepository;

    @Mock
    private TradeAuditRepository auditRepository;

    private TradeService service;

    @BeforeEach
    void setUp() {
        service = new TradeService(tradeRepository, auditRepository, FIXED_CLOCK);
    }

    // ---------- createTrade ----------

    @Test
    void createTradeSavesTradeAndWritesInitialAuditRecord() {
        // Simulate the database assigning an id on insert (Trade has no setId on purpose).
        when(tradeRepository.save(any(Trade.class))).thenAnswer(invocation -> {
            Trade trade = invocation.getArgument(0);
            ReflectionTestUtils.setField(trade, "id", 42L);
            return trade;
        });

        Trade result = service.createTrade(aCommand("TB-S-001"), "alice");

        assertThat(result.getStatus()).isEqualTo(TradeStatus.NEW);
        ArgumentCaptor<TradeAudit> captor = ArgumentCaptor.forClass(TradeAudit.class);
        verify(auditRepository).save(captor.capture());
        TradeAudit audit = captor.getValue();
        assertThat(audit.getTradeId()).isEqualTo(42L);
        assertThat(audit.getOldStatus()).isNull();
        assertThat(audit.getNewStatus()).isEqualTo(TradeStatus.NEW);
        assertThat(audit.getChangedBy()).isEqualTo("alice");
    }

    @Test
    void createTradeRejectsDuplicateReference() {
        when(tradeRepository.existsByTradeRef("TB-S-002")).thenReturn(true);

        assertThatThrownBy(() -> service.createTrade(aCommand("TB-S-002"), "alice"))
                .isInstanceOf(DuplicateTradeException.class)
                .hasMessageContaining("TB-S-002");

        verify(tradeRepository, never()).save(any());
        verifyNoInteractions(auditRepository);
    }

    // ---------- transition ----------

    @Test
    void transitionUpdatesStatusAndWritesAuditRecord() {
        Trade trade = persisted(TradeFixtures.aTBill("TB-S-003"), 7L);
        when(tradeRepository.findByTradeRef("TB-S-003")).thenReturn(Optional.of(trade));

        Trade result = service.transition("TB-S-003", TradeStatus.VALIDATED, "bob", "checked");

        assertThat(result.getStatus()).isEqualTo(TradeStatus.VALIDATED);
        verify(tradeRepository).saveAndFlush(trade);
        ArgumentCaptor<TradeAudit> captor = ArgumentCaptor.forClass(TradeAudit.class);
        verify(auditRepository).save(captor.capture());
        TradeAudit audit = captor.getValue();
        assertThat(audit.getTradeId()).isEqualTo(7L);
        assertThat(audit.getOldStatus()).isEqualTo(TradeStatus.NEW);
        assertThat(audit.getNewStatus()).isEqualTo(TradeStatus.VALIDATED);
        assertThat(audit.getChangedBy()).isEqualTo("bob");
        assertThat(audit.getCommentText()).isEqualTo("checked");
    }

    @Test
    void transitionToUnknownTradeFails() {
        when(tradeRepository.findByTradeRef("NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transition("NOPE", TradeStatus.VALIDATED, "bob", null))
                .isInstanceOf(TradeNotFoundException.class)
                .hasMessageContaining("NOPE");
    }

    @Test
    void invalidTransitionWritesNothing() {
        Trade trade = persisted(TradeFixtures.aTBill("TB-S-004"), 8L);
        when(tradeRepository.findByTradeRef("TB-S-004")).thenReturn(Optional.of(trade));

        assertThatThrownBy(() -> service.transition("TB-S-004", TradeStatus.SETTLED, "bob", null))
                .isInstanceOf(InvalidStateTransitionException.class);

        assertThat(trade.getStatus()).isEqualTo(TradeStatus.NEW);
        verify(tradeRepository, never()).saveAndFlush(any());
        verifyNoInteractions(auditRepository);
    }

    @Test
    void cannotSettleBeforeSettlementDate() {
        // The fixture settles on 2026-11-28, but "today" is 2026-11-27.
        Trade trade = persisted(TradeFixtures.aTBill("TB-S-005"), 9L);
        trade.transitionTo(TradeStatus.VALIDATED);
        trade.transitionTo(TradeStatus.CONFIRMED);
        when(tradeRepository.findByTradeRef("TB-S-005")).thenReturn(Optional.of(trade));

        assertThatThrownBy(() -> service.transition("TB-S-005", TradeStatus.SETTLED, "bob", null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("settlement date");

        assertThat(trade.getStatus()).isEqualTo(TradeStatus.CONFIRMED);
        verify(tradeRepository, never()).saveAndFlush(any());
        verifyNoInteractions(auditRepository);
    }

    @Test
    void canSettleOnSettlementDate() {
        // Settlement date equals "today" (2026-11-27).
        Trade trade = persisted(new Trade("TB-S-006", TradeType.T_BILL, "RBC", "CAD",
                new BigDecimal("1000000.00"), new BigDecimal("2.75"),
                LocalDate.of(2026, 11, 27), LocalDate.of(2026, 11, 27), LocalDate.of(2027, 2, 25)), 10L);
        trade.transitionTo(TradeStatus.VALIDATED);
        trade.transitionTo(TradeStatus.CONFIRMED);
        when(tradeRepository.findByTradeRef("TB-S-006")).thenReturn(Optional.of(trade));

        Trade result = service.transition("TB-S-006", TradeStatus.SETTLED, "bob", "settled");

        assertThat(result.getStatus()).isEqualTo(TradeStatus.SETTLED);
    }

    // ---------- queries ----------

    @Test
    void getHistoryReturnsAuditRecordsOfTheTrade() {
        Trade trade = persisted(TradeFixtures.aTBill("TB-S-007"), 11L);
        List<TradeAudit> records = List.of(new TradeAudit(11L, null, TradeStatus.NEW, "alice", "created"));
        when(tradeRepository.findByTradeRef("TB-S-007")).thenReturn(Optional.of(trade));
        when(auditRepository.findByTradeIdOrderByChangedAtAscIdAsc(11L)).thenReturn(records);

        assertThat(service.getHistory("TB-S-007")).isEqualTo(records);
    }

    @Test
    void valuateDelegatesToCalculator() {
        Trade trade = persisted(TradeFixtures.aTBill("TB-S-008"), 12L);
        when(tradeRepository.findByTradeRef("TB-S-008")).thenReturn(Optional.of(trade));

        Valuation valuation = service.valuate("TB-S-008");

        assertThat(valuation).isEqualTo(ValuationCalculator.value(trade));
    }

    @Test
    void listTradesWithoutFilterReturnsAllTrades() {
        List<Trade> all = List.of(TradeFixtures.aTBill("TB-S-009"), TradeFixtures.aTBill("TB-S-010"));
        when(tradeRepository.findAll()).thenReturn(all);

        assertThat(service.listTrades(null)).isEqualTo(all);
    }

    @Test
    void listTradesWithStatusFiltersByStatus() {
        List<Trade> validated = List.of(TradeFixtures.aTBill("TB-S-011"));
        when(tradeRepository.findByStatus(TradeStatus.VALIDATED)).thenReturn(validated);

        assertThat(service.listTrades(TradeStatus.VALIDATED)).isEqualTo(validated);
        verify(tradeRepository, never()).findAll();
    }

    // ---------- helpers ----------

    private static CreateTradeCommand aCommand(String tradeRef) {
        return new CreateTradeCommand(tradeRef, TradeType.T_BILL, "RBC Capital Markets", "CAD",
                new BigDecimal("1000000.00"), new BigDecimal("2.75"),
                LocalDate.of(2026, 11, 27), LocalDate.of(2026, 11, 28), LocalDate.of(2027, 2, 26));
    }

    /** Pretends the trade was already saved by giving it a database id via reflection. */
    private static Trade persisted(Trade trade, long id) {
        ReflectionTestUtils.setField(trade, "id", id);
        return trade;
    }
}
