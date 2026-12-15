package top.egon.cola.tianshi.bodu.infrastructure.cache;

import lombok.RequiredArgsConstructor;
import top.egon.cola.tianshi.bodu.domain.port.EntitlementCachePort;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@RequiredArgsConstructor
public class InMemoryEntitlementCacheAdapter implements EntitlementCachePort {

    private record CacheEntry(String json, Instant expiresAt) {
    }

    private final Clock clock;
    private final ConcurrentHashMap<String, CacheEntry> store = new ConcurrentHashMap<>();

    @Override
    public Optional<String> getSnapshotJson(long tenantId, long customerId) {
        String key = RedissonEntitlementCacheAdapter.buildKey(tenantId, customerId);
        CacheEntry entry = store.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (!entry.expiresAt().isAfter(clock.instant())) {
            store.remove(key, entry);
            return Optional.empty();
        }
        return Optional.of(entry.json());
    }

    @Override
    public void putSnapshotJson(long tenantId, long customerId, String json, Duration ttl) {
        String key = RedissonEntitlementCacheAdapter.buildKey(tenantId, customerId);
        store.put(key, new CacheEntry(json, clock.instant().plus(ttl)));
    }

    @Override
    public void evictSnapshot(long tenantId, long customerId) {
        String key = RedissonEntitlementCacheAdapter.buildKey(tenantId, customerId);
        store.remove(key);
    }
}
