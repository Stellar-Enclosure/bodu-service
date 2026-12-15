package top.egon.cola.tianshi.bodu.facade.quota;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AppQuotaConsumeCmd(
        String appCode,
        String quotaCode,
        @NotNull @Min(1) Long amount,
        @NotBlank String idempotencyKey,
        String reason
) {
}
