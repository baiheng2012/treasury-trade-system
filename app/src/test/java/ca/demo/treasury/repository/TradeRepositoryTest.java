package ca.demo.treasury.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.demo.treasury.domain.Trade;
import ca.demo.treasury.domain.TradeAudit;
import ca.demo.treasury.domain.TradeFixtures;
import ca.demo.treasury.domain.TradeStatus;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Integration tests for the repositories against the real Oracle container.
 *
 * <p>@DataJpaTest starts only the JPA slice of Spring (entities, repositories, Flyway),
 * not the web layer. Each test runs in a transaction that is rolled back afterwards,
 * so tests leave no data behind. Replace.NONE stops Spring from swapping Oracle for
 * an in-memory H2 database: we want to test against the real thing.
 * Requires: docker compose up -d
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TradeRepositoryTest {

    @Autowired
    private TradeRepository tradeRepository;

    @Autowired
    private TradeAuditRepository auditRepository;

    @Test
    void savesTradeAndFindsItByReference() {
        // saveAndFlush forces the INSERT to run now, so constraint violations surface inside the test
        Trade saved = tradeRepository.saveAndFlush(TradeFixtures.aTBill("TB-R-001"));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getVersion()).isZero();
        assertThat(saved.getCreatedAt()).isNotNull();

        Optional<Trade> found = tradeRepository.findByTradeRef("TB-R-001");
        assertThat(found).isPresent();
        assertThat(found.get().getNotional()).isEqualByComparingTo("1000000.00");
        assertThat(found.get().getStatus()).isEqualTo(TradeStatus.NEW);
    }

    @Test
    void rejectsDuplicateTradeReference() {
        tradeRepository.saveAndFlush(TradeFixtures.aTBill("TB-R-002"));

        // The UNIQUE constraint uq_trade_ref in the database is the last line of defence
        assertThatThrownBy(() -> tradeRepository.saveAndFlush(TradeFixtures.aTBill("TB-R-002")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void findsTradesByStatus() {
        Trade stayNew = tradeRepository.save(TradeFixtures.aTBill("TB-R-003"));
        Trade validated = TradeFixtures.aTBill("TB-R-004");
        validated.transitionTo(TradeStatus.VALIDATED);
        tradeRepository.saveAndFlush(validated);

        List<Trade> result = tradeRepository.findByStatus(TradeStatus.VALIDATED);

        assertThat(result).extracting(Trade::getTradeRef)
                .contains("TB-R-004")
                .doesNotContain(stayNew.getTradeRef());
    }

    @Test
    void returnsAuditHistoryInChronologicalOrder() {
        Trade trade = tradeRepository.saveAndFlush(TradeFixtures.aTBill("TB-R-005"));
        auditRepository.save(new TradeAudit(trade.getId(), null, TradeStatus.NEW, "alice", "created"));
        auditRepository.save(new TradeAudit(trade.getId(), TradeStatus.NEW, TradeStatus.VALIDATED, "bob", "ok"));
        auditRepository.flush();

        List<TradeAudit> history = auditRepository.findByTradeIdOrderByChangedAtAscIdAsc(trade.getId());

        assertThat(history).extracting(TradeAudit::getNewStatus)
                .containsExactly(TradeStatus.NEW, TradeStatus.VALIDATED);
        assertThat(history.get(0).getOldStatus()).isNull();
    }
}
