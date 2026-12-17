package top.egon.cola.tianshi.bodu.application.entitlement;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import top.egon.cola.tianshi.bodu.application.support.BoduJsonHelper;
import top.egon.cola.tianshi.bodu.common.BoduBizException;
import top.egon.cola.tianshi.bodu.common.BoduConstants;
import top.egon.cola.tianshi.bodu.domain.model.CustomerSubscription;
import top.egon.cola.tianshi.bodu.domain.model.MembershipPlan;
import top.egon.cola.tianshi.bodu.domain.model.MembershipScheme;
import top.egon.cola.tianshi.bodu.domain.model.QuotaLedgerEntry;
import top.egon.cola.tianshi.bodu.domain.model.QuotaWallet;
import top.egon.cola.tianshi.bodu.domain.port.CustomerSubscriptionRepository;
import top.egon.cola.tianshi.bodu.domain.port.MembershipPlanRepository;
import top.egon.cola.tianshi.bodu.domain.port.MembershipSchemeRepository;
import top.egon.cola.tianshi.bodu.domain.port.QuotaLedgerRepository;
import top.egon.cola.tianshi.bodu.domain.port.QuotaWalletRepository;
import top.egon.cola.tianshi.bodu.facade.entitlement.CustomerBootstrapCmd;
import top.egon.cola.tianshi.bodu.facade.entitlement.CustomerBootstrapResultVO;
import top.egon.cola.tianshi.bodu.facade.entitlement.QuotaBucketSnapshotVO;
import top.egon.cola.tianshi.bodu.facade.quota.CustomerQuotasMeVO;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaCreditCmd;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaLedgerVO;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaMutationResultVO;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaWalletVO;
import top.egon.cola.tianshi.bodu.facade.subscription.SubscriptionGrantCmd;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class BoduLedgerTxExecutor {

    private final MembershipPlanRepository planRepository;
    private final MembershipSchemeRepository schemeRepository;
    private final CustomerSubscriptionRepository subscriptionRepository;
    private final QuotaWalletRepository walletRepository;
    private final QuotaLedgerRepository ledgerRepository;
    private final BoduJsonHelper jsonHelper;
    private final Clock clock;

    private record ActivePlanResolution(MembershipPlan plan, Instant expiresAt) {
    }

    @Transactional
    public CachedEntitlementPayload computeFreshSnapshotPayload(long tenantId, long customerId, String appCode) {
        Instant now = clock.instant();
        ActivePlanResolution resolved = resolveActivePlan(tenantId, customerId, appCode, now);
        ensureAndRefreshPrimaryWalletForUpdate(tenantId, customerId, appCode, resolved.plan(), now, "AUTO_INIT");

        List<QuotaWallet> wallets = walletRepository.findByCustomer(tenantId, customerId, appCode);
        Map<String, QuotaBucketSnapshotVO> quotaMap = new LinkedHashMap<>();
        for (QuotaWallet w : wallets) {
            quotaMap.put(
                    w.getQuotaCode(),
                    new QuotaBucketSnapshotVO(
                            w.getPeriodicBalance(),
                            w.getPermanentBalance(),
                            w.totalAvailable(),
                            w.getPeriodResetAt()
                    )
            );
        }

        MembershipPlan plan = resolved.plan();
        return new CachedEntitlementPayload(
                tenantId,
                customerId,
                appCode,
                plan.getPlanCode(),
                plan.getNameZh(),
                plan.getNameEn(),
                plan.getTierLevel(),
                resolved.expiresAt(),
                plan.getMaxOnlineDevices(),
                jsonHelper.parseFeatures(plan.getFeaturesJson(), plan.getMaxOnlineDevices()),
                quotaMap
        );
    }

    @Transactional
    public CustomerBootstrapResultVO bootstrapCustomer(CustomerBootstrapCmd cmd) {
        long tenantId = cmd.tenantId();
        long customerId = cmd.customerId();
        String appCode = BoduConstants.normalizeAppCode(cmd.appCode());
        Instant now = clock.instant();

        ActivePlanResolution resolved = resolveActivePlan(tenantId, customerId, appCode, now);
        String sourceNote = (cmd.sourceRef() != null && !cmd.sourceRef().isBlank()) ? cmd.sourceRef().trim() : "customer-bootstrap";

        String subBootstrapKey = "sub-bootstrap-" + tenantId + "-" + customerId + "-" + appCode;
        if (subscriptionRepository.findByIdempotencyKey(subBootstrapKey).isEmpty()) {
            subscriptionRepository.insert(CustomerSubscription.builder()
                    .tenantId(tenantId)
                    .customerId(customerId)
                    .appCode(appCode)
                    .planCode(BoduConstants.PLAN_FREE)
                    .status(BoduConstants.STATUS_ACTIVE)
                    .sourceType("BOOTSTRAP")
                    .idempotencyKey(subBootstrapKey)
                    .startedAt(now)
                    .expiresAt(null)
                    .note(sourceNote)
                    .createdAt(now)
                    .updatedAt(now)
                    .build());
        }

        QuotaWallet wallet = ensureAndRefreshPrimaryWalletForUpdate(
                tenantId, customerId, appCode, resolved.plan(), now, "BOOTSTRAP"
        );

        if (cmd.eduVerified()) {
            String eduKey = "edu-welcome-" + tenantId + "-" + customerId;
            if (ledgerRepository.findByIdempotencyKey(eduKey).isEmpty()) {
                wallet.credit(BoduConstants.EDU_WELCOME_BONUS_CREDITS, false, now);
                walletRepository.update(wallet);
                ledgerRepository.insert(new QuotaLedgerEntry(
                        null,
                        tenantId,
                        customerId,
                        appCode,
                        BoduConstants.DEFAULT_QUOTA_CODE,
                        BoduConstants.TX_GRANT_PERMANENT,
                        0L,
                        BoduConstants.EDU_WELCOME_BONUS_CREDITS,
                        wallet.getPeriodicBalance(),
                        wallet.getPermanentBalance(),
                        "EDU_WELCOME",
                        eduKey,
                        sourceNote,
                        now
                ));
            }
        }

        return new CustomerBootstrapResultVO(
                resolved.plan().getPlanCode(),
                resolved.plan().getMaxOnlineDevices(),
                wallet.getPeriodicBalance(),
                wallet.getPermanentBalance(),
                wallet.totalAvailable(),
                wallet.getPeriodResetAt()
        );
    }

    @Transactional
    public CachedEntitlementPayload grantSubscription(
            long tenantId,
            SubscriptionGrantCmd cmd,
            String defaultSourceType,
            boolean requireIdempotencyKey
    ) {
        String appCode = BoduConstants.normalizeAppCode(cmd.appCode());
        String idempotencyKey = normalizeIdempotencyKey(cmd.idempotencyKey(), requireIdempotencyKey);
        long customerId = cmd.customerId();

        if (subscriptionRepository.findByIdempotencyKey(idempotencyKey).isPresent()) {
            return computeFreshSnapshotPayload(tenantId, customerId, appCode);
        }

        String planCode = cmd.planCode().trim().toUpperCase(Locale.ROOT);
        MembershipPlan targetPlan = findPlanOrFallback(tenantId, appCode, planCode)
                .orElseThrow(() -> BoduBizException.notFound(
                        "PLAN_NOT_FOUND",
                        "会员套餐不存在: " + planCode,
                        "Membership plan not found: " + planCode
                ));

        Instant now = clock.instant();
        String sourceType = (cmd.sourceType() != null && !cmd.sourceType().isBlank())
                ? cmd.sourceType().trim()
                : defaultSourceType;
        String note = cmd.note() != null ? cmd.note().trim() : "";

        // Ensure baseline wallet exists before upgrading periodic floor
        ActivePlanResolution currentActive = resolveActivePlan(tenantId, customerId, appCode, now);
        QuotaWallet wallet = ensureAndRefreshPrimaryWalletForUpdate(
                tenantId, customerId, appCode, currentActive.plan(), now, sourceType
        );

        Optional<CustomerSubscription> existingSamePlan = subscriptionRepository
                .findActiveByCustomerAndPlanForUpdate(tenantId, customerId, appCode, planCode, now);

        Instant startedAt;
        Instant expiresAt;
        if (BoduConstants.CYCLE_FOREVER.equalsIgnoreCase(targetPlan.getBillingCycle())) {
            if (existingSamePlan.isPresent()) {
                CustomerSubscription prev = existingSamePlan.get();
                subscriptionRepository.updateStatus(prev.getId(), BoduConstants.STATUS_SUPERSEDED, now);
                startedAt = prev.getStartedAt();
            } else {
                startedAt = now;
            }
            expiresAt = null;
        } else if (existingSamePlan.isPresent()
                && existingSamePlan.get().getExpiresAt() != null
                && existingSamePlan.get().getExpiresAt().isAfter(now)) {
            CustomerSubscription prev = existingSamePlan.get();
            subscriptionRepository.updateStatus(prev.getId(), BoduConstants.STATUS_SUPERSEDED, now);
            startedAt = prev.getStartedAt();
            expiresAt = prev.getExpiresAt().plus(Duration.ofDays(cmd.durationDays()));
        } else {
            if (existingSamePlan.isPresent()) {
                subscriptionRepository.updateStatus(existingSamePlan.get().getId(), BoduConstants.STATUS_SUPERSEDED, now);
            }
            startedAt = now;
            expiresAt = now.plus(Duration.ofDays(cmd.durationDays()));
        }

        subscriptionRepository.insert(CustomerSubscription.builder()
                .tenantId(tenantId)
                .customerId(customerId)
                .appCode(appCode)
                .planCode(planCode)
                .status(BoduConstants.STATUS_ACTIVE)
                .sourceType(sourceType)
                .idempotencyKey(idempotencyKey)
                .startedAt(startedAt)
                .expiresAt(expiresAt)
                .note(note)
                .createdAt(now)
                .updatedAt(now)
                .build());

        long periodicDelta = wallet.upgradePeriodicFloor(targetPlan.getMonthlyAiCredits(), now);
        walletRepository.update(wallet);
        if (periodicDelta > 0L) {
            String quotaUpgradeKey = "sub-quota-" + idempotencyKey;
            if (ledgerRepository.findByIdempotencyKey(quotaUpgradeKey).isEmpty()) {
                ledgerRepository.insert(new QuotaLedgerEntry(
                        null,
                        tenantId,
                        customerId,
                        appCode,
                        wallet.getQuotaCode(),
                        BoduConstants.TX_GRANT_PERIODIC,
                        periodicDelta,
                        0L,
                        wallet.getPeriodicBalance(),
                        wallet.getPermanentBalance(),
                        sourceType,
                        quotaUpgradeKey,
                        note.isEmpty() ? "Subscription periodic upgrade: " + planCode : note,
                        now
                ));
            }
        }

        return computeFreshSnapshotPayload(tenantId, customerId, appCode);
    }

    @Transactional
    public QuotaWalletVO creditQuota(
            long tenantId,
            QuotaCreditCmd cmd,
            String defaultSourceType,
            boolean requireIdempotencyKey
    ) {
        long customerId = cmd.customerId();
        String appCode = BoduConstants.normalizeAppCode(cmd.appCode());
        String quotaCode = BoduConstants.normalizeQuotaCode(cmd.quotaCode());
        String idempotencyKey = normalizeIdempotencyKey(cmd.idempotencyKey(), requireIdempotencyKey);
        Instant now = clock.instant();

        ActivePlanResolution resolved = resolveActivePlan(tenantId, customerId, appCode, now);
        QuotaWallet wallet = ensureAndRefreshWalletForUpdate(
                tenantId, customerId, appCode, quotaCode, resolved.plan(), now, defaultSourceType
        );

        if (ledgerRepository.findByIdempotencyKey(idempotencyKey).isPresent()) {
            return toWalletVO(wallet);
        }

        String bucket = (cmd.bucket() == null || cmd.bucket().isBlank())
                ? BoduConstants.BUCKET_PERMANENT
                : cmd.bucket().trim().toUpperCase(Locale.ROOT);
        if (!BoduConstants.BUCKET_PERMANENT.equals(bucket) && !BoduConstants.BUCKET_PERIODIC.equals(bucket)) {
            throw BoduBizException.badRequest(
                    "INVALID_BUCKET",
                    "配额桶类型仅支持 PERIODIC 或 PERMANENT",
                    "Quota bucket must be PERIODIC or PERMANENT"
            );
        }
        boolean periodic = BoduConstants.BUCKET_PERIODIC.equals(bucket);
        long amount = cmd.amount();
        String sourceType = (cmd.sourceType() != null && !cmd.sourceType().isBlank())
                ? cmd.sourceType().trim()
                : defaultSourceType;
        String note = cmd.note() != null ? cmd.note().trim() : "";

        wallet.credit(amount, periodic, now);
        walletRepository.update(wallet);

        ledgerRepository.insert(new QuotaLedgerEntry(
                null,
                tenantId,
                customerId,
                appCode,
                quotaCode,
                periodic ? BoduConstants.TX_GRANT_PERIODIC : BoduConstants.TX_GRANT_PERMANENT,
                periodic ? amount : 0L,
                periodic ? 0L : amount,
                wallet.getPeriodicBalance(),
                wallet.getPermanentBalance(),
                sourceType,
                idempotencyKey,
                note,
                now
        ));

        return toWalletVO(wallet);
    }

    @Transactional
    public QuotaMutationResultVO consumeQuota(
            long tenantId,
            long customerId,
            String rawAppCode,
            String rawQuotaCode,
            long amount,
            String sourceType,
            String rawIdempotencyKey,
            String rawReason
    ) {
        String appCode = BoduConstants.normalizeAppCode(rawAppCode);
        String quotaCode = BoduConstants.normalizeQuotaCode(rawQuotaCode);
        String idempotencyKey = normalizeIdempotencyKey(rawIdempotencyKey, true);
        Instant now = clock.instant();

        ActivePlanResolution resolved = resolveActivePlan(tenantId, customerId, appCode, now);
        QuotaWallet wallet = ensureAndRefreshWalletForUpdate(
                tenantId, customerId, appCode, quotaCode, resolved.plan(), now, sourceType
        );

        Optional<QuotaLedgerEntry> existingOpt = ledgerRepository.findByIdempotencyKey(idempotencyKey);
        if (existingOpt.isPresent()) {
            QuotaLedgerEntry existing = existingOpt.get();
            long periodicDed = Math.abs(existing.periodicDelta());
            long permanentDed = Math.abs(existing.permanentDelta());
            return new QuotaMutationResultVO(
                    tenantId,
                    customerId,
                    appCode,
                    quotaCode,
                    existing.txType(),
                    periodicDed + permanentDed,
                    periodicDed,
                    permanentDed,
                    existing.periodicDelta(),
                    existing.permanentDelta(),
                    wallet.getPeriodicBalance(),
                    wallet.getPermanentBalance(),
                    wallet.totalAvailable(),
                    wallet.getPeriodResetAt(),
                    existing.idempotencyKey(),
                    true,
                    existing.id()
            );
        }

        QuotaWallet.DeductionOutcome outcome = wallet.deductDualBucket(amount, now);
        walletRepository.update(wallet);

        String note = rawReason != null ? rawReason.trim() : "";
        QuotaLedgerEntry ledger = ledgerRepository.insert(new QuotaLedgerEntry(
                null,
                tenantId,
                customerId,
                appCode,
                quotaCode,
                BoduConstants.TX_CONSUME,
                outcome.periodicDelta(),
                outcome.permanentDelta(),
                outcome.periodicAfter(),
                outcome.permanentAfter(),
                sourceType,
                idempotencyKey,
                note,
                now
        ));

        return new QuotaMutationResultVO(
                tenantId,
                customerId,
                appCode,
                quotaCode,
                BoduConstants.TX_CONSUME,
                amount,
                outcome.periodicDeducted(),
                outcome.permanentDeducted(),
                outcome.periodicDelta(),
                outcome.permanentDelta(),
                wallet.getPeriodicBalance(),
                wallet.getPermanentBalance(),
                wallet.totalAvailable(),
                wallet.getPeriodResetAt(),
                idempotencyKey,
                false,
                ledger.id()
        );
    }

    @Transactional
    public QuotaMutationResultVO refundQuota(
            long tenantId,
            long customerId,
            String rawAppCode,
            String rawQuotaCode,
            long amount,
            String sourceType,
            String rawIdempotencyKey,
            String rawReason
    ) {
        String appCode = BoduConstants.normalizeAppCode(rawAppCode);
        String quotaCode = BoduConstants.normalizeQuotaCode(rawQuotaCode);
        String idempotencyKey = normalizeIdempotencyKey(rawIdempotencyKey, true);
        Instant now = clock.instant();

        ActivePlanResolution resolved = resolveActivePlan(tenantId, customerId, appCode, now);
        QuotaWallet wallet = ensureAndRefreshWalletForUpdate(
                tenantId, customerId, appCode, quotaCode, resolved.plan(), now, sourceType
        );

        Optional<QuotaLedgerEntry> existingOpt = ledgerRepository.findByIdempotencyKey(idempotencyKey);
        if (existingOpt.isPresent()) {
            QuotaLedgerEntry existing = existingOpt.get();
            return new QuotaMutationResultVO(
                    tenantId,
                    customerId,
                    appCode,
                    quotaCode,
                    existing.txType(),
                    Math.abs(existing.permanentDelta()),
                    0L,
                    0L,
                    existing.periodicDelta(),
                    existing.permanentDelta(),
                    wallet.getPeriodicBalance(),
                    wallet.getPermanentBalance(),
                    wallet.totalAvailable(),
                    wallet.getPeriodResetAt(),
                    existing.idempotencyKey(),
                    true,
                    existing.id()
            );
        }

        wallet.refundToPermanent(amount, now);
        walletRepository.update(wallet);

        String note = rawReason != null ? rawReason.trim() : "";
        QuotaLedgerEntry ledger = ledgerRepository.insert(new QuotaLedgerEntry(
                null,
                tenantId,
                customerId,
                appCode,
                quotaCode,
                BoduConstants.TX_REFUND,
                0L,
                amount,
                wallet.getPeriodicBalance(),
                wallet.getPermanentBalance(),
                sourceType,
                idempotencyKey,
                note,
                now
        ));

        return new QuotaMutationResultVO(
                tenantId,
                customerId,
                appCode,
                quotaCode,
                BoduConstants.TX_REFUND,
                amount,
                0L,
                0L,
                0L,
                amount,
                wallet.getPeriodicBalance(),
                wallet.getPermanentBalance(),
                wallet.totalAvailable(),
                wallet.getPeriodResetAt(),
                idempotencyKey,
                false,
                ledger.id()
        );
    }

    @Transactional
    public CustomerQuotasMeVO getCustomerQuotasMe(long tenantId, long customerId, String rawAppCode) {
        String appCode = BoduConstants.normalizeAppCode(rawAppCode);
        Instant now = clock.instant();
        ActivePlanResolution resolved = resolveActivePlan(tenantId, customerId, appCode, now);
        ensureAndRefreshPrimaryWalletForUpdate(tenantId, customerId, appCode, resolved.plan(), now, "AUTO_INIT");

        List<QuotaWalletVO> wallets = walletRepository.findByCustomer(tenantId, customerId, appCode)
                .stream()
                .map(BoduLedgerTxExecutor::toWalletVO)
                .toList();
        List<QuotaLedgerVO> ledgers = ledgerRepository.findRecentByCustomer(tenantId, customerId, appCode, 20)
                .stream()
                .map(BoduLedgerTxExecutor::toLedgerVO)
                .toList();
        return new CustomerQuotasMeVO(wallets, ledgers);
    }

    private ActivePlanResolution resolveActivePlan(long tenantId, long customerId, String appCode, Instant now) {
        List<MembershipPlan> plans = planRepository.findByTenantAndApp(tenantId, appCode, false);
        if (plans.isEmpty() && tenantId != BoduConstants.DEFAULT_TENANT_ID) {
            plans = planRepository.findByTenantAndApp(BoduConstants.DEFAULT_TENANT_ID, appCode, false);
        }
        Map<String, MembershipPlan> planMap = plans.stream()
                .collect(Collectors.toMap(
                        p -> p.getPlanCode().toUpperCase(Locale.ROOT),
                        Function.identity(),
                        (a, b) -> a
                ));

        MembershipPlan freePlan = planMap.get(BoduConstants.PLAN_FREE);
        if (freePlan == null) {
            freePlan = plans.stream()
                    .filter(p -> p.getTierLevel() == 0 && BoduConstants.CYCLE_FOREVER.equalsIgnoreCase(p.getBillingCycle()))
                    .findFirst()
                    .orElseGet(() -> MembershipPlan.builder()
                            .tenantId(tenantId)
                            .appCode(appCode)
                            .planCode(BoduConstants.PLAN_FREE)
                            .nameZh("免费基础版")
                            .nameEn("Free Starter")
                            .memberType(BoduConstants.MEMBER_INDIVIDUAL)
                            .tierLevel(0)
                            .billingCycle(BoduConstants.CYCLE_FOREVER)
                            .priceCents(0)
                            .currency("CNY")
                            .eduOnly(false)
                            .monthlyAiCredits(BoduConstants.DEFAULT_FREE_CREDITS)
                            .maxOnlineDevices(BoduConstants.DEFAULT_FREE_MAX_DEVICES)
                            .featuresJson("{\"max_online_devices\":2}")
                            .description("")
                            .status(BoduConstants.STATUS_ACTIVE)
                            .sortOrder(10)
                            .createdAt(now)
                            .updatedAt(now)
                            .build());
        }

        List<CustomerSubscription> activeSubs = subscriptionRepository
                .findActiveByCustomer(tenantId, customerId, appCode, now);
        if (activeSubs.isEmpty()) {
            return new ActivePlanResolution(freePlan, null);
        }

        CustomerSubscription bestSub = null;
        MembershipPlan bestPlan = freePlan;
        for (CustomerSubscription sub : activeSubs) {
            if (!sub.isActiveAt(now)) {
                continue;
            }
            MembershipPlan candidate = planMap.get(sub.getPlanCode().toUpperCase(Locale.ROOT));
            if (candidate == null) {
                continue;
            }
            if (bestSub == null || compareSubscriptionPriority(candidate, sub, bestPlan, bestSub) > 0) {
                bestPlan = candidate;
                bestSub = sub;
            }
        }
        if (bestSub == null || BoduConstants.PLAN_FREE.equalsIgnoreCase(bestPlan.getPlanCode())) {
            return new ActivePlanResolution(freePlan, null);
        }
        return new ActivePlanResolution(bestPlan, bestSub.getExpiresAt());
    }

    private static int compareSubscriptionPriority(
            MembershipPlan candPlan,
            CustomerSubscription candSub,
            MembershipPlan currPlan,
            CustomerSubscription currSub
    ) {
        int tierCmp = Integer.compare(candPlan.getTierLevel(), currPlan.getTierLevel());
        if (tierCmp != 0) {
            return tierCmp;
        }
        Instant candExp = candSub.getExpiresAt() != null ? candSub.getExpiresAt() : Instant.MAX;
        Instant currExp = currSub.getExpiresAt() != null ? currSub.getExpiresAt() : Instant.MAX;
        return Comparator.<Instant>naturalOrder().compare(candExp, currExp);
    }

    private Optional<MembershipPlan> findPlanOrFallback(long tenantId, String appCode, String planCode) {
        Optional<MembershipPlan> direct = planRepository.findByCode(tenantId, appCode, planCode);
        if (direct.isPresent() || tenantId == BoduConstants.DEFAULT_TENANT_ID) {
            return direct;
        }
        return planRepository.findByCode(BoduConstants.DEFAULT_TENANT_ID, appCode, planCode);
    }

    private String resolvePrimaryQuotaCode(long tenantId, String appCode) {
        Optional<MembershipScheme> scheme = schemeRepository.findByCode(tenantId, appCode);
        if (scheme.isEmpty() && tenantId != BoduConstants.DEFAULT_TENANT_ID) {
            scheme = schemeRepository.findByCode(BoduConstants.DEFAULT_TENANT_ID, appCode);
        }
        return scheme.map(MembershipScheme::getPrimaryQuotaCode)
                .filter(code -> !code.isBlank())
                .map(BoduConstants::normalizeQuotaCode)
                .orElse(BoduConstants.DEFAULT_QUOTA_CODE);
    }

    private QuotaWallet ensureAndRefreshPrimaryWalletForUpdate(
            long tenantId,
            long customerId,
            String appCode,
            MembershipPlan activePlan,
            Instant now,
            String initSourceType
    ) {
        String primaryQuotaCode = resolvePrimaryQuotaCode(tenantId, appCode);
        return ensureAndRefreshWalletForUpdate(
                tenantId,
                customerId,
                appCode,
                primaryQuotaCode,
                activePlan,
                now,
                initSourceType
        );
    }

    private QuotaWallet ensureAndRefreshWalletForUpdate(
            long tenantId,
            long customerId,
            String appCode,
            String quotaCode,
            MembershipPlan activePlan,
            Instant now,
            String initSourceType
    ) {
        String primaryQuotaCode = resolvePrimaryQuotaCode(tenantId, appCode);
        boolean isPrimaryQuota = primaryQuotaCode.equalsIgnoreCase(quotaCode)
                || BoduConstants.DEFAULT_QUOTA_CODE.equalsIgnoreCase(quotaCode);
        Optional<QuotaWallet> existingOpt = walletRepository.findForUpdate(tenantId, customerId, appCode, quotaCode);
        long initialPeriodic = isPrimaryQuota
                ? activePlan.getMonthlyAiCredits()
                : 0L;

        if (existingOpt.isEmpty()) {
            QuotaWallet created = walletRepository.insert(QuotaWallet.builder()
                    .tenantId(tenantId)
                    .customerId(customerId)
                    .appCode(appCode)
                    .quotaCode(quotaCode)
                    .periodicBalance(initialPeriodic)
                    .periodicGrantAmount(initialPeriodic)
                    .periodResetAt(now.plus(Duration.ofDays(BoduConstants.DEFAULT_PERIOD_DAYS)))
                    .permanentBalance(0L)
                    .totalConsumed(0L)
                    .version(0)
                    .updatedAt(now)
                    .build());

            if (initialPeriodic > 0L) {
                String initKey = "wallet-init-" + tenantId + "-" + customerId + "-" + appCode + "-" + quotaCode;
                if (ledgerRepository.findByIdempotencyKey(initKey).isEmpty()) {
                    ledgerRepository.insert(new QuotaLedgerEntry(
                            null,
                            tenantId,
                            customerId,
                            appCode,
                            quotaCode,
                            BoduConstants.TX_GRANT_PERIODIC,
                            initialPeriodic,
                            0L,
                            initialPeriodic,
                            0L,
                            initSourceType,
                            initKey,
                            "Initial periodic quota bootstrap",
                            now
                    ));
                }
            }
            return walletRepository.findForUpdate(tenantId, customerId, appCode, quotaCode).orElse(created);
        }

        QuotaWallet wallet = existingOpt.get();
        if (wallet.isPeriodResetDue(now)) {
            long oldResetEpoch = wallet.getPeriodResetAt() != null ? wallet.getPeriodResetAt().getEpochSecond() : 0L;
            long targetGrant = isPrimaryQuota
                    ? activePlan.getMonthlyAiCredits()
                    : wallet.getPeriodicGrantAmount();
            long delta = wallet.applyPeriodReset(now, targetGrant);
            walletRepository.update(wallet);

            String resetKey = "period-reset-" + tenantId + "-" + customerId + "-" + appCode + "-" + quotaCode + "-" + oldResetEpoch;
            if (ledgerRepository.findByIdempotencyKey(resetKey).isEmpty()) {
                ledgerRepository.insert(new QuotaLedgerEntry(
                        null,
                        tenantId,
                        customerId,
                        appCode,
                        quotaCode,
                        BoduConstants.TX_GRANT_PERIODIC,
                        delta,
                        0L,
                        wallet.getPeriodicBalance(),
                        wallet.getPermanentBalance(),
                        "PERIOD_RESET",
                        resetKey,
                        "Automatic periodic quota reset",
                        now
                ));
            }
        }
        return wallet;
    }

    private static String normalizeIdempotencyKey(String raw, boolean required) {
        if (raw == null || raw.isBlank()) {
            if (required) {
                throw BoduBizException.badRequest(
                        "IDEMPOTENCY_KEY_REQUIRED",
                        "幂等键 idempotencyKey 不能为空",
                        "idempotencyKey is required"
                );
            }
            return "admin-" + UUID.randomUUID();
        }
        return raw.trim();
    }

    public static QuotaWalletVO toWalletVO(QuotaWallet w) {
        return new QuotaWalletVO(
                w.getId(),
                w.getTenantId(),
                w.getCustomerId(),
                w.getAppCode(),
                w.getQuotaCode(),
                w.getPeriodicBalance(),
                w.getPeriodicGrantAmount(),
                w.getPeriodResetAt(),
                w.getPermanentBalance(),
                w.totalAvailable(),
                w.getTotalConsumed(),
                w.getUpdatedAt()
        );
    }

    public static QuotaLedgerVO toLedgerVO(QuotaLedgerEntry e) {
        return new QuotaLedgerVO(
                e.id(),
                e.tenantId(),
                e.customerId(),
                e.appCode(),
                e.quotaCode(),
                e.txType(),
                e.periodicDelta(),
                e.permanentDelta(),
                e.periodicAfter(),
                e.permanentAfter(),
                e.sourceType(),
                e.idempotencyKey(),
                e.note(),
                e.createdAt()
        );
    }
}
