package ca.demo.treasury.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.demo.treasury.domain.Trade;
import ca.demo.treasury.domain.TradeAudit;
import ca.demo.treasury.domain.TradeStatus;
import ca.demo.treasury.domain.TradeType;
import ca.demo.treasury.repository.TradeAuditRepository;
import ca.demo.treasury.repository.TradeRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;

/**
 * Integration tests: full Spring context and the real Oracle container.
 *
 * <p>The test class is deliberately NOT @Transactional: each service call must run in its
 * own real transaction, otherwise we would not be testing commit/rollback behaviour.
 * Because nothing is rolled back automatically, each test uses unique references and
 * removes its own data afterwards.
 * Requires: docker compose up -d
 */
@SpringBootTest
class TradeServiceIntegrationTest {

    @Autowired
    private TradeService tradeService;

    @Autowired
    private TradeRepository tradeRepository;

    @Autowired
    private TradeAuditRepository auditRepository;

    private final List<String> createdRefs = new ArrayList<>();

    /** Deletes the audit rows first (foreign key), then the trades created by the test. */
    @AfterEach
    void cleanUp() {
        for (String ref : createdRefs) {
            tradeRepository.findByTradeRef(ref).ifPresent(trade -> {
                auditRepository.deleteAll(
                        auditRepository.findByTradeIdOrderByChangedAtAscIdAsc(trade.getId()));
                tradeRepository.delete(trade);
            });
        }
        createdRefs.clear();
    }

    @Test
    void fullLifecyclePersistsStatusAndAuditTrail() {
        String ref = newRef();
        tradeService.createTrade(aCommand(ref), "alice");
        tradeService.transition(ref, TradeStatus.VALIDATED, "bob", "validated");
        tradeService.transition(ref, TradeStatus.CONFIRMED, "carol", "confirmed");

        assertThat(tradeService.getByRef(ref).getStatus()).isEqualTo(TradeStatus.CONFIRMED);
        List<TradeAudit> history = tradeService.getHistory(ref);
        assertThat(history).extracting(TradeAudit::getNewStatus)
                .containsExactly(TradeStatus.NEW, TradeStatus.VALIDATED, TradeStatus.CONFIRMED);
        assertThat(history).extracting(TradeAudit::getChangedBy)
                .containsExactly("alice", "bob", "carol");
    }

    @Test
    void failedAuditWriteRollsBackTheStatusChange() {
        String ref = newRef();
        tradeService.createTrade(aCommand(ref), "alice");
        String tooLongUser = "x".repeat(60); // column changed_by is VARCHAR2(50)

        assertThatThrownBy(() -> tradeService.transition(ref, TradeStatus.VALIDATED, tooLongUser, "boom"))
                .isInstanceOf(DataAccessException.class);

        // Re-read in a fresh transaction: the UPDATE must have been rolled back with the failed INSERT.
        Trade reloaded = tradeRepository.findByTradeRef(ref).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(TradeStatus.NEW);
        assertThat(reloaded.getVersion()).isZero();
        assertThat(tradeService.getHistory(ref)).hasSize(1); // only the creation record
    }

    private String newRef() {
        String ref = "IT-" + UUID.randomUUID().toString().substring(0, 8);
        createdRefs.add(ref);
        return ref;
    }

    private static CreateTradeCommand aCommand(String ref) {
        LocalDate today = LocalDate.now();
        return new CreateTradeCommand(ref, TradeType.T_BILL, "RBC Capital Markets", "CAD",
                new BigDecimal("1000000.00"), new BigDecimal("2.75"),
                today, today.plusDays(1), today.plusDays(91));
    }
}
