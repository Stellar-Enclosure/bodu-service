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
public class MembershipPlan {

    private Long id;
    private long tenantId;
    private String appCode;
    private String planCode;
    private String nameZh;
    private String nameEn;
    private String memberType;
    private int tierLevel;
    private String billingCycle;
    private int priceCents;
    private String currency;
    private boolean eduOnly;
    private long monthlyAiCredits;
    private int maxOnlineDevices;
    private String featuresJson;
    private String description;
    private String status;
    private int sortOrder;
    private Instant createdAt;
    private Instant updatedAt;
}
