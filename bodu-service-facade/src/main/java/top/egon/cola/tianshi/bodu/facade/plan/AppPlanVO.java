package top.egon.cola.tianshi.bodu.facade.plan;

import java.util.Map;

public record AppPlanVO(
        Long id,
        long tenantId,
        String appCode,
        String planCode,
        String name,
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
        String status,
        int sortOrder
) {
}
