package top.egon.cola.tianshi.bodu.application.entitlement;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import top.egon.cola.tianshi.bodu.application.support.BoduJsonHelper;
import top.egon.cola.tianshi.bodu.common.BoduConstants;
import top.egon.cola.tianshi.bodu.domain.model.CustomerSubscription;
import top.egon.cola.tianshi.bodu.domain.model.MembershipPlan;
import top.egon.cola.tianshi.bodu.domain.model.MembershipScheme;
import top.egon.cola.tianshi.bodu.domain.port.CustomerSubscriptionRepository;
import top.egon.cola.tianshi.bodu.domain.port.EntitlementCachePort;
import top.egon.cola.tianshi.bodu.domain.port.MembershipPlanRepository;
import top.egon.cola.tianshi.bodu.domain.port.MembershipSchemeRepository;
import top.egon.cola.tianshi.bodu.domain.port.QuotaLedgerRepository;
import top.egon.cola.tianshi.bodu.domain.port.QuotaWalletRepository;
import top.egon.cola.tianshi.bodu.facade.admin.AdminOverviewVO;
import top.egon.cola.tianshi.bodu.facade.admin.PageResultVO;
import top.egon.cola.tianshi.bodu.facade.admin.PlanDistributionItemVO;
import top.egon.cola.tianshi.bodu.facade.entitlement.CustomerBootstrapCmd;
import top.egon.cola.tianshi.bodu.facade.entitlement.CustomerBootstrapResultVO;
import top.egon.cola.tianshi.bodu.facade.entitlement.EntitlementSnapshotVO;
import top.egon.cola.tianshi.bodu.facade.quota.AppQuotaConsumeCmd;
import top.egon.cola.tianshi.bodu.facade.quota.AppQuotaRefundCmd;
import top.egon.cola.tianshi.bodu.facade.quota.CustomerQuotasMeVO;
import top.egon.cola.tianshi.bodu.facade.quota.InternalQuotaConsumeCmd;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaCreditCmd;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaLedgerVO;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaMutationResultVO;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaWalletVO;
import top.egon.cola.tianshi.bodu.facade.subscription.CustomerSubscriptionVO;
import top.egon.cola.tianshi.bodu.facade.subscription.SubscriptionGrantCmd;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class BoduEntitlementApplicationService {

    private static final Duration SNAPSHOT_CACHE_TTL = Duration.ofSeconds(300);

    private final BoduLedgerTxExecutor txExecutor;
    private final EntitlementCachePort cachePort;
    private final MembershipPlanRepository planRepository;
    private final MembershipSchemeRepository schemeRepository;
    private final CustomerSubscriptionRepository subscriptionRepository;
    private final QuotaWalletRepository walletRepository;
    private final QuotaLedgerRepository ledgerRepository;
    private final BoduJsonHelper jsonHelper;
    private final Clock clock;

    public EntitlementSnapshotVO getEntitlementSnapshot(
            long tenantId,
            long customerId,
            String rawAppCode,
            String acceptLanguage
    ) {
        String appCode = BoduConstants.normalizeAppCode(rawAppCode);
        Instant now = clock.instant();

        Optional<String> cachedJson = cachePort.getSnapshotJson(tenantId, customerId);
        if (cachedJson.isPresent()) {
            try {
                CachedEntitlementPayload cached = jsonHelper.readJson(cachedJson.get(), CachedEntitlementPayload.class);
                if (cached != null && cached.isValidFor(appCode, now)) {
                    return cached.toSnapshotVO(acceptLanguage);
                }
            } catch (Exception ex) {
                log.debug("Ignoring stale or malformed cached entitlement snapshot for tid={} cid={}: {}",
                        tenantId, customerId, ex.getMessage());
            }
        }

        CachedEntitlementPayload fresh = txExecutor.computeFreshSnapshotPayload(tenantId, customerId, appCode);
        cachePort.putSnapshotJson(tenantId, customerId, jsonHelper.writeJson(fresh), SNAPSHOT_CACHE_TTL);
        return fresh.toSnapshotVO(acceptLanguage);
    }

    public CustomerBootstrapResultVO bootstrapCustomer(CustomerBootstrapCmd cmd) {
        CustomerBootstrapResultVO result = txExecutor.bootstrapCustomer(cmd);
        cachePort.evictSnapshot(cmd.tenantId(), cmd.customerId());
        return result;
    }

    public EntitlementSnapshotVO grantSubscriptionInternal(SubscriptionGrantCmd cmd, String acceptLanguage) {
        long tenantId = (cmd.tenantId() != null && cmd.tenantId() > 0L)
                ? cmd.tenantId()
                : BoduConstants.DEFAULT_TENANT_ID;
        CachedEntitlementPayload payload = txExecutor.grantSubscription(tenantId, cmd, "INTERNAL_M2M", true);
        cachePort.evictSnapshot(tenantId, cmd.customerId());
        return payload.toSnapshotVO(acceptLanguage);
    }

    public EntitlementSnapshotVO grantSubscriptionAdmin(long staffTenantId, SubscriptionGrantCmd cmd, String acceptLanguage) {
        long tenantId = (cmd.tenantId() != null && cmd.tenantId() > 0L) ? cmd.tenantId() : staffTenantId;
        CachedEntitlementPayload payload = txExecutor.grantSubscription(tenantId, cmd, "ADMIN_MANUAL", false);
        cachePort.evictSnapshot(tenantId, cmd.customerId());
        return payload.toSnapshotVO(acceptLanguage);
    }

    public QuotaWalletVO creditQuotaInternal(QuotaCreditCmd cmd) {
        long tenantId = (cmd.tenantId() != null && cmd.tenantId() > 0L)
                ? cmd.tenantId()
                : BoduConstants.DEFAULT_TENANT_ID;
        QuotaWalletVO vo = txExecutor.creditQuota(tenantId, cmd, "INTERNAL_M2M", true);
        cachePort.evictSnapshot(tenantId, cmd.customerId());
        return vo;
    }

    public QuotaWalletVO creditQuotaAdmin(long staffTenantId, QuotaCreditCmd cmd) {
        long tenantId = (cmd.tenantId() != null && cmd.tenantId() > 0L) ? cmd.tenantId() : staffTenantId;
        QuotaWalletVO vo = txExecutor.creditQuota(tenantId, cmd, "ADMIN_MANUAL", false);
        cachePort.evictSnapshot(tenantId, cmd.customerId());
        return vo;
    }

    public QuotaMutationResultVO consumeQuotaApp(
            long tenantId,
            long customerId,
            String defaultAppCode,
            AppQuotaConsumeCmd cmd
    ) {
        String appCode = (cmd.appCode() != null && !cmd.appCode().isBlank()) ? cmd.appCode() : defaultAppCode;
        QuotaMutationResultVO result = txExecutor.consumeQuota(
                tenantId,
                customerId,
                appCode,
                cmd.quotaCode(),
                cmd.amount(),
                "APP_CONSUME",
                cmd.idempotencyKey(),
                cmd.reason()
        );
        cachePort.evictSnapshot(tenantId, customerId);
        return result;
    }

    public QuotaMutationResultVO refundQuotaApp(
            long tenantId,
            long customerId,
            String defaultAppCode,
            AppQuotaRefundCmd cmd
    ) {
        String appCode = (cmd.appCode() != null && !cmd.appCode().isBlank()) ? cmd.appCode() : defaultAppCode;
        QuotaMutationResultVO result = txExecutor.refundQuota(
                tenantId,
                customerId,
                appCode,
                cmd.quotaCode(),
                cmd.amount(),
                "APP_REFUND",
                cmd.idempotencyKey(),
                cmd.reason()
        );
        cachePort.evictSnapshot(tenantId, customerId);
        return result;
    }

    public QuotaMutationResultVO consumeQuotaInternal(InternalQuotaConsumeCmd cmd) {
        String sourceType = (cmd.sourceType() != null && !cmd.sourceType().isBlank())
                ? cmd.sourceType().trim()
                : "INTERNAL_CONSUME";
        String note = (cmd.reason() != null && !cmd.reason().isBlank()) ? cmd.reason() : cmd.note();
        QuotaMutationResultVO result = txExecutor.consumeQuota(
                cmd.tenantId(),
                cmd.customerId(),
                cmd.appCode(),
                cmd.quotaCode(),
                cmd.amount(),
                sourceType,
                cmd.idempotencyKey(),
                note
        );
        cachePort.evictSnapshot(cmd.tenantId(), cmd.customerId());
        return result;
    }

    public CustomerQuotasMeVO getCustomerQuotasMe(long tenantId, long customerId, String rawAppCode) {
        return txExecutor.getCustomerQuotasMe(tenantId, customerId, rawAppCode);
    }

    public AdminOverviewVO getAdminOverview(long tenantId) {
        return getAdminOverview(tenantId, null);
    }

    public AdminOverviewVO getAdminOverview(long tenantId, String rawAppCode) {
        Instant now = clock.instant();
        String appFilter = (rawAppCode == null || rawAppCode.isBlank())
                ? null
                : rawAppCode.trim().toLowerCase(Locale.ROOT);

        long activePaid = subscriptionRepository.countActivePaidByTenant(tenantId, appFilter, now);
        long scholarSubs = appFilter == null
                ? subscriptionRepository.countActiveByTenantAndPlan(tenantId, BoduConstants.PLAN_SCHOLAR, now)
                : subscriptionRepository.countActiveByTenantAndAppAndPlan(tenantId, appFilter, BoduConstants.PLAN_SCHOLAR, now);

        List<MembershipPlan> plans = planRepository.findAllByTenant(tenantId, appFilter);
        if (plans.isEmpty() && tenantId != BoduConstants.DEFAULT_TENANT_ID) {
            plans = planRepository.findAllByTenant(BoduConstants.DEFAULT_TENANT_ID, appFilter);
        }

        List<MembershipScheme> schemes = schemeRepository.findAllByTenant(tenantId);
        if (schemes.isEmpty() && tenantId != BoduConstants.DEFAULT_TENANT_ID) {
            schemes = schemeRepository.findAllByTenant(BoduConstants.DEFAULT_TENANT_ID);
        }
        Set<String> distinctSchemeCodes = new HashSet<>();
        for (MembershipScheme s : schemes) {
            if (appFilter == null || appFilter.equalsIgnoreCase(s.getAppCode())) {
                distinctSchemeCodes.add(s.getAppCode().toLowerCase(Locale.ROOT));
            }
        }
        for (MembershipPlan p : plans) {
            distinctSchemeCodes.add(p.getAppCode().toLowerCase(Locale.ROOT));
        }

        long totalSchemes = distinctSchemeCodes.size();
        long totalPlans = plans.size();
        long activePlans = plans.stream().filter(p -> BoduConstants.STATUS_ACTIVE.equalsIgnoreCase(p.getStatus())).count();
        long totalWallets = appFilter == null
                ? walletRepository.countByTenant(tenantId)
                : walletRepository.countByTenantAndApp(tenantId, appFilter);
        long totalGranted = ledgerRepository.sumTotalGrantedByTenant(tenantId, appFilter);
        long totalConsumed = walletRepository.sumTotalConsumedByTenant(tenantId, appFilter);

        List<PlanDistributionItemVO> distribution = new ArrayList<>();
        for (MembershipPlan plan : plans) {
            long count;
            boolean isFreeBaseline = plan.getPriceCents() == 0
                    && BoduConstants.CYCLE_FOREVER.equalsIgnoreCase(plan.getBillingCycle())
                    && plan.getTierLevel() == 0;
            if (isFreeBaseline) {
                long appWallets = walletRepository.countByTenantAndApp(tenantId, plan.getAppCode());
                long paidCustomers = subscriptionRepository.countDistinctActivePaidCustomers(tenantId, plan.getAppCode(), now);
                count = Math.max(0L, appWallets - paidCustomers);
            } else {
                count = subscriptionRepository.countActiveByTenantAndAppAndPlan(
                        tenantId, plan.getAppCode(), plan.getPlanCode(), now
                );
            }
            String memberType = (plan.getMemberType() != null && !plan.getMemberType().isBlank())
                    ? plan.getMemberType()
                    : (plan.isEduOnly() ? BoduConstants.MEMBER_ACADEMIC : BoduConstants.MEMBER_INDIVIDUAL);
            distribution.add(new PlanDistributionItemVO(
                    plan.getAppCode(),
                    plan.getPlanCode(),
                    plan.getNameZh(),
                    plan.getNameEn(),
                    memberType,
                    plan.getTierLevel(),
                    plan.getBillingCycle(),
                    plan.getPriceCents(),
                    plan.getCurrency() != null ? plan.getCurrency() : "CNY",
                    plan.getStatus(),
                    count
            ));
        }

        return new AdminOverviewVO(
                activePaid,
                scholarSubs,
                totalSchemes,
                totalPlans,
                activePlans,
                totalWallets,
                totalGranted,
                totalConsumed,
                distribution
        );
    }

    public PageResultVO<CustomerSubscriptionVO> queryAdminSubscriptions(
            long tenantId,
            Long customerId,
            String appCode,
            String planCode,
            String status,
            String sourceType,
            int pageNo,
            int pageSize
    ) {
        int safePage = Math.max(1, pageNo);
        int safeSize = Math.min(10000, Math.max(1, pageSize));
        int offset = (safePage - 1) * safeSize;
        String appFilter = (appCode == null || appCode.isBlank()) ? null : appCode.trim().toLowerCase(Locale.ROOT);
        String planFilter = (planCode == null || planCode.isBlank()) ? null : planCode.trim().toUpperCase(Locale.ROOT);
        String statusFilter = (status == null || status.isBlank()) ? null : status.trim().toUpperCase(Locale.ROOT);
        String sourceFilter = (sourceType == null || sourceType.isBlank()) ? null : sourceType.trim();

        List<MembershipPlan> plans = planRepository.findAllByTenant(tenantId, null);
        if (plans.isEmpty() && tenantId != BoduConstants.DEFAULT_TENANT_ID) {
            plans = planRepository.findAllByTenant(BoduConstants.DEFAULT_TENANT_ID, null);
        }
        Map<String, MembershipPlan> planMap = plans.stream()
                .collect(Collectors.toMap(
                        p -> p.getAppCode().toLowerCase(Locale.ROOT) + ":" + p.getPlanCode().toUpperCase(Locale.ROOT),
                        Function.identity(),
                        (a, b) -> a
                ));

        List<CustomerSubscriptionVO> items = subscriptionRepository
                .queryPage(tenantId, customerId, appFilter, planFilter, statusFilter, sourceFilter, offset, safeSize)
                .stream()
                .map(sub -> toSubscriptionVO(
                        sub,
                        planMap.get(sub.getAppCode().toLowerCase(Locale.ROOT) + ":" + sub.getPlanCode().toUpperCase(Locale.ROOT))
                ))
                .toList();
        long total = subscriptionRepository.countQuery(tenantId, customerId, appFilter, planFilter, statusFilter, sourceFilter);
        return new PageResultVO<>(items, total, safePage, safeSize);
    }

    public PageResultVO<QuotaWalletVO> queryAdminQuotas(
            long tenantId,
            Long customerId,
            String appCode,
            String quotaCode,
            int pageNo,
            int pageSize
    ) {
        int safePage = Math.max(1, pageNo);
        int safeSize = Math.min(10000, Math.max(1, pageSize));
        int offset = (safePage - 1) * safeSize;
        String appFilter = (appCode == null || appCode.isBlank()) ? null : appCode.trim().toLowerCase(Locale.ROOT);
        String quotaFilter = (quotaCode == null || quotaCode.isBlank()) ? null : quotaCode.trim().toUpperCase(Locale.ROOT);

        List<QuotaWalletVO> items = walletRepository
                .queryPage(tenantId, customerId, appFilter, quotaFilter, offset, safeSize)
                .stream()
                .map(BoduLedgerTxExecutor::toWalletVO)
                .toList();
        long total = walletRepository.countQuery(tenantId, customerId, appFilter, quotaFilter);
        return new PageResultVO<>(items, total, safePage, safeSize);
    }

    public PageResultVO<QuotaLedgerVO> queryAdminLedger(
            long tenantId,
            Long customerId,
            String appCode,
            String quotaCode,
            String txType,
            String sourceType,
            int pageNo,
            int pageSize
    ) {
        int safePage = Math.max(1, pageNo);
        int safeSize = Math.min(10000, Math.max(1, pageSize));
        int offset = (safePage - 1) * safeSize;
        String appFilter = (appCode == null || appCode.isBlank()) ? null : appCode.trim().toLowerCase(Locale.ROOT);
        String quotaFilter = (quotaCode == null || quotaCode.isBlank()) ? null : quotaCode.trim().toUpperCase(Locale.ROOT);
        String txFilter = (txType == null || txType.isBlank()) ? null : txType.trim().toUpperCase(Locale.ROOT);
        String sourceFilter = (sourceType == null || sourceType.isBlank()) ? null : sourceType.trim();

        List<QuotaLedgerVO> items = ledgerRepository
                .queryPage(tenantId, customerId, appFilter, quotaFilter, txFilter, sourceFilter, offset, safeSize)
                .stream()
                .map(BoduLedgerTxExecutor::toLedgerVO)
                .toList();
        long total = ledgerRepository.countQuery(tenantId, customerId, appFilter, quotaFilter, txFilter, sourceFilter);
        return new PageResultVO<>(items, total, safePage, safeSize);
    }

    private static CustomerSubscriptionVO toSubscriptionVO(CustomerSubscription sub, MembershipPlan plan) {
        return new CustomerSubscriptionVO(
                sub.getId(),
                sub.getTenantId(),
                sub.getCustomerId(),
                sub.getAppCode(),
                sub.getPlanCode(),
                plan != null ? plan.getNameZh() : sub.getPlanCode(),
                plan != null ? plan.getNameEn() : sub.getPlanCode(),
                sub.getStatus(),
                sub.getSourceType(),
                sub.getIdempotencyKey(),
                sub.getStartedAt(),
                sub.getExpiresAt(),
                sub.getNote(),
                sub.getCreatedAt(),
                sub.getUpdatedAt()
        );
    }
}
