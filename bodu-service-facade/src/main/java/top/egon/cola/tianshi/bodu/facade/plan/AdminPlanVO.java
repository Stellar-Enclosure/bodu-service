package top.egon.cola.tianshi.bodu.facade.plan;

import java.time.Instant;
import java.util.Map;

public record AdminPlanVO(
        Long id,
        long tenantId,
        String appCode,
        String planCode,
        String nameZh,
        String nameEn,
        String memberType,
        int tierLevel,
        String billingCycle,
        int priceCents,
        String currency,
        boolean eduOnly,
        long monthlyAiCredits,
        int maxOnlineDevices,
        Map<String, Object> features,
        String featuresJson,
        String description,
        String status,
        int sortOrder,
        Instant createdAt,
        Instant updatedAt
) {
}
