package ca.demo.treasury.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Immutable record of one status change. Rows are only ever inserted, never updated or deleted.
 * The trade is referenced by id rather than by an object relationship to keep the model simple.
 */
@Entity
@Table(name = "trade_audit")
public class TradeAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "trade_id", nullable = false, updatable = false)
    private Long tradeId;

    /** Null for the creation record, when there is no previous status. */
    @Enumerated(EnumType.STRING)
    @Column(name = "old_status", updatable = false)
    private TradeStatus oldStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, updatable = false)
    private TradeStatus newStatus;

    @Column(name = "changed_by", nullable = false, updatable = false, length = 50)
    private String changedBy;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private LocalDateTime changedAt;

    @Column(name = "comment_text", updatable = false, length = 400)
    private String commentText;

    protected TradeAudit() {
    }

    public TradeAudit(Long tradeId, TradeStatus oldStatus, TradeStatus newStatus,
                      String changedBy, String commentText) {
        this.tradeId = Objects.requireNonNull(tradeId, "tradeId");
        this.oldStatus = oldStatus;
        this.newStatus = Objects.requireNonNull(newStatus, "newStatus");
        this.changedBy = Objects.requireNonNull(changedBy, "changedBy");
        this.commentText = commentText;
        this.changedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTradeId() { return tradeId; }
    public TradeStatus getOldStatus() { return oldStatus; }
    public TradeStatus getNewStatus() { return newStatus; }
    public String getChangedBy() { return changedBy; }
    public LocalDateTime getChangedAt() { return changedAt; }
    public String getCommentText() { return commentText; }
}
