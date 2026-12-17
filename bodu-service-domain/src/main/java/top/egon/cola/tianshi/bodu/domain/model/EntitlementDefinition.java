package top.egon.cola.tianshi.bodu.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EntitlementDefinition {

    private Long id;
    private long tenantId;
    private String appCode;
    private String entitlementCode;
    private String nameZh;
    private String nameEn;
    private String category;
    private String valueType;
    private String unitZh;
    private String unitEn;
    private String defaultValue;
    private String status;
    private int sortOrder;
    private Instant createdAt;
    private Instant updatedAt;
}
