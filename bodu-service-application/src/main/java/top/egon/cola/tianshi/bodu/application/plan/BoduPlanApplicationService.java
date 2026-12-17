package top.egon.cola.tianshi.bodu.application.plan;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import top.egon.cola.tianshi.bodu.application.support.BoduJsonHelper;
import top.egon.cola.tianshi.bodu.common.BoduBizException;
import top.egon.cola.tianshi.bodu.common.BoduConstants;
import top.egon.cola.tianshi.bodu.common.BoduI18n;
import top.egon.cola.tianshi.bodu.domain.model.EntitlementDefinition;
import top.egon.cola.tianshi.bodu.domain.model.MembershipPlan;
import top.egon.cola.tianshi.bodu.domain.model.MembershipScheme;
import top.egon.cola.tianshi.bodu.domain.port.EntitlementDefinitionRepository;
import top.egon.cola.tianshi.bodu.domain.port.MembershipPlanRepository;
import top.egon.cola.tianshi.bodu.domain.port.MembershipSchemeRepository;
import top.egon.cola.tianshi.bodu.facade.plan.AdminEntitlementDefUpsertCmd;
import top.egon.cola.tianshi.bodu.facade.plan.AdminEntitlementDefVO;
import top.egon.cola.tianshi.bodu.facade.plan.AdminPlanMatrixUpdateCmd;
import top.egon.cola.tianshi.bodu.facade.plan.AdminPlanUpsertCmd;
import top.egon.cola.tianshi.bodu.facade.plan.AdminPlanVO;
import top.egon.cola.tianshi.bodu.facade.plan.AdminSchemeUpsertCmd;
import top.egon.cola.tianshi.bodu.facade.plan.AdminSchemeVO;
import top.egon.cola.tianshi.bodu.facade.plan.AppPlanVO;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BoduPlanApplicationService {

    private static final Set<String> ALLOWED_CYCLES = Set.of(
            BoduConstants.CYCLE_FOREVER,
            BoduConstants.CYCLE_MONTHLY,
            BoduConstants.CYCLE_QUARTERLY,
            BoduConstants.CYCLE_YEARLY,
            BoduConstants.CYCLE_ONE_TIME
    );

    private static final Set<String> ALLOWED_MEMBER_TYPES = Set.of(
            BoduConstants.MEMBER_INDIVIDUAL,
            BoduConstants.MEMBER_ACADEMIC,
            BoduConstants.MEMBER_TEAM,
            BoduConstants.MEMBER_ENTERPRISE,
            BoduConstants.MEMBER_VIP
    );

    private static final Set<String> ALLOWED_SCHEME_TYPES = Set.of(
            BoduConstants.SCHEME_PRODUCT_SUBSCRIPTION,
            BoduConstants.SCHEME_API_METERING,
            BoduConstants.SCHEME_TEAM_SEAT,
            BoduConstants.SCHEME_VIP_CLUB
    );

    private static final Set<String> ALLOWED_ENT_CATEGORIES = Set.of(
            BoduConstants.ENT_CAT_QUOTA,
            BoduConstants.ENT_CAT_LIMIT,
            BoduConstants.ENT_CAT_FEATURE,
            BoduConstants.ENT_CAT_SERVICE
    );

    private static final Set<String> ALLOWED_ENT_TYPES = Set.of(
            BoduConstants.ENT_TYPE_BOOLEAN,
            BoduConstants.ENT_TYPE_NUMBER,
            BoduConstants.ENT_TYPE_STRING
    );

    private final MembershipPlanRepository planRepository;
    private final MembershipSchemeRepository schemeRepository;
    private final EntitlementDefinitionRepository entitlementRepository;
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

    public List<AdminSchemeVO> listAdminSchemes(long tenantId) {
        List<MembershipScheme> schemes = schemeRepository.findAllByTenant(tenantId);
        if (schemes.isEmpty() && tenantId != BoduConstants.DEFAULT_TENANT_ID) {
            schemes = schemeRepository.findAllByTenant(BoduConstants.DEFAULT_TENANT_ID);
        }
        List<MembershipPlan> plans = planRepository.findAllByTenant(tenantId, null);
        if (plans.isEmpty() && tenantId != BoduConstants.DEFAULT_TENANT_ID) {
            plans = planRepository.findAllByTenant(BoduConstants.DEFAULT_TENANT_ID, null);
        }
        List<EntitlementDefinition> entitlements = entitlementRepository.findAllByTenant(tenantId, null);
        if (entitlements.isEmpty() && tenantId != BoduConstants.DEFAULT_TENANT_ID) {
            entitlements = entitlementRepository.findAllByTenant(BoduConstants.DEFAULT_TENANT_ID, null);
        }

        Map<String, Long> planCountByApp = plans.stream()
                .collect(Collectors.groupingBy(p -> p.getAppCode().toLowerCase(Locale.ROOT), Collectors.counting()));
        Map<String, Long> entCountByApp = entitlements.stream()
                .collect(Collectors.groupingBy(e -> e.getAppCode().toLowerCase(Locale.ROOT), Collectors.counting()));

        Map<String, AdminSchemeVO> result = new LinkedHashMap<>();
        for (MembershipScheme s : schemes) {
            String key = s.getAppCode().toLowerCase(Locale.ROOT);
            result.put(key, toAdminSchemeVO(
                    s,
                    planCountByApp.getOrDefault(key, 0L),
                    entCountByApp.getOrDefault(key, 0L)
            ));
        }
        for (MembershipPlan p : plans) {
            String key = p.getAppCode().toLowerCase(Locale.ROOT);
            if (!result.containsKey(key)) {
                result.put(key, new AdminSchemeVO(
                        null,
                        p.getTenantId(),
                        p.getAppCode(),
                        p.getAppCode(),
                        p.getAppCode(),
                        BoduConstants.SCHEME_PRODUCT_SUBSCRIPTION,
                        BoduConstants.DEFAULT_QUOTA_CODE,
                        "",
                        BoduConstants.STATUS_ACTIVE,
                        99,
                        planCountByApp.getOrDefault(key, 0L),
                        entCountByApp.getOrDefault(key, 0L),
                        p.getCreatedAt(),
                        p.getUpdatedAt()
                ));
            }
        }
        return List.copyOf(result.values());
    }

    @Transactional
    public AdminSchemeVO createScheme(long staffTenantId, AdminSchemeUpsertCmd cmd) {
        long tenantId = (cmd.tenantId() != null && cmd.tenantId() > 0L) ? cmd.tenantId() : staffTenantId;
        String appCode = normalizeAppCodeRequired(cmd.appCode());
        if (schemeRepository.findByCode(tenantId, appCode).isPresent()) {
            throw BoduBizException.conflict(
                    "SCHEME_CODE_EXISTS",
                    "会员体系编码已存在: " + appCode,
                    "Membership scheme code already exists: " + appCode
            );
        }
        Instant now = clock.instant();
        MembershipScheme created = schemeRepository.insert(MembershipScheme.builder()
                .tenantId(tenantId)
                .appCode(appCode)
                .nameZh(cmd.nameZh().trim())
                .nameEn(cmd.nameEn().trim())
                .schemeType(normalizeSchemeType(cmd.schemeType()))
                .primaryQuotaCode(BoduConstants.normalizeQuotaCode(cmd.primaryQuotaCode()))
                .description(cmd.description() != null ? cmd.description().trim() : "")
                .status(normalizeStatus(cmd.status()))
                .sortOrder(cmd.sortOrder() != null ? cmd.sortOrder() : 50)
                .createdAt(now)
                .updatedAt(now)
                .build());

        ensureBaselineEntitlements(tenantId, appCode, now);
        long planCount = planRepository.findAllByTenant(tenantId, appCode).size();
        long entCount = entitlementRepository.findAllByTenant(tenantId, appCode).size();
        return toAdminSchemeVO(created, planCount, entCount);
    }

    @Transactional
    public AdminSchemeVO updateScheme(long staffTenantId, long id, AdminSchemeUpsertCmd cmd) {
        MembershipScheme existing = schemeRepository.findById(id)
                .orElseThrow(() -> BoduBizException.notFound(
                        "SCHEME_NOT_FOUND",
                        "未找到对应的会员体系: " + id,
                        "Membership scheme not found: " + id
                ));
        if (existing.getTenantId() != staffTenantId && staffTenantId != BoduConstants.DEFAULT_TENANT_ID) {
            throw BoduBizException.forbidden("TENANT_MISMATCH", "无权修改其他租户的会员体系", "Cannot modify scheme of another tenant");
        }
        existing.setNameZh(cmd.nameZh().trim());
        existing.setNameEn(cmd.nameEn().trim());
        if (cmd.schemeType() != null && !cmd.schemeType().isBlank()) {
            existing.setSchemeType(normalizeSchemeType(cmd.schemeType()));
        }
        if (cmd.primaryQuotaCode() != null && !cmd.primaryQuotaCode().isBlank()) {
            existing.setPrimaryQuotaCode(BoduConstants.normalizeQuotaCode(cmd.primaryQuotaCode()));
        }
        if (cmd.description() != null) {
            existing.setDescription(cmd.description().trim());
        }
        if (cmd.status() != null && !cmd.status().isBlank()) {
            existing.setStatus(normalizeStatus(cmd.status()));
        }
        if (cmd.sortOrder() != null) {
            existing.setSortOrder(cmd.sortOrder());
        }
        existing.setUpdatedAt(clock.instant());
        MembershipScheme updated = schemeRepository.update(existing);
        long planCount = planRepository.findAllByTenant(updated.getTenantId(), updated.getAppCode()).size();
        long entCount = entitlementRepository.findAllByTenant(updated.getTenantId(), updated.getAppCode()).size();
        return toAdminSchemeVO(updated, planCount, entCount);
    }

    public List<AdminEntitlementDefVO> listAdminEntitlements(long tenantId, String rawAppCode) {
        String appFilter = (rawAppCode == null || rawAppCode.isBlank())
                ? null
                : rawAppCode.trim().toLowerCase(Locale.ROOT);
        List<EntitlementDefinition> defs = entitlementRepository.findAllByTenant(tenantId, appFilter);
        if (defs.isEmpty() && tenantId != BoduConstants.DEFAULT_TENANT_ID) {
            defs = entitlementRepository.findAllByTenant(BoduConstants.DEFAULT_TENANT_ID, appFilter);
        }
        return defs.stream().map(this::toAdminEntitlementVO).toList();
    }

    @Transactional
    public AdminEntitlementDefVO createEntitlement(long staffTenantId, AdminEntitlementDefUpsertCmd cmd) {
        long tenantId = (cmd.tenantId() != null && cmd.tenantId() > 0L) ? cmd.tenantId() : staffTenantId;
        String appCode = normalizeAppCodeRequired(cmd.appCode());
        String entCode = normalizeEntitlementCode(cmd.entitlementCode());
        if (entitlementRepository.findByCode(tenantId, appCode, entCode).isPresent()) {
            throw BoduBizException.conflict(
                    "ENTITLEMENT_CODE_EXISTS",
                    "权益项编码已存在: " + entCode,
                    "Entitlement code already exists: " + entCode
            );
        }
        String valueType = normalizeEntitlementValueType(cmd.valueType());
        Instant now = clock.instant();
        EntitlementDefinition created = entitlementRepository.insert(EntitlementDefinition.builder()
                .tenantId(tenantId)
                .appCode(appCode)
                .entitlementCode(entCode)
                .nameZh(cmd.nameZh().trim())
                .nameEn(cmd.nameEn().trim())
                .category(normalizeEntitlementCategory(cmd.category()))
                .valueType(valueType)
                .unitZh(cmd.unitZh() != null ? cmd.unitZh().trim() : "")
                .unitEn(cmd.unitEn() != null ? cmd.unitEn().trim() : "")
                .defaultValue(resolveDefaultValue(valueType, cmd.defaultValue()))
                .status(normalizeStatus(cmd.status()))
                .sortOrder(cmd.sortOrder() != null ? cmd.sortOrder() : 50)
                .createdAt(now)
                .updatedAt(now)
                .build());
        return toAdminEntitlementVO(created);
    }

    @Transactional
    public AdminEntitlementDefVO updateEntitlement(long staffTenantId, long id, AdminEntitlementDefUpsertCmd cmd) {
        EntitlementDefinition existing = entitlementRepository.findById(id)
                .orElseThrow(() -> BoduBizException.notFound(
                        "ENTITLEMENT_NOT_FOUND",
                        "未找到对应的权益项定义: " + id,
                        "Entitlement definition not found: " + id
                ));
        if (existing.getTenantId() != staffTenantId && staffTenantId != BoduConstants.DEFAULT_TENANT_ID) {
            throw BoduBizException.forbidden("TENANT_MISMATCH", "无权修改其他租户的权益项", "Cannot modify entitlement of another tenant");
        }
        existing.setNameZh(cmd.nameZh().trim());
        existing.setNameEn(cmd.nameEn().trim());
        if (cmd.category() != null && !cmd.category().isBlank()) {
            existing.setCategory(normalizeEntitlementCategory(cmd.category()));
        }
        if (cmd.valueType() != null && !cmd.valueType().isBlank()) {
            existing.setValueType(normalizeEntitlementValueType(cmd.valueType()));
        }
        if (cmd.unitZh() != null) {
            existing.setUnitZh(cmd.unitZh().trim());
        }
        if (cmd.unitEn() != null) {
            existing.setUnitEn(cmd.unitEn().trim());
        }
        if (cmd.defaultValue() != null) {
            existing.setDefaultValue(resolveDefaultValue(existing.getValueType(), cmd.defaultValue()));
        }
        if (cmd.status() != null && !cmd.status().isBlank()) {
            existing.setStatus(normalizeStatus(cmd.status()));
        }
        if (cmd.sortOrder() != null) {
            existing.setSortOrder(cmd.sortOrder());
        }
        existing.setUpdatedAt(clock.instant());
        return toAdminEntitlementVO(entitlementRepository.update(existing));
    }

    public List<AdminPlanVO> listAdminPlans(long tenantId, String rawAppCode) {
        return listAdminPlans(tenantId, rawAppCode, null, null, null, null);
    }

    public List<AdminPlanVO> listAdminPlans(
            long tenantId,
            String rawAppCode,
            String rawMemberType,
            String rawBillingCycle,
            String rawStatus,
            String rawKeyword
    ) {
        String appFilter = (rawAppCode == null || rawAppCode.isBlank())
                ? null
                : rawAppCode.trim().toLowerCase(Locale.ROOT);
        String memberTypeFilter = (rawMemberType == null || rawMemberType.isBlank())
                ? null
                : rawMemberType.trim().toUpperCase(Locale.ROOT);
        String cycleFilter = (rawBillingCycle == null || rawBillingCycle.isBlank())
                ? null
                : rawBillingCycle.trim().toUpperCase(Locale.ROOT);
        String statusFilter = (rawStatus == null || rawStatus.isBlank())
                ? null
                : rawStatus.trim().toUpperCase(Locale.ROOT);
        String kw = (rawKeyword == null || rawKeyword.isBlank())
                ? null
                : rawKeyword.trim().toLowerCase(Locale.ROOT);

        List<MembershipPlan> plans = planRepository.findAllByTenant(tenantId, appFilter);
        if (plans.isEmpty() && tenantId != BoduConstants.DEFAULT_TENANT_ID) {
            plans = planRepository.findAllByTenant(BoduConstants.DEFAULT_TENANT_ID, appFilter);
        }
        return plans.stream()
                .filter(p -> memberTypeFilter == null || memberTypeFilter.equalsIgnoreCase(resolveMemberType(p)))
                .filter(p -> cycleFilter == null || cycleFilter.equalsIgnoreCase(p.getBillingCycle()))
                .filter(p -> statusFilter == null || statusFilter.equalsIgnoreCase(p.getStatus()))
                .filter(p -> kw == null
                        || p.getPlanCode().toLowerCase(Locale.ROOT).contains(kw)
                        || p.getNameZh().toLowerCase(Locale.ROOT).contains(kw)
                        || p.getNameEn().toLowerCase(Locale.ROOT).contains(kw)
                        || p.getAppCode().toLowerCase(Locale.ROOT).contains(kw))
                .map(this::toAdminPlanVO)
                .toList();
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

        boolean eduOnly = Boolean.TRUE.equals(cmd.eduOnly())
                || (cmd.eduOnly() == null && BoduConstants.MEMBER_ACADEMIC.equalsIgnoreCase(cmd.memberType()));
        String memberType = normalizeMemberType(cmd.memberType(), eduOnly);
        int maxDevices = cmd.maxOnlineDevices() != null ? cmd.maxOnlineDevices() : BoduConstants.DEFAULT_FREE_MAX_DEVICES;
        String featuresJson = jsonHelper.serializeFeatures(cmd.features(), cmd.featuresJson(), maxDevices);
        Instant now = clock.instant();

        if (schemeRepository.findByCode(tenantId, appCode).isEmpty()
                && schemeRepository.findByCode(BoduConstants.DEFAULT_TENANT_ID, appCode).isEmpty()) {
            schemeRepository.insert(MembershipScheme.builder()
                    .tenantId(tenantId)
                    .appCode(appCode)
                    .nameZh(appCode)
                    .nameEn(appCode)
                    .schemeType(BoduConstants.SCHEME_PRODUCT_SUBSCRIPTION)
                    .primaryQuotaCode(BoduConstants.DEFAULT_QUOTA_CODE)
                    .description("")
                    .status(BoduConstants.STATUS_ACTIVE)
                    .sortOrder(50)
                    .createdAt(now)
                    .updatedAt(now)
                    .build());
            ensureBaselineEntitlements(tenantId, appCode, now);
        }

        MembershipPlan plan = MembershipPlan.builder()
                .tenantId(tenantId)
                .appCode(appCode)
                .planCode(planCode)
                .nameZh(cmd.nameZh().trim())
                .nameEn(cmd.nameEn().trim())
                .memberType(memberType)
                .tierLevel(cmd.tierLevel() != null ? cmd.tierLevel() : 0)
                .billingCycle(billingCycle)
                .priceCents(cmd.priceCents() != null ? cmd.priceCents() : 0)
                .currency(cmd.currency() != null && !cmd.currency().isBlank() ? cmd.currency().trim().toUpperCase(Locale.ROOT) : "CNY")
                .eduOnly(eduOnly)
                .monthlyAiCredits(cmd.monthlyAiCredits() != null ? cmd.monthlyAiCredits() : BoduConstants.DEFAULT_FREE_CREDITS)
                .maxOnlineDevices(maxDevices)
                .featuresJson(featuresJson)
                .description(cmd.description() != null ? cmd.description().trim() : "")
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
        if (cmd.eduOnly() != null) {
            existing.setEduOnly(cmd.eduOnly());
        } else if (cmd.memberType() != null && !cmd.memberType().isBlank()) {
            existing.setEduOnly(BoduConstants.MEMBER_ACADEMIC.equalsIgnoreCase(cmd.memberType().trim()));
        }
        if (cmd.memberType() != null && !cmd.memberType().isBlank()) {
            existing.setMemberType(normalizeMemberType(cmd.memberType(), existing.isEduOnly()));
        } else if (existing.getMemberType() == null || existing.getMemberType().isBlank()) {
            existing.setMemberType(existing.isEduOnly() ? BoduConstants.MEMBER_ACADEMIC : BoduConstants.MEMBER_INDIVIDUAL);
        }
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
        if (cmd.monthlyAiCredits() != null) {
            existing.setMonthlyAiCredits(cmd.monthlyAiCredits());
        }
        existing.setMaxOnlineDevices(maxDevices);
        existing.setFeaturesJson(featuresJson);
        if (cmd.description() != null) {
            existing.setDescription(cmd.description().trim());
        }
        if (cmd.status() != null && !cmd.status().isBlank()) {
            existing.setStatus(normalizeStatus(cmd.status()));
        }
        if (cmd.sortOrder() != null) {
            existing.setSortOrder(cmd.sortOrder());
        }
        existing.setUpdatedAt(clock.instant());

        return toAdminPlanVO(planRepository.update(existing));
    }

    @Transactional
    public List<AdminPlanVO> updatePlanMatrix(long staffTenantId, AdminPlanMatrixUpdateCmd cmd) {
        List<AdminPlanVO> updated = new ArrayList<>();
        Instant now = clock.instant();
        for (AdminPlanMatrixUpdateCmd.MatrixPlanItem item : cmd.items()) {
            MembershipPlan existing = planRepository.findById(item.planId())
                    .orElseThrow(() -> BoduBizException.notFound(
                            "PLAN_NOT_FOUND",
                            "未找到对应的会员套餐: " + item.planId(),
                            "Membership plan not found: " + item.planId()
                    ));
            if (existing.getTenantId() != staffTenantId && staffTenantId != BoduConstants.DEFAULT_TENANT_ID) {
                throw BoduBizException.forbidden("TENANT_MISMATCH", "无权修改其他租户的会员套餐", "Cannot modify plan of another tenant");
            }
            if (item.monthlyAiCredits() != null) {
                existing.setMonthlyAiCredits(item.monthlyAiCredits());
            }
            int maxDevices = item.maxOnlineDevices() != null ? item.maxOnlineDevices() : existing.getMaxOnlineDevices();
            existing.setMaxOnlineDevices(maxDevices);
            if (item.features() != null) {
                existing.setFeaturesJson(jsonHelper.serializeFeatures(item.features(), null, maxDevices));
            } else {
                existing.setFeaturesJson(jsonHelper.serializeFeatures(null, existing.getFeaturesJson(), maxDevices));
            }
            if (item.status() != null && !item.status().isBlank()) {
                existing.setStatus(normalizeStatus(item.status()));
            }
            existing.setUpdatedAt(now);
            updated.add(toAdminPlanVO(planRepository.update(existing)));
        }
        return updated;
    }

    private void ensureBaselineEntitlements(long tenantId, String appCode, Instant now) {
        if (entitlementRepository.findByCode(tenantId, appCode, "monthly_ai_credits").isEmpty()) {
            entitlementRepository.insert(EntitlementDefinition.builder()
                    .tenantId(tenantId)
                    .appCode(appCode)
                    .entitlementCode("monthly_ai_credits")
                    .nameZh("周期发放配额")
                    .nameEn("Periodic Quota Grant")
                    .category(BoduConstants.ENT_CAT_QUOTA)
                    .valueType(BoduConstants.ENT_TYPE_NUMBER)
                    .unitZh("点/周期")
                    .unitEn("units")
                    .defaultValue("100")
                    .status(BoduConstants.STATUS_ACTIVE)
                    .sortOrder(10)
                    .createdAt(now)
                    .updatedAt(now)
                    .build());
        }
        if (entitlementRepository.findByCode(tenantId, appCode, "max_online_devices").isEmpty()) {
            entitlementRepository.insert(EntitlementDefinition.builder()
                    .tenantId(tenantId)
                    .appCode(appCode)
                    .entitlementCode("max_online_devices")
                    .nameZh("并发终端/凭证上限")
                    .nameEn("Max Concurrent Terminals")
                    .category(BoduConstants.ENT_CAT_LIMIT)
                    .valueType(BoduConstants.ENT_TYPE_NUMBER)
                    .unitZh("个")
                    .unitEn("caps")
                    .defaultValue("2")
                    .status(BoduConstants.STATUS_ACTIVE)
                    .sortOrder(20)
                    .createdAt(now)
                    .updatedAt(now)
                    .build());
        }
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
                resolveMemberType(plan),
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
                resolveMemberType(plan),
                plan.getTierLevel(),
                plan.getBillingCycle(),
                plan.getPriceCents(),
                plan.getCurrency(),
                plan.isEduOnly(),
                plan.getMonthlyAiCredits(),
                plan.getMaxOnlineDevices(),
                jsonHelper.parseFeatures(plan.getFeaturesJson(), plan.getMaxOnlineDevices()),
                plan.getFeaturesJson(),
                plan.getDescription() != null ? plan.getDescription() : "",
                plan.getStatus(),
                plan.getSortOrder(),
                plan.getCreatedAt(),
                plan.getUpdatedAt()
        );
    }

    private AdminSchemeVO toAdminSchemeVO(MembershipScheme scheme, long planCount, long entitlementCount) {
        return new AdminSchemeVO(
                scheme.getId(),
                scheme.getTenantId(),
                scheme.getAppCode(),
                scheme.getNameZh(),
                scheme.getNameEn(),
                scheme.getSchemeType(),
                scheme.getPrimaryQuotaCode(),
                scheme.getDescription() != null ? scheme.getDescription() : "",
                scheme.getStatus(),
                scheme.getSortOrder(),
                planCount,
                entitlementCount,
                scheme.getCreatedAt(),
                scheme.getUpdatedAt()
        );
    }

    private AdminEntitlementDefVO toAdminEntitlementVO(EntitlementDefinition def) {
        return new AdminEntitlementDefVO(
                def.getId(),
                def.getTenantId(),
                def.getAppCode(),
                def.getEntitlementCode(),
                def.getNameZh(),
                def.getNameEn(),
                def.getCategory(),
                def.getValueType(),
                def.getUnitZh() != null ? def.getUnitZh() : "",
                def.getUnitEn() != null ? def.getUnitEn() : "",
                def.getDefaultValue() != null ? def.getDefaultValue() : "",
                def.getStatus(),
                def.getSortOrder(),
                def.getCreatedAt(),
                def.getUpdatedAt()
        );
    }

    private static String resolveMemberType(MembershipPlan plan) {
        if (plan.getMemberType() != null && !plan.getMemberType().isBlank()) {
            return plan.getMemberType();
        }
        return plan.isEduOnly() ? BoduConstants.MEMBER_ACADEMIC : BoduConstants.MEMBER_INDIVIDUAL;
    }

    private static String normalizeAppCodeRequired(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BoduBizException.badRequest("INVALID_APP_CODE", "会员体系编码不能为空", "Scheme appCode is required");
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if (!normalized.matches("^[a-z0-9][a-z0-9_-]{1,62}$")) {
            throw BoduBizException.badRequest(
                    "INVALID_APP_CODE",
                    "会员体系编码仅支持小写字母、数字、连字符或下划线（2~63位）",
                    "appCode must match ^[a-z0-9][a-z0-9_-]{1,62}$"
            );
        }
        return normalized;
    }

    private static String normalizeEntitlementCode(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BoduBizException.badRequest("INVALID_ENTITLEMENT_CODE", "权益项编码不能为空", "Entitlement code is required");
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if (!normalized.matches("^[a-z][a-z0-9_]{1,62}$")) {
            throw BoduBizException.badRequest(
                    "INVALID_ENTITLEMENT_CODE",
                    "权益项编码仅支持小写字母、数字与下划线且以字母开头",
                    "Entitlement code must match ^[a-z][a-z0-9_]{1,62}$"
            );
        }
        return normalized;
    }

    private static String normalizePlanCode(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BoduBizException.badRequest("INVALID_PLAN_CODE", "套餐编码不能为空", "Plan code is required");
        }
        return raw.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeMemberType(String raw, boolean eduOnly) {
        if (raw == null || raw.isBlank()) {
            return eduOnly ? BoduConstants.MEMBER_ACADEMIC : BoduConstants.MEMBER_INDIVIDUAL;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_MEMBER_TYPES.contains(normalized)) {
            throw BoduBizException.badRequest(
                    "INVALID_MEMBER_TYPE",
                    "会员类型仅支持 INDIVIDUAL / ACADEMIC / TEAM / ENTERPRISE / VIP",
                    "Member type must be INDIVIDUAL, ACADEMIC, TEAM, ENTERPRISE, or VIP"
            );
        }
        return normalized;
    }

    private static String normalizeSchemeType(String raw) {
        if (raw == null || raw.isBlank()) {
            return BoduConstants.SCHEME_PRODUCT_SUBSCRIPTION;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_SCHEME_TYPES.contains(normalized)) {
            throw BoduBizException.badRequest(
                    "INVALID_SCHEME_TYPE",
                    "体系类型仅支持 PRODUCT_SUBSCRIPTION / API_METERING / TEAM_SEAT / VIP_CLUB",
                    "Invalid schemeType: " + raw
            );
        }
        return normalized;
    }

    private static String normalizeEntitlementCategory(String raw) {
        if (raw == null || raw.isBlank()) {
            return BoduConstants.ENT_CAT_FEATURE;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_ENT_CATEGORIES.contains(normalized)) {
            throw BoduBizException.badRequest(
                    "INVALID_ENTITLEMENT_CATEGORY",
                    "权益分类仅支持 QUOTA / LIMIT / FEATURE / SERVICE",
                    "Invalid entitlement category: " + raw
            );
        }
        return normalized;
    }

    private static String normalizeEntitlementValueType(String raw) {
        if (raw == null || raw.isBlank()) {
            return BoduConstants.ENT_TYPE_BOOLEAN;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_ENT_TYPES.contains(normalized)) {
            throw BoduBizException.badRequest(
                    "INVALID_ENTITLEMENT_TYPE",
                    "权益值类型仅支持 BOOLEAN / NUMBER / STRING",
                    "Invalid entitlement valueType: " + raw
            );
        }
        return normalized;
    }

    private static String resolveDefaultValue(String valueType, String raw) {
        if (raw == null || raw.isBlank()) {
            return switch (valueType) {
                case BoduConstants.ENT_TYPE_BOOLEAN -> "false";
                case BoduConstants.ENT_TYPE_NUMBER -> "0";
                default -> "";
            };
        }
        return raw.trim();
    }

    private static String normalizeBillingCycle(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BoduBizException.badRequest("INVALID_BILLING_CYCLE", "计费周期不能为空", "Billing cycle is required");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_CYCLES.contains(normalized)) {
            throw BoduBizException.badRequest(
                    "INVALID_BILLING_CYCLE",
                    "计费周期仅支持 FOREVER / MONTHLY / QUARTERLY / YEARLY / ONE_TIME",
                    "Billing cycle must be FOREVER, MONTHLY, QUARTERLY, YEARLY, or ONE_TIME"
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
