package top.egon.cola.tianshi.bodu.facade.quota;

import java.time.Instant;

public record QuotaLedgerVO(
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
