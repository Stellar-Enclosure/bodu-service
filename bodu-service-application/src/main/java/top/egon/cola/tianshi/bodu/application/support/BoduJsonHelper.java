package top.egon.cola.tianshi.bodu.application.support;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import top.egon.cola.tianshi.bodu.common.BoduBizException;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class BoduJsonHelper {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;

    public BoduJsonHelper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> parseFeatures(String featuresJson, int maxOnlineDevices) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (featuresJson != null && !featuresJson.isBlank()) {
            try {
                Map<String, Object> parsed = objectMapper.readValue(featuresJson, MAP_TYPE);
                if (parsed != null) {
                    result.putAll(parsed);
                }
            } catch (Exception ignored) {
                // Keep resilient default map if stored JSON is empty or malformed
            }
        }
        result.putIfAbsent("max_online_devices", maxOnlineDevices);
        return Collections.unmodifiableMap(result);
    }

    public String serializeFeatures(Map<String, Object> featuresMap, String rawFeaturesJson, int maxOnlineDevices) {
        Map<String, Object> merged = new LinkedHashMap<>();
        if (rawFeaturesJson != null && !rawFeaturesJson.isBlank()) {
            try {
                Map<String, Object> parsed = objectMapper.readValue(rawFeaturesJson, MAP_TYPE);
                if (parsed != null) {
                    merged.putAll(parsed);
                }
            } catch (Exception ex) {
                throw BoduBizException.badRequest(
                        "INVALID_FEATURES_JSON",
                        "权益配置 JSON 格式不合法",
                        "Invalid featuresJson format"
                );
            }
        }
        if (featuresMap != null && !featuresMap.isEmpty()) {
            merged.putAll(featuresMap);
        }
        merged.put("max_online_devices", maxOnlineDevices);
        try {
            return objectMapper.writeValueAsString(merged);
        } catch (Exception ex) {
            throw BoduBizException.badRequest(
                    "INVALID_FEATURES_JSON",
                    "权益配置 JSON 序列化失败",
                    "Failed to serialize features JSON"
            );
        }
    }

    public String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize JSON payload", ex);
        }
    }

    public <T> T readJson(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to deserialize JSON payload", ex);
        }
    }
}
