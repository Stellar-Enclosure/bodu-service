package top.egon.cola.tianshi.bodu.facade.quota;

import java.time.Instant;

public record QuotaWalletVO(
        Long id,
        long tenantId,
        long customerId,
        String appCode,
        String quotaCode,
        long periodicBalance,
        long periodicGrantAmount,
        Instant periodResetAt,
        long permanentBalance,
        long totalAvailable,
        long totalConsumed,
        Instant updatedAt
) {
}
