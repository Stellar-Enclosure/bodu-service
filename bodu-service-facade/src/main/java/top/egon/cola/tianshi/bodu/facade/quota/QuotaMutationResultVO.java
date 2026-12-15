package top.egon.cola.tianshi.bodu.facade.quota;

import java.time.Instant;

public record QuotaMutationResultVO(
        long tenantId,
        long customerId,
        String appCode,
        String quotaCode,
        String txType,
        long amount,
        long periodicDeducted,
        long permanentDeducted,
        long periodicDelta,
        long permanentDelta,
        long periodicBalance,
        long permanentBalance,
        long totalAvailable,
        Instant periodResetAt,
        String idempotencyKey,
        boolean idempotentReplay,
        Long ledgerId
) {
}
