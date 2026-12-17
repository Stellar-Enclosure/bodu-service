package top.egon.cola.tianshi.bodu.facade.admin;

public record PlanDistributionItemVO(
        String appCode,
        String planCode,
        String nameZh,
        String nameEn,
        String memberType,
        int tierLevel,
        String billingCycle,
        int priceCents,
        String currency,
        String status,
        long activeSubscriptions
) {
}
