package top.egon.cola.tianshi.bodu.facade.plan;

import java.time.Instant;

public record AdminSchemeVO(
        Long id,
        long tenantId,
        String appCode,
        String nameZh,
        String nameEn,
        String schemeType,
        String primaryQuotaCode,
        String description,
        String status,
        int sortOrder,
        long planCount,
        long entitlementCount,
        Instant createdAt,
        Instant updatedAt
) {
}
