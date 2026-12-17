package top.egon.cola.tianshi.bodu.facade.plan;

import jakarta.validation.constraints.NotBlank;

public record AdminSchemeUpsertCmd(
        Long tenantId,
        @NotBlank String appCode,
        @NotBlank String nameZh,
        @NotBlank String nameEn,
        String schemeType,
        String primaryQuotaCode,
        String description,
        String status,
        Integer sortOrder
) {
}
