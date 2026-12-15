package top.egon.cola.tianshi.bodu.facade.subscription;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SubscriptionGrantCmd(
        Long tenantId,
        @NotNull @Min(1) Long customerId,
        String appCode,
        @NotBlank String planCode,
        @NotNull @Min(1) Integer durationDays,
        String sourceType,
        String idempotencyKey,
        String note
) {
}
