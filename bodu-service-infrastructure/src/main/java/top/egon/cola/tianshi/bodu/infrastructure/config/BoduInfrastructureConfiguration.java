package top.egon.cola.tianshi.bodu.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.ClusterServersConfig;
import org.redisson.config.Config;
import org.redisson.config.SingleServerConfig;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthAutoConfiguration;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.tianshi.bodu.domain.port.EntitlementCachePort;
import top.egon.cola.tianshi.bodu.infrastructure.auth.BoduZongrenAuthProperties;
import top.egon.cola.tianshi.bodu.infrastructure.auth.RedissonZongrenSessionChecker;
import top.egon.cola.tianshi.bodu.infrastructure.auth.ZongrenCustomerJwtVerifier;
import top.egon.cola.tianshi.bodu.infrastructure.auth.ZongrenJwksKeySource;
import top.egon.cola.tianshi.bodu.infrastructure.auth.ZongrenSessionChecker;
import top.egon.cola.tianshi.bodu.infrastructure.cache.InMemoryEntitlementCacheAdapter;
import top.egon.cola.tianshi.bodu.infrastructure.cache.RedissonEntitlementCacheAdapter;

import javax.net.ssl.TrustManagerFactory;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.time.Clock;

@Slf4j
@AutoConfiguration(after = TianquanAuthAutoConfiguration.class)
@EnableConfigurationProperties(BoduZongrenAuthProperties.class)
public class BoduInfrastructureConfiguration {

    @Bean
    @ConditionalOnMissingBean(Clock.class)
    public Clock boduClock() {
        return Clock.systemUTC();
    }

    @Bean(name = "boduRedissonClient", destroyMethod = "shutdown")
    @ConditionalOnProperty(prefix = "tianquan.auth.redis", name = "enabled", havingValue = "true")
    @ConditionalOnMissingBean(RedissonClient.class)
    public RedissonClient boduRedissonClient(TianquanAuthProperties properties) {
        return createRedissonClient(properties.getRedis());
    }

    @Bean("zongrenJwksKeySource")
    @ConditionalOnMissingBean(ZongrenJwksKeySource.class)
    public ZongrenJwksKeySource zongrenJwksKeySource(
            BoduZongrenAuthProperties zongrenProps,
            TianquanAuthProperties tianquanProps
    ) {
        String trustCert = (zongrenProps.getTrustCertPath() != null && !zongrenProps.getTrustCertPath().isBlank())
                ? zongrenProps.getTrustCertPath()
                : tianquanProps.getTrustCertPath();
        TianquanJwtVerifier.JwksKeySource delegate =
                TianquanJwtVerifier.createHttpJwksSource(zongrenProps.getJwksUri(), trustCert);
        return delegate::loadKeys;
    }

    @Bean
    @ConditionalOnMissingBean(ZongrenSessionChecker.class)
    public ZongrenSessionChecker zongrenSessionChecker(
            TianquanAuthProperties tianquanProps,
            ObjectProvider<RedissonClient> redissonProvider,
            ObjectProvider<ObjectMapper> objectMapperProvider
    ) {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (tianquanProps.getRedis().isEnabled() && redisson != null) {
            ObjectMapper mapper = objectMapperProvider.getIfUnique(
                    () -> objectMapperProvider.orderedStream().findFirst().orElseGet(ObjectMapper::new)
            );
            return new RedissonZongrenSessionChecker(redisson, mapper);
        }
        return (tenantId, customerId, channel, deviceId, accessJti, now) -> true;
    }

    @Bean
    @ConditionalOnMissingBean(ZongrenCustomerJwtVerifier.class)
    public ZongrenCustomerJwtVerifier zongrenCustomerJwtVerifier(
            BoduZongrenAuthProperties zongrenProps,
            ZongrenJwksKeySource keySource,
            ZongrenSessionChecker sessionChecker,
            Clock clock
    ) {
        return new ZongrenCustomerJwtVerifier(zongrenProps, keySource, sessionChecker, clock);
    }

    @Bean
    @ConditionalOnMissingBean(EntitlementCachePort.class)
    public EntitlementCachePort entitlementCachePort(
            TianquanAuthProperties tianquanProps,
            ObjectProvider<RedissonClient> redissonProvider,
            Clock clock
    ) {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (tianquanProps.getRedis().isEnabled() && redisson != null) {
            return new RedissonEntitlementCacheAdapter(redisson);
        }
        return new InMemoryEntitlementCacheAdapter(clock);
    }

    private static RedissonClient createRedissonClient(TianquanAuthProperties.RedisProperties redis) {
        Config config = new Config();
        String scheme = redis.isSsl() ? "rediss://" : "redis://";
        String address = scheme + redis.getHost().trim() + ":" + redis.getPort();
        TrustManagerFactory tmf = redis.isSsl() ? loadTrustManagerFactory(redis.getTrustCertPath()) : null;

        if (redis.isCluster()) {
            ClusterServersConfig cluster = config.useClusterServers()
                    .addNodeAddress(address)
                    .setScanInterval(5000)
                    .setMasterConnectionPoolSize(Math.max(2, redis.getPoolSize()))
                    .setMasterConnectionMinimumIdleSize(Math.max(1, redis.getMinIdleSize()))
                    .setSlaveConnectionPoolSize(Math.max(2, redis.getPoolSize()))
                    .setSlaveConnectionMinimumIdleSize(Math.max(1, redis.getMinIdleSize()))
                    .setConnectTimeout(5000)
                    .setTimeout(3000);
            if (redis.getUsername() != null && !redis.getUsername().isBlank()) {
                cluster.setUsername(redis.getUsername().trim());
            }
            if (redis.getPassword() != null && !redis.getPassword().isBlank()) {
                cluster.setPassword(redis.getPassword());
            }
            if (tmf != null) {
                config.setSslTrustManagerFactory(tmf);
            }
        } else {
            SingleServerConfig single = config.useSingleServer()
                    .setAddress(address)
                    .setConnectionPoolSize(Math.max(2, redis.getPoolSize()))
                    .setConnectionMinimumIdleSize(Math.max(1, redis.getMinIdleSize()))
                    .setConnectTimeout(5000)
                    .setTimeout(3000);
            if (redis.getUsername() != null && !redis.getUsername().isBlank()) {
                single.setUsername(redis.getUsername().trim());
            }
            if (redis.getPassword() != null && !redis.getPassword().isBlank()) {
                single.setPassword(redis.getPassword());
            }
            if (tmf != null) {
                config.setSslTrustManagerFactory(tmf);
            }
        }
        return Redisson.create(config);
    }

    private static TrustManagerFactory loadTrustManagerFactory(String certPath) {
        if (certPath == null || certPath.isBlank()) {
            return null;
        }
        Path p = Path.of(certPath.trim());
        if (!Files.isReadable(p)) {
            return null;
        }
        try {
            byte[] pem = Files.readAllBytes(p);
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
            ks.load(null, null);
            int idx = 0;
            for (Certificate cert : cf.generateCertificates(new ByteArrayInputStream(pem))) {
                ks.setCertificateEntry("bodu-redis-ca-" + (++idx), cert);
            }
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(ks);
            return tmf;
        } catch (Exception ex) {
            log.warn("Could not initialize custom Redis TLS TrustManagerFactory from {}: {}", certPath, ex.getMessage());
            return null;
        }
    }
}
