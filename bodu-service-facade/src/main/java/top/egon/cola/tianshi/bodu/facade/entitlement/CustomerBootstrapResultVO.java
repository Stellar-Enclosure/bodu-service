package top.egon.cola.tianshi.bodu.facade.entitlement;

import java.time.Instant;

public record CustomerBootstrapResultVO(
        String planCode,
        int maxOnlineDevices,
        long periodicBalance,
        long permanentBalance,
        long totalAvailable,
        Instant periodResetAt
) {
}
