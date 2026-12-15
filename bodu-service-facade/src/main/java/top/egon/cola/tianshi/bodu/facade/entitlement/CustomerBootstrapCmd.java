package top.egon.cola.tianshi.bodu.facade.entitlement;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record CustomerBootstrapCmd(
        @NotNull @Min(1) Long tenantId,
        @NotNull @Min(1) Long customerId,
        String appCode,
        boolean eduVerified,
        String sourceRef
) {
}
