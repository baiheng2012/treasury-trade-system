package ca.demo.treasury.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * A money-market trade (T-Bill or Repo) and its lifecycle status.
 *
 * <p>The status can only be changed through {@link #transitionTo(TradeStatus)},
 * which enforces the state machine. Constructor arguments are validated so an
 * invalid Trade can never exist in memory, let alone in the database.
 */
@Entity
@Table(name = "trade")
public class Trade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY) // value comes from the Oracle identity column
    private Long id;

    @Column(name = "trade_ref", nullable = false, updatable = false, length = 30)
    private String tradeRef;

    // EnumType.STRING stores the name ("T_BILL"); the default ORDINAL would store 0/1 and
    // silently break if someone reorders the enum constants.
    @Enumerated(EnumType.STRING)
    @Column(name = "trade_type", nullable = false, updatable = false)
    private TradeType tradeType;

    @Column(nullable = false, updatable = false)
    private String counterparty;

    @Column(nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(nullable = false, updatable = false)
    private BigDecimal notional;

    @Column(name = "rate_pct", nullable = false, updatable = false)
    private BigDecimal ratePct;

    @Column(name = "trade_date", nullable = false, updatable = false)
    private LocalDate tradeDate;

    @Column(name = "settlement_date", nullable = false, updatable = false)
    private LocalDate settlementDate;

    @Column(name = "maturity_date", nullable = false, updatable = false)
    private LocalDate maturityDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TradeStatus status;

    // Optimistic locking: Hibernate adds "WHERE version = ?" to UPDATEs and increments it.
    // If two users change the same trade concurrently, the second one fails instead of overwriting.
    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** Required by JPA, which instantiates entities via reflection. Not for application code. */
    protected Trade() {
    }

    public Trade(String tradeRef, TradeType tradeType, String counterparty, String currency,
                 BigDecimal notional, BigDecimal ratePct,
                 LocalDate tradeDate, LocalDate settlementDate, LocalDate maturityDate) {
        this.tradeRef = Objects.requireNonNull(tradeRef, "tradeRef");
        this.tradeType = Objects.requireNonNull(tradeType, "tradeType");
        this.counterparty = Objects.requireNonNull(counterparty, "counterparty");
        this.currency = Objects.requireNonNull(currency, "currency");
        this.notional = Objects.requireNonNull(notional, "notional");
        this.ratePct = Objects.requireNonNull(ratePct, "ratePct");
        this.tradeDate = Objects.requireNonNull(tradeDate, "tradeDate");
        this.settlementDate = Objects.requireNonNull(settlementDate, "settlementDate");
        this.maturityDate = Objects.requireNonNull(maturityDate, "maturityDate");

        // The rate is deliberately not range-checked: negative rates have occurred in real markets.
        if (notional.signum() <= 0) {
            throw new IllegalArgumentException("notional must be positive");
        }
        if (settlementDate.isBefore(tradeDate)) {
            throw new IllegalArgumentException("settlement date must not be before trade date");
        }
        if (!maturityDate.isAfter(settlementDate)) {
            throw new IllegalArgumentException("maturity date must be after settlement date");
        }
        this.status = TradeStatus.NEW;
    }

    /**
     * Moves the trade to the target status.
     *
     * @throws InvalidStateTransitionException if the state machine does not allow it
     */
    public void transitionTo(TradeStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new InvalidStateTransitionException(status, target);
        }
        this.status = target;
    }

    // JPA callbacks: the columns are NOT NULL and Hibernate inserts explicit NULLs
    // (the database DEFAULT would not apply), so timestamps are filled in here.
    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    // Getters only: there are intentionally no setters, which protects the invariants.
    public Long getId() { return id; }
    public String getTradeRef() { return tradeRef; }
    public TradeType getTradeType() { return tradeType; }
    public String getCounterparty() { return counterparty; }
    public String getCurrency() { return currency; }
    public BigDecimal getNotional() { return notional; }
    public BigDecimal getRatePct() { return ratePct; }
    public LocalDate getTradeDate() { return tradeDate; }
    public LocalDate getSettlementDate() { return settlementDate; }
    public LocalDate getMaturityDate() { return maturityDate; }
    public TradeStatus getStatus() { return status; }
    public Long getVersion() { return version; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
