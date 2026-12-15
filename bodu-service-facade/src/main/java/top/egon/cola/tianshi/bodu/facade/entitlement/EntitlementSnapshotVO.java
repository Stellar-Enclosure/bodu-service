package top.egon.cola.tianshi.bodu.facade.entitlement;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record EntitlementSnapshotVO(
        long tenantId,
        long customerId,
        String appCode,
        String activePlanCode,
        String activePlanName,
        int tierLevel,
        Instant expiresAt,
        int maxOnlineDevices,
        Map<String, Object> features,
        Map<String, QuotaBucketSnapshotVO> quotas
) {
}
