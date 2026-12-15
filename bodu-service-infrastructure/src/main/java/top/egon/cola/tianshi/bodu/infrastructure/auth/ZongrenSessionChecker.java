package top.egon.cola.tianshi.bodu.infrastructure.auth;

import java.time.Instant;

public interface ZongrenSessionChecker {

    boolean isCustomerSessionActive(
            long tenantId,
            long customerId,
            String channel,
            String deviceId,
            String accessJti,
            Instant now
    );
}
