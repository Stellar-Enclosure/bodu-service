package top.egon.cola.tianshi.bodu.infrastructure.cache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import top.egon.cola.tianshi.bodu.domain.port.EntitlementCachePort;

import java.time.Duration;
import java.util.Optional;

@Slf4j
@RequiredArgsConstructor
public class RedissonEntitlementCacheAdapter implements EntitlementCachePort {

    public static final String KEY_PREFIX = "stellar:bd:ent:";

    private final RedissonClient redissonClient;

    public static String buildKey(long tenantId, long customerId) {
        return KEY_PREFIX + tenantId + ":" + customerId;
    }

    @Override
    public Optional<String> getSnapshotJson(long tenantId, long customerId) {
        String key = buildKey(tenantId, customerId);
        try {
            RBucket<String> bucket = redissonClient.getBucket(key, StringCodec.INSTANCE);
            String val = bucket.get();
            return (val == null || val.isBlank()) ? Optional.empty() : Optional.of(val);
        } catch (Exception ex) {
            log.warn("Failed to read entitlement snapshot from Redis key={}: {}", key, ex.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void putSnapshotJson(long tenantId, long customerId, String json, Duration ttl) {
        String key = buildKey(tenantId, customerId);
        try {
            RBucket<String> bucket = redissonClient.getBucket(key, StringCodec.INSTANCE);
            bucket.set(json, ttl);
        } catch (Exception ex) {
            log.warn("Failed to cache entitlement snapshot in Redis key={}: {}", key, ex.getMessage());
        }
    }

    @Override
    public void evictSnapshot(long tenantId, long customerId) {
        String key = buildKey(tenantId, customerId);
        try {
            redissonClient.getBucket(key, StringCodec.INSTANCE).delete();
        } catch (Exception ex) {
            log.warn("Failed to evict entitlement snapshot from Redis key={}: {}", key, ex.getMessage());
        }
    }
}
