package top.egon.cola.tianshi.bodu.facade.admin;

import java.util.List;

public record AdminOverviewVO(
        long activePaidSubscriptions,
        long scholarSubscriptions,
        long totalSchemes,
        long totalPlans,
        long activePlans,
        long totalWallets,
        long totalCreditsGranted,
        long totalCreditsConsumed,
        List<PlanDistributionItemVO> planDistribution
) {
}
