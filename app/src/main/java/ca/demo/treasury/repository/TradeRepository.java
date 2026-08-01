package ca.demo.treasury.repository;

import ca.demo.treasury.domain.Trade;
import ca.demo.treasury.domain.TradeStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Data access for trades. Spring Data generates the implementation at startup.
 * JpaRepository already provides save, findById, findAll, deleteById, etc.
 */
public interface TradeRepository extends JpaRepository<Trade, Long> {

    /** Looks up a trade by its business reference (unique). */
    Optional<Trade> findByTradeRef(String tradeRef);

    /** Lists all trades currently in the given status. */
    List<Trade> findByStatus(TradeStatus status);

    /** Cheap existence check, used to detect duplicate references before inserting. */
    boolean existsByTradeRef(String tradeRef);
}
