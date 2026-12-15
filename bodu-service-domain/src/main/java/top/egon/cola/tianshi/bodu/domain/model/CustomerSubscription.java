package top.egon.cola.tianshi.bodu.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import top.egon.cola.tianshi.bodu.common.BoduConstants;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerSubscription {

    private Long id;
    private long tenantId;
    private long customerId;
    private String appCode;
    private String planCode;
    private String status;
    private String sourceType;
    private String idempotencyKey;
    private Instant startedAt;
    private Instant expiresAt;
    private String note;
    private Instant createdAt;
    private Instant updatedAt;

    public boolean isActiveAt(Instant now) {
        if (!BoduConstants.STATUS_ACTIVE.equalsIgnoreCase(status)) {
            return false;
        }
        return expiresAt == null || expiresAt.isAfter(now);
    }
}
