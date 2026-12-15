package top.egon.cola.tianshi.bodu.application.plan;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import top.egon.cola.tianshi.bodu.application.support.BoduJsonHelper;
import top.egon.cola.tianshi.bodu.common.BoduBizException;
import top.egon.cola.tianshi.bodu.common.BoduConstants;
import top.egon.cola.tianshi.bodu.common.BoduI18n;
import top.egon.cola.tianshi.bodu.domain.model.MembershipPlan;
import top.egon.cola.tianshi.bodu.domain.port.MembershipPlanRepository;
import top.egon.cola.tianshi.bodu.facade.plan.AdminPlanUpsertCmd;
import top.egon.cola.tianshi.bodu.facade.plan.AdminPlanVO;
import top.egon.cola.tianshi.bodu.facade.plan.AppPlanVO;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BoduPlanApplicationService {

    private static final Set<String> ALLOWED_CYCLES = Set.of(
            BoduConstants.CYCLE_FOREVER,
            BoduConstants.CYCLE_MONTHLY,
            BoduConstants.CYCLE_YEARLY
    );

    private final MembershipPlanRepository planRepository;
    private final BoduJsonHelper jsonHelper;
    private final Clock clock;

    public List<AppPlanVO> listActivePlansForApp(long tenantId, String rawAppCode, String acceptLanguage) {
        String appCode = BoduConstants.normalizeAppCode(rawAppCode);
        List<MembershipPlan> plans = planRepository.findByTenantAndApp(tenantId, appCode, true);
        if (plans.isEmpty() && tenantId != BoduConstants.DEFAULT_TENANT_ID) {
            plans = planRepository.findByTenantAndApp(BoduConstants.DEFAULT_TENANT_ID, appCode, true);
        }
        return plans.stream()
                .map(plan -> toAppPlanVO(plan, acceptLanguage))
                .toList();
    }

    public List<AdminPlanVO> listAdminPlans(long tenantId, String rawAppCode) {
        String appFilter = (rawAppCode == null || rawAppCode.isBlank())
                ? null
                : rawAppCode.trim().toLowerCase(Locale.ROOT);
        List<MembershipPlan> plans = planRepository.findAllByTenant(tenantId, appFilter);
        if (plans.isEmpty() && tenantId != BoduConstants.DEFAULT_TENANT_ID) {
            plans = planRepository.findAllByTenant(BoduConstants.DEFAULT_TENANT_ID, appFilter);
        }
        return plans.stream().map(this::toAdminPlanVO).toList();
    }

    @Transactional
    public AdminPlanVO createPlan(long staffTenantId, AdminPlanUpsertCmd cmd) {
        long tenantId = (cmd.tenantId() != null && cmd.tenantId() > 0L) ? cmd.tenantId() : staffTenantId;
        String appCode = BoduConstants.normalizeAppCode(cmd.appCode());
        String planCode = normalizePlanCode(cmd.planCode());
        String billingCycle = normalizeBillingCycle(cmd.billingCycle());

        if (planRepository.findByCode(tenantId, appCode, planCode).isPresent()) {
            throw BoduBizException.conflict(
                    "PLAN_CODE_EXISTS",
                    "会员套餐编码已存在: " + planCode,
                    "Membership plan code already exists: " + planCode
            );
        }

        int maxDevices = cmd.maxOnlineDevices() != null ? cmd.maxOnlineDevices() : BoduConstants.DEFAULT_FREE_MAX_DEVICES;
        String featuresJson = jsonHelper.serializeFeatures(cmd.features(), cmd.featuresJson(), maxDevices);
        Instant now = clock.instant();

        MembershipPlan plan = MembershipPlan.builder()
                .tenantId(tenantId)
                .appCode(appCode)
                .planCode(planCode)
                .nameZh(cmd.nameZh().trim())
                .nameEn(cmd.nameEn().trim())
                .tierLevel(cmd.tierLevel() != null ? cmd.tierLevel() : 0)
                .billingCycle(billingCycle)
                .priceCents(cmd.priceCents() != null ? cmd.priceCents() : 0)
                .currency(cmd.currency() != null && !cmd.currency().isBlank() ? cmd.currency().trim().toUpperCase(Locale.ROOT) : "CNY")
                .eduOnly(Boolean.TRUE.equals(cmd.eduOnly()))
                .monthlyAiCredits(cmd.monthlyAiCredits() != null ? cmd.monthlyAiCredits() : BoduConstants.DEFAULT_FREE_CREDITS)
                .maxOnlineDevices(maxDevices)
                .featuresJson(featuresJson)
                .status(normalizeStatus(cmd.status()))
                .sortOrder(cmd.sortOrder() != null ? cmd.sortOrder() : 10)
                .createdAt(now)
                .updatedAt(now)
                .build();

        return toAdminPlanVO(planRepository.insert(plan));
    }

    @Transactional
    public AdminPlanVO updatePlan(long staffTenantId, long id, AdminPlanUpsertCmd cmd) {
        MembershipPlan existing = planRepository.findById(id)
                .orElseThrow(() -> BoduBizException.notFound(
                        "PLAN_NOT_FOUND",
                        "未找到对应的会员套餐: " + id,
                        "Membership plan not found: " + id
                ));
        if (existing.getTenantId() != staffTenantId && staffTenantId != BoduConstants.DEFAULT_TENANT_ID) {
            throw BoduBizException.forbidden("TENANT_MISMATCH", "无权修改其他租户的会员套餐", "Cannot modify plan of another tenant");
        }

        String billingCycle = normalizeBillingCycle(cmd.billingCycle());
        int maxDevices = cmd.maxOnlineDevices() != null ? cmd.maxOnlineDevices() : existing.getMaxOnlineDevices();
        String featuresJson = (cmd.features() != null || (cmd.featuresJson() != null && !cmd.featuresJson().isBlank()))
                ? jsonHelper.serializeFeatures(cmd.features(), cmd.featuresJson(), maxDevices)
                : jsonHelper.serializeFeatures(null, existing.getFeaturesJson(), maxDevices);

        existing.setNameZh(cmd.nameZh().trim());
        existing.setNameEn(cmd.nameEn().trim());
        if (cmd.tierLevel() != null) {
            existing.setTierLevel(cmd.tierLevel());
        }
        existing.setBillingCycle(billingCycle);
        if (cmd.priceCents() != null) {
            existing.setPriceCents(cmd.priceCents());
        }
        if (cmd.currency() != null && !cmd.currency().isBlank()) {
            existing.setCurrency(cmd.currency().trim().toUpperCase(Locale.ROOT));
        }
        if (cmd.eduOnly() != null) {
            existing.setEduOnly(cmd.eduOnly());
        }
        if (cmd.monthlyAiCredits() != null) {
            existing.setMonthlyAiCredits(cmd.monthlyAiCredits());
        }
        existing.setMaxOnlineDevices(maxDevices);
        existing.setFeaturesJson(featuresJson);
        if (cmd.status() != null && !cmd.status().isBlank()) {
            existing.setStatus(normalizeStatus(cmd.status()));
        }
        if (cmd.sortOrder() != null) {
            existing.setSortOrder(cmd.sortOrder());
        }
        existing.setUpdatedAt(clock.instant());

        return toAdminPlanVO(planRepository.update(existing));
    }

    private AppPlanVO toAppPlanVO(MembershipPlan plan, String acceptLanguage) {
        return new AppPlanVO(
                plan.getId(),
                plan.getTenantId(),
                plan.getAppCode(),
                plan.getPlanCode(),
                BoduI18n.choose(acceptLanguage, plan.getNameZh(), plan.getNameEn()),
                plan.getNameZh(),
                plan.getNameEn(),
                plan.getTierLevel(),
                plan.getBillingCycle(),
                plan.getPriceCents(),
                plan.getCurrency(),
                plan.isEduOnly(),
                plan.getMonthlyAiCredits(),
                plan.getMaxOnlineDevices(),
                jsonHelper.parseFeatures(plan.getFeaturesJson(), plan.getMaxOnlineDevices()),
                plan.getStatus(),
                plan.getSortOrder()
        );
    }

    private AdminPlanVO toAdminPlanVO(MembershipPlan plan) {
        return new AdminPlanVO(
                plan.getId(),
                plan.getTenantId(),
                plan.getAppCode(),
                plan.getPlanCode(),
                plan.getNameZh(),
                plan.getNameEn(),
                plan.getTierLevel(),
                plan.getBillingCycle(),
                plan.getPriceCents(),
                plan.getCurrency(),
                plan.isEduOnly(),
                plan.getMonthlyAiCredits(),
                plan.getMaxOnlineDevices(),
                jsonHelper.parseFeatures(plan.getFeaturesJson(), plan.getMaxOnlineDevices()),
                plan.getFeaturesJson(),
                plan.getStatus(),
                plan.getSortOrder(),
                plan.getCreatedAt(),
                plan.getUpdatedAt()
        );
    }

    private static String normalizePlanCode(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BoduBizException.badRequest("INVALID_PLAN_CODE", "套餐编码不能为空", "Plan code is required");
        }
        return raw.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeBillingCycle(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BoduBizException.badRequest("INVALID_BILLING_CYCLE", "计费周期不能为空", "Billing cycle is required");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_CYCLES.contains(normalized)) {
            throw BoduBizException.badRequest(
                    "INVALID_BILLING_CYCLE",
                    "计费周期仅支持 FOREVER / MONTHLY / YEARLY",
                    "Billing cycle must be FOREVER, MONTHLY, or YEARLY"
            );
        }
        return normalized;
    }

    private static String normalizeStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return BoduConstants.STATUS_ACTIVE;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (!BoduConstants.STATUS_ACTIVE.equals(normalized) && !BoduConstants.STATUS_INACTIVE.equals(normalized)) {
            throw BoduBizException.badRequest(
                    "INVALID_STATUS",
                    "状态仅支持 ACTIVE / INACTIVE",
                    "Status must be ACTIVE or INACTIVE"
            );
        }
        return normalized;
    }
}
