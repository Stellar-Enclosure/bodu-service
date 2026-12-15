package top.egon.cola.tianshi.bodu.facade.quota;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record QuotaCreditCmd(
        Long tenantId,
        @NotNull @Min(1) Long customerId,
        String appCode,
        String quotaCode,
        @NotNull @Min(1) Long amount,
        String bucket,
        String sourceType,
        String idempotencyKey,
        String note
) {
}
