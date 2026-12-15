package top.egon.cola.tianshi.bodu.domain.model;

import java.time.Instant;

public record QuotaLedgerEntry(
        Long id,
        long tenantId,
        long customerId,
        String appCode,
        String quotaCode,
        String txType,
        long periodicDelta,
        long permanentDelta,
        long periodicAfter,
        long permanentAfter,
        String sourceType,
        String idempotencyKey,
        String note,
        Instant createdAt
) {
}
