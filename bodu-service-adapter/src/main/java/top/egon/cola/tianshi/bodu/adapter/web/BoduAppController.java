package top.egon.cola.tianshi.bodu.adapter.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import top.egon.cola.tianshi.bodu.application.entitlement.BoduEntitlementApplicationService;
import top.egon.cola.tianshi.bodu.application.plan.BoduPlanApplicationService;
import top.egon.cola.tianshi.bodu.common.BoduApiResponse;
import top.egon.cola.tianshi.bodu.facade.auth.CustomerActorVO;
import top.egon.cola.tianshi.bodu.facade.entitlement.EntitlementSnapshotVO;
import top.egon.cola.tianshi.bodu.facade.plan.AppPlanVO;
import top.egon.cola.tianshi.bodu.facade.quota.AppQuotaConsumeCmd;
import top.egon.cola.tianshi.bodu.facade.quota.AppQuotaRefundCmd;
import top.egon.cola.tianshi.bodu.facade.quota.CustomerQuotasMeVO;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaMutationResultVO;

import java.util.List;

@RestController
@RequestMapping("/api/v1/bodu/app")
@RequiredArgsConstructor
public class BoduAppController {

    private final BoduActorResolver actorResolver;
    private final BoduPlanApplicationService planService;
    private final BoduEntitlementApplicationService entitlementService;

    @GetMapping("/plans")
    public BoduApiResponse<List<AppPlanVO>> listPlans(
            @RequestParam(name = "appCode", required = false) String appCode,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        CustomerActorVO actor = actorResolver.requireCustomer();
        String targetApp = (appCode != null && !appCode.isBlank()) ? appCode : actor.appCode();
        return BoduApiResponse.ok(
                planService.listActivePlansForApp(actor.tenantId(), targetApp, lang),
                lang
        );
    }

    @GetMapping("/entitlements/me")
    public BoduApiResponse<EntitlementSnapshotVO> getMyEntitlements(
            @RequestParam(name = "appCode", required = false) String appCode,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        CustomerActorVO actor = actorResolver.requireCustomer();
        String targetApp = (appCode != null && !appCode.isBlank()) ? appCode : actor.appCode();
        EntitlementSnapshotVO snapshot = entitlementService.getEntitlementSnapshot(
                actor.tenantId(), actor.customerId(), targetApp, lang
        );
        return BoduApiResponse.ok(snapshot, lang);
    }

    @GetMapping("/quotas/me")
    public BoduApiResponse<CustomerQuotasMeVO> getMyQuotas(
            @RequestParam(name = "appCode", required = false) String appCode,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        CustomerActorVO actor = actorResolver.requireCustomer();
        String targetApp = (appCode != null && !appCode.isBlank()) ? appCode : actor.appCode();
        CustomerQuotasMeVO quotas = entitlementService.getCustomerQuotasMe(
                actor.tenantId(), actor.customerId(), targetApp
        );
        return BoduApiResponse.ok(quotas, lang);
    }

    @PostMapping("/quotas/consume")
    public BoduApiResponse<QuotaMutationResultVO> consumeMyQuota(
            @Valid @RequestBody AppQuotaConsumeCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        CustomerActorVO actor = actorResolver.requireCustomer();
        QuotaMutationResultVO res = entitlementService.consumeQuotaApp(
                actor.tenantId(), actor.customerId(), actor.appCode(), cmd
        );
        return BoduApiResponse.ok(res, lang);
    }

    @PostMapping("/quotas/refund")
    public BoduApiResponse<QuotaMutationResultVO> refundMyQuota(
            @Valid @RequestBody AppQuotaRefundCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        CustomerActorVO actor = actorResolver.requireCustomer();
        QuotaMutationResultVO res = entitlementService.refundQuotaApp(
                actor.tenantId(), actor.customerId(), actor.appCode(), cmd
        );
        return BoduApiResponse.ok(res, lang);
    }
}
