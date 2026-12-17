package top.egon.cola.tianshi.bodu.facade.plan;

import jakarta.validation.constraints.NotBlank;

public record AdminEntitlementDefUpsertCmd(
        Long tenantId,
        @NotBlank String appCode,
        @NotBlank String entitlementCode,
        @NotBlank String nameZh,
        @NotBlank String nameEn,
        String category,
        String valueType,
        String unitZh,
        String unitEn,
        String defaultValue,
        String status,
        Integer sortOrder
) {
}
