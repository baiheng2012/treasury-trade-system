package ca.demo.treasury.web;

import ca.demo.treasury.domain.TradeAudit;
import ca.demo.treasury.domain.TradeStatus;
import java.time.LocalDateTime;

/** JSON view of one audit trail entry. */
public record AuditResponse(
        TradeStatus oldStatus,
        TradeStatus newStatus,
        String changedBy,
        LocalDateTime changedAt,
        String comment) {

    /** Maps an audit entity to its response representation. */
    public static AuditResponse from(TradeAudit audit) {
        return new AuditResponse(audit.getOldStatus(), audit.getNewStatus(),
                audit.getChangedBy(), audit.getChangedAt(), audit.getCommentText());
    }
}
