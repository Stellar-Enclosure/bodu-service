package top.egon.cola.tianshi.bodu.facade.plan;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record AdminPlanUpsertCmd(
        Long tenantId,
        String appCode,
        @NotBlank String planCode,
        @NotBlank String nameZh,
        @NotBlank String nameEn,
        String memberType,
        Integer tierLevel,
        @NotBlank String billingCycle,
        @Min(0) Integer priceCents,
        String currency,
        Boolean eduOnly,
        @Min(0) Long monthlyAiCredits,
        @Min(1) Integer maxOnlineDevices,
        Map<String, Object> features,
        String featuresJson,
        String description,
        String status,
        Integer sortOrder
) {
}
