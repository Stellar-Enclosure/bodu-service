package top.egon.cola.tianshi.bodu.facade.plan;

import java.time.Instant;

public record AdminEntitlementDefVO(
        Long id,
        long tenantId,
        String appCode,
        String entitlementCode,
        String nameZh,
        String nameEn,
        String category,
        String valueType,
        String unitZh,
        String unitEn,
        String defaultValue,
        String status,
        int sortOrder,
        Instant createdAt,
        Instant updatedAt
) {
}
