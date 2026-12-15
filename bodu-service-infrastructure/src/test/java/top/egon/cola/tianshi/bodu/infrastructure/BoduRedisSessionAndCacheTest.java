package top.egon.cola.tianshi.bodu.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.redisson.api.RBucket;
import org.redisson.api.RMap;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import top.egon.cola.tianshi.bodu.common.BoduBizException;
import top.egon.cola.tianshi.bodu.infrastructure.auth.BoduZongrenAuthProperties;
import top.egon.cola.tianshi.bodu.infrastructure.auth.RedissonZongrenSessionChecker;
import top.egon.cola.tianshi.bodu.infrastructure.auth.ZongrenCustomerJwtVerifier;
import top.egon.cola.tianshi.bodu.infrastructure.cache.RedissonEntitlementCacheAdapter;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class BoduRedisSessionAndCacheTest {

    @Test
    @SuppressWarnings("unchecked")
    void verifiesZongrenRedisSessionAndRejectsRevokedOrKickedDevice() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();

        RedissonClient redisson = mock(RedissonClient.class);
        RMap<Object, Object> sessionMap = mock(RMap.class);
        when(redisson.getMap("stellar:zr:sess:1:200001", StringCodec.INSTANCE)).thenReturn(sessionMap);
        when(sessionMap.get("desktop:mac-m4")).thenReturn("{\"accessJti\":\"jti-active-1\"}");

        BoduZongrenAuthProperties props = new BoduZongrenAuthProperties();
        RedissonZongrenSessionChecker checker = new RedissonZongrenSessionChecker(redisson, new ObjectMapper());
        ZongrenCustomerJwtVerifier verifier = new ZongrenCustomerJwtVerifier(
                props,
                () -> Map.of("zr-key-1", (RSAPublicKey) kp.getPublic()),
                checker,
                Clock.systemUTC()
        );

        String activeJwt = signCustomerJwt((RSAPrivateKey) kp.getPrivate(), "zr-key-1", 1L, 200001L, "desktop", "mac-m4", "jti-active-1");
        var principal = verifier.verifyAccessToken(activeJwt);
        assertThat(principal.customerId()).isEqualTo(200001L);
        assertThat(principal.jti()).isEqualTo("jti-active-1");

        // Simulate device kicked from Redis Hash
        when(sessionMap.get("desktop:mac-m4")).thenReturn(null);
        assertThatThrownBy(() -> verifier.verifyAccessToken(activeJwt))
                .isInstanceOf(BoduBizException.class)
                .extracting("status", "errorCode")
                .containsExactly(401, "CUSTOMER_SESSION_REVOKED");
    }

    @Test
    @SuppressWarnings("unchecked")
    void cachesAndEvictsEntitlementSnapshotsUnderExactRedisKey() {
        RedissonClient redisson = mock(RedissonClient.class);
        RBucket<Object> bucket = mock(RBucket.class);
        when(redisson.getBucket("stellar:bd:ent:1:200001", StringCodec.INSTANCE)).thenReturn(bucket);
        when(bucket.get()).thenReturn("{\"activePlanCode\":\"PRO_MONTHLY\"}");

        RedissonEntitlementCacheAdapter adapter = new RedissonEntitlementCacheAdapter(redisson);
        Duration ttl = Duration.ofSeconds(300);

        adapter.putSnapshotJson(1L, 200001L, "{\"activePlanCode\":\"PRO_MONTHLY\"}", ttl);
        verify(bucket).set("{\"activePlanCode\":\"PRO_MONTHLY\"}", ttl);

        assertThat(adapter.getSnapshotJson(1L, 200001L)).contains("{\"activePlanCode\":\"PRO_MONTHLY\"}");

        adapter.evictSnapshot(1L, 200001L);
        verify(bucket).delete();
    }

    private static String signCustomerJwt(
            RSAPrivateKey privateKey,
            String kid,
            long tid,
            long cid,
            String ch,
            String did,
            String jti
    ) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer("https://zongren.stellar.internal")
                .audience(List.of("stellar-toc"))
                .subject(String.valueOf(cid))
                .jwtID(jti)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(900)))
                .claim("sub_type", "CUSTOMER")
                .claim("token_use", "access")
                .claim("tid", tid)
                .claim("cid", cid)
                .claim("email", "reader@stanford.edu")
                .claim("edu", true)
                .claim("app", "smart-reader")
                .claim("ch", ch)
                .claim("did", did)
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(kid).type(JOSEObjectType.JWT).build(),
                claims
        );
        jwt.sign(new RSASSASigner(privateKey));
        return jwt.serialize();
    }
}
