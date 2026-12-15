package top.egon.cola.tianshi.bodu.facade.quota;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record InternalQuotaConsumeCmd(
        @NotNull @Min(1) Long tenantId,
        @NotNull @Min(1) Long customerId,
        String appCode,
        String quotaCode,
        @NotNull @Min(1) Long amount,
        String sourceType,
        @NotBlank String idempotencyKey,
        String reason,
        String note
) {
}
