package ca.demo.treasury.repository;

import ca.demo.treasury.domain.TradeAudit;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for the append-only audit trail. */
public interface TradeAuditRepository extends JpaRepository<TradeAudit, Long> {

    /** Full history of one trade, oldest first. The id breaks ties between equal timestamps. */
    List<TradeAudit> findByTradeIdOrderByChangedAtAscIdAsc(Long tradeId);
}
