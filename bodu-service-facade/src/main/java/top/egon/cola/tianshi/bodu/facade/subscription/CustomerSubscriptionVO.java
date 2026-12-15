package top.egon.cola.tianshi.bodu.facade.subscription;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record CustomerSubscriptionVO(
        Long id,
        long tenantId,
        long customerId,
        String appCode,
        String planCode,
        String planNameZh,
        String planNameEn,
        String status,
        String sourceType,
        String idempotencyKey,
        Instant startedAt,
        Instant expiresAt,
        String note,
        Instant createdAt,
        Instant updatedAt
) {
}
