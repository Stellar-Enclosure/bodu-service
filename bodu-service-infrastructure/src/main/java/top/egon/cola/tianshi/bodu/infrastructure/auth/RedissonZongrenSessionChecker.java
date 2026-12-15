package top.egon.cola.tianshi.bodu.infrastructure.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RMap;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;

import java.time.Instant;
import java.util.Locale;

@Slf4j
@RequiredArgsConstructor
public class RedissonZongrenSessionChecker implements ZongrenSessionChecker {

    public static final String SESSION_KEY_PREFIX = "stellar:zr:sess:";

    private final RedissonClient redissonClient;
    private final ObjectMapper objectMapper;

    @Override
    public boolean isCustomerSessionActive(
            long tenantId,
            long customerId,
            String channel,
            String deviceId,
            String accessJti,
            Instant now
    ) {
        if (accessJti == null || accessJti.isBlank()
                || channel == null || channel.isBlank()
                || deviceId == null || deviceId.isBlank()) {
            return false;
        }
        String key = SESSION_KEY_PREFIX + tenantId + ":" + customerId;
        String chTrimmed = channel.trim();
        String didTrimmed = deviceId.trim();
        RMap<String, String> map = redissonClient.getMap(key, StringCodec.INSTANCE);

        String raw = map.get(chTrimmed + ":" + didTrimmed);
        if (raw == null || raw.isBlank()) {
            String lowerField = chTrimmed.toLowerCase(Locale.ROOT) + ":" + didTrimmed;
            if (!lowerField.equals(chTrimmed + ":" + didTrimmed)) {
                raw = map.get(lowerField);
            }
        }
        if (raw == null || raw.isBlank()) {
            String upperField = chTrimmed.toUpperCase(Locale.ROOT) + ":" + didTrimmed;
            if (!upperField.equals(chTrimmed + ":" + didTrimmed)) {
                raw = map.get(upperField);
            }
        }
        if (raw == null || raw.isBlank()) {
            return false;
        }
        String trimmedRaw = raw.trim();
        if (!trimmedRaw.startsWith("{")) {
            return accessJti.equals(trimmedRaw);
        }

        try {
            JsonNode node = objectMapper.readTree(trimmedRaw);
            if (node.path("revoked").asBoolean(false)) {
                return false;
            }
            String expText = firstNonBlank(node, "rtExp", "refreshExpiresAt", "expiresAt");
            if (expText != null) {
                try {
                    if (!Instant.parse(expText).isAfter(now)) {
                        return false;
                    }
                } catch (Exception ignored) {
                    // non-ISO timestamp format ignored if active JTI matches
                }
            }
            String activeJti = firstNonBlank(node, "accessJti", "atJti", "jti");
            if (accessJti.equals(activeJti)) {
                return true;
            }
            String prevJti = firstNonBlank(node, "prevAccessJti", "atJtiPrev");
            if (prevJti != null && accessJti.equals(prevJti)) {
                long graceEpoch = node.path("atPrevExpEpochSec").asLong(
                        node.path("prevAccessExpEpochSec").asLong(0L)
                );
                return graceEpoch == 0L || now.getEpochSecond() <= graceEpoch;
            }
            return false;
        } catch (Exception ex) {
            log.warn("Failed to parse Zongren Redis session payload for key={}: {}", key, ex.getMessage());
            return false;
        }
    }

    private static String firstNonBlank(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode child = node.get(field);
            if (child != null && !child.isNull()) {
                String text = child.asText("").trim();
                if (!text.isEmpty()) {
                    return text;
                }
            }
        }
        return null;
    }
}
