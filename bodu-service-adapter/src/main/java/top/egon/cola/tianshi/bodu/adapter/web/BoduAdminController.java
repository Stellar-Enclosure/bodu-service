package top.egon.cola.tianshi.bodu.adapter.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScope;
import top.egon.cola.tianshi.bodu.application.entitlement.BoduEntitlementApplicationService;
import top.egon.cola.tianshi.bodu.application.plan.BoduPlanApplicationService;
import top.egon.cola.tianshi.bodu.common.BoduApiResponse;
import top.egon.cola.tianshi.bodu.facade.admin.AdminOverviewVO;
import top.egon.cola.tianshi.bodu.facade.admin.PageResultVO;
import top.egon.cola.tianshi.bodu.facade.auth.StaffActorVO;
import top.egon.cola.tianshi.bodu.facade.entitlement.EntitlementSnapshotVO;
import top.egon.cola.tianshi.bodu.facade.plan.AdminEntitlementDefUpsertCmd;
import top.egon.cola.tianshi.bodu.facade.plan.AdminEntitlementDefVO;
import top.egon.cola.tianshi.bodu.facade.plan.AdminPlanMatrixUpdateCmd;
import top.egon.cola.tianshi.bodu.facade.plan.AdminPlanUpsertCmd;
import top.egon.cola.tianshi.bodu.facade.plan.AdminPlanVO;
import top.egon.cola.tianshi.bodu.facade.plan.AdminSchemeUpsertCmd;
import top.egon.cola.tianshi.bodu.facade.plan.AdminSchemeVO;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaCreditCmd;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaLedgerVO;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaWalletVO;
import top.egon.cola.tianshi.bodu.facade.subscription.CustomerSubscriptionVO;
import top.egon.cola.tianshi.bodu.facade.subscription.SubscriptionGrantCmd;

import java.util.List;

@RestController
@RequestMapping("/api/v1/bodu/admin")
@RequiredArgsConstructor
public class BoduAdminController {

    private final BoduActorResolver actorResolver;
    private final BoduPlanApplicationService planService;
    private final BoduEntitlementApplicationService entitlementService;

    @GetMapping("/overview")
    @TianquanDataScope(menu = "bodu.page.overview")
    public BoduApiResponse<AdminOverviewVO> getOverview(
            @RequestParam(name = "appCode", required = false) String appCode,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(entitlementService.getAdminOverview(staff.tenantId(), appCode), lang);
    }

    @GetMapping("/schemes")
    @TianquanDataScope(menu = "bodu.page.plans")
    public BoduApiResponse<List<AdminSchemeVO>> listSchemes(
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(planService.listAdminSchemes(staff.tenantId()), lang);
    }

    @PostMapping("/schemes")
    @TianquanDataScope(
            menu = "bodu.page.plans",
            action = "bodu:plan:write",
            mode = TianquanDataScope.Mode.WRITE
    )
    public BoduApiResponse<AdminSchemeVO> createScheme(
            @Valid @RequestBody AdminSchemeUpsertCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(planService.createScheme(staff.tenantId(), cmd), lang);
    }

    @PutMapping("/schemes/{id}")
    @TianquanDataScope(
            menu = "bodu.page.plans",
            action = "bodu:plan:write",
            mode = TianquanDataScope.Mode.WRITE
    )
    public BoduApiResponse<AdminSchemeVO> updateScheme(
            @PathVariable("id") long id,
            @Valid @RequestBody AdminSchemeUpsertCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(planService.updateScheme(staff.tenantId(), id, cmd), lang);
    }

    @GetMapping("/entitlements")
    @TianquanDataScope(menu = "bodu.page.plans")
    public BoduApiResponse<List<AdminEntitlementDefVO>> listEntitlements(
            @RequestParam(name = "appCode", required = false) String appCode,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(planService.listAdminEntitlements(staff.tenantId(), appCode), lang);
    }

    @PostMapping("/entitlements")
    @TianquanDataScope(
            menu = "bodu.page.plans",
            action = "bodu:plan:write",
            mode = TianquanDataScope.Mode.WRITE
    )
    public BoduApiResponse<AdminEntitlementDefVO> createEntitlement(
            @Valid @RequestBody AdminEntitlementDefUpsertCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(planService.createEntitlement(staff.tenantId(), cmd), lang);
    }

    @PutMapping("/entitlements/{id}")
    @TianquanDataScope(
            menu = "bodu.page.plans",
            action = "bodu:plan:write",
            mode = TianquanDataScope.Mode.WRITE
    )
    public BoduApiResponse<AdminEntitlementDefVO> updateEntitlement(
            @PathVariable("id") long id,
            @Valid @RequestBody AdminEntitlementDefUpsertCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(planService.updateEntitlement(staff.tenantId(), id, cmd), lang);
    }

    @GetMapping("/plans")
    @TianquanDataScope(menu = "bodu.page.plans")
    public BoduApiResponse<List<AdminPlanVO>> listPlans(
            @RequestParam(name = "appCode", required = false) String appCode,
            @RequestParam(name = "memberType", required = false) String memberType,
            @RequestParam(name = "billingCycle", required = false) String billingCycle,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(
                planService.listAdminPlans(staff.tenantId(), appCode, memberType, billingCycle, status, keyword),
                lang
        );
    }

    @PostMapping("/plans")
    @TianquanDataScope(
            menu = "bodu.page.plans",
            action = "bodu:plan:write",
            mode = TianquanDataScope.Mode.WRITE
    )
    public BoduApiResponse<AdminPlanVO> createPlan(
            @Valid @RequestBody AdminPlanUpsertCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(planService.createPlan(staff.tenantId(), cmd), lang);
    }

    @PutMapping("/plans/matrix")
    @TianquanDataScope(
            menu = "bodu.page.plans",
            action = "bodu:plan:write",
            mode = TianquanDataScope.Mode.WRITE
    )
    public BoduApiResponse<List<AdminPlanVO>> updatePlanMatrix(
            @Valid @RequestBody AdminPlanMatrixUpdateCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(planService.updatePlanMatrix(staff.tenantId(), cmd), lang);
    }

    @PutMapping("/plans/{id}")
    @TianquanDataScope(
            menu = "bodu.page.plans",
            action = "bodu:plan:write",
            mode = TianquanDataScope.Mode.WRITE
    )
    public BoduApiResponse<AdminPlanVO> updatePlan(
            @PathVariable("id") long id,
            @Valid @RequestBody AdminPlanUpsertCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(planService.updatePlan(staff.tenantId(), id, cmd), lang);
    }

    @GetMapping("/subscriptions")
    @TianquanDataScope(menu = "bodu.page.subscriptions")
    public BoduApiResponse<PageResultVO<CustomerSubscriptionVO>> listSubscriptions(
            @RequestParam(name = "customerId", required = false) Long customerId,
            @RequestParam(name = "appCode", required = false) String appCode,
            @RequestParam(name = "planCode", required = false) String planCode,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "sourceType", required = false) String sourceType,
            @RequestParam(name = "pageNo", defaultValue = "1") int pageNo,
            @RequestParam(name = "pageSize", defaultValue = "20") int pageSize,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(
                entitlementService.queryAdminSubscriptions(
                        staff.tenantId(), customerId, appCode, planCode, status, sourceType, pageNo, pageSize
                ),
                lang
        );
    }

    @PostMapping("/subscriptions/grant")
    @TianquanDataScope(
            menu = "bodu.page.subscriptions",
            action = "bodu:subscription:grant",
            mode = TianquanDataScope.Mode.WRITE
    )
    public BoduApiResponse<EntitlementSnapshotVO> grantSubscription(
            @Valid @RequestBody SubscriptionGrantCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(
                entitlementService.grantSubscriptionAdmin(staff.tenantId(), cmd, lang),
                lang
        );
    }

    @GetMapping("/quotas")
    @TianquanDataScope(menu = "bodu.page.quotas")
    public BoduApiResponse<PageResultVO<QuotaWalletVO>> listQuotas(
            @RequestParam(name = "customerId", required = false) Long customerId,
            @RequestParam(name = "appCode", required = false) String appCode,
            @RequestParam(name = "quotaCode", required = false) String quotaCode,
            @RequestParam(name = "pageNo", defaultValue = "1") int pageNo,
            @RequestParam(name = "pageSize", defaultValue = "20") int pageSize,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(
                entitlementService.queryAdminQuotas(
                        staff.tenantId(), customerId, appCode, quotaCode, pageNo, pageSize
                ),
                lang
        );
    }

    @PostMapping("/quotas/credit")
    @TianquanDataScope(
            menu = "bodu.page.quotas",
            action = "bodu:quota:credit",
            mode = TianquanDataScope.Mode.WRITE
    )
    public BoduApiResponse<QuotaWalletVO> creditQuota(
            @Valid @RequestBody QuotaCreditCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(
                entitlementService.creditQuotaAdmin(staff.tenantId(), cmd),
                lang
        );
    }

    @GetMapping("/quotas/ledger")
    @TianquanDataScope(menu = "bodu.page.quotas")
    public BoduApiResponse<PageResultVO<QuotaLedgerVO>> listLedger(
            @RequestParam(name = "customerId", required = false) Long customerId,
            @RequestParam(name = "appCode", required = false) String appCode,
            @RequestParam(name = "quotaCode", required = false) String quotaCode,
            @RequestParam(name = "txType", required = false) String txType,
            @RequestParam(name = "sourceType", required = false) String sourceType,
            @RequestParam(name = "pageNo", defaultValue = "1") int pageNo,
            @RequestParam(name = "pageSize", defaultValue = "20") int pageSize,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        StaffActorVO staff = actorResolver.requireStaff();
        return BoduApiResponse.ok(
                entitlementService.queryAdminLedger(
                        staff.tenantId(), customerId, appCode, quotaCode, txType, sourceType, pageNo, pageSize
                ),
                lang
        );
    }
}
