package top.egon.cola.tianshi.bodu.facade.admin;

public record PlanDistributionItemVO(
        String planCode,
        String nameZh,
        String nameEn,
        int tierLevel,
        String billingCycle,
        int priceCents,
        long activeSubscriptions
) {
}
