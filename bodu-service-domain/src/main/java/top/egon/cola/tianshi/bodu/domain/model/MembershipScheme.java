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
public class MembershipScheme {

    private Long id;
    private long tenantId;
    private String appCode;
    private String nameZh;
    private String nameEn;
    private String schemeType;
    private String primaryQuotaCode;
    private String description;
    private String status;
    private int sortOrder;
    private Instant createdAt;
    private Instant updatedAt;
}
