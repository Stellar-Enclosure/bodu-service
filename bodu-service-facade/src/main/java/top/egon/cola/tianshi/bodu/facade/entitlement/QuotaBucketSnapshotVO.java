package top.egon.cola.tianshi.bodu.facade.entitlement;

import java.time.Instant;

public record QuotaBucketSnapshotVO(
        long periodicBalance,
        long permanentBalance,
        long totalAvailable,
        Instant periodResetAt
) {
}
