package top.egon.cola.tianshi.bodu.application.entitlement;

import top.egon.cola.tianshi.bodu.common.BoduI18n;
import top.egon.cola.tianshi.bodu.facade.entitlement.EntitlementSnapshotVO;
import top.egon.cola.tianshi.bodu.facade.entitlement.QuotaBucketSnapshotVO;

import java.time.Instant;
import java.util.Map;

public record CachedEntitlementPayload(
        long tenantId,
        long customerId,
        String appCode,
        String activePlanCode,
        String planNameZh,
        String planNameEn,
        int tierLevel,
        Instant expiresAt,
        int maxOnlineDevices,
        Map<String, Object> features,
        Map<String, QuotaBucketSnapshotVO> quotas
) {
    public boolean isValidFor(String requestedAppCode, Instant now) {
        if (appCode == null || !appCode.equals(requestedAppCode)) {
            return false;
        }
        if (expiresAt != null && !expiresAt.isAfter(now)) {
            return false;
        }
        if (quotas == null || quotas.isEmpty()) {
            return false;
        }
        for (QuotaBucketSnapshotVO bucket : quotas.values()) {
            if (bucket.periodResetAt() == null || !now.isBefore(bucket.periodResetAt())) {
                return false;
            }
        }
        return true;
    }

    public EntitlementSnapshotVO toSnapshotVO(String acceptLanguage) {
        return new EntitlementSnapshotVO(
                tenantId,
                customerId,
                appCode,
                activePlanCode,
                BoduI18n.choose(acceptLanguage, planNameZh, planNameEn),
                tierLevel,
                expiresAt,
                maxOnlineDevices,
                features,
                quotas
        );
    }
}
