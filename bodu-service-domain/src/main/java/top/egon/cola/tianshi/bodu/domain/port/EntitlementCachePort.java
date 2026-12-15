package top.egon.cola.tianshi.bodu.domain.port;

import java.time.Duration;
import java.util.Optional;

public interface EntitlementCachePort {

    Optional<String> getSnapshotJson(long tenantId, long customerId);

    void putSnapshotJson(long tenantId, long customerId, String json, Duration ttl);

    void evictSnapshot(long tenantId, long customerId);
}
