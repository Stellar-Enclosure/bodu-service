package top.egon.cola.tianshi.bodu.adapter.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;
import top.egon.cola.tianshi.bodu.application.entitlement.BoduEntitlementApplicationService;
import top.egon.cola.tianshi.bodu.common.BoduApiResponse;
import top.egon.cola.tianshi.bodu.facade.entitlement.CustomerBootstrapCmd;
import top.egon.cola.tianshi.bodu.facade.entitlement.CustomerBootstrapResultVO;
import top.egon.cola.tianshi.bodu.facade.entitlement.EntitlementSnapshotVO;
import top.egon.cola.tianshi.bodu.facade.quota.InternalQuotaConsumeCmd;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaCreditCmd;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaMutationResultVO;
import top.egon.cola.tianshi.bodu.facade.quota.QuotaWalletVO;
import top.egon.cola.tianshi.bodu.facade.subscription.SubscriptionGrantCmd;

@RestController
@RequestMapping("/api/v1/bodu/internal")
@RequiredArgsConstructor
public class BoduInternalController {

    private final BoduActorResolver actorResolver;
    private final BoduEntitlementApplicationService entitlementService;

    @PostMapping("/customers/bootstrap")
    public BoduApiResponse<CustomerBootstrapResultVO> bootstrapCustomer(
            @Valid @RequestBody CustomerBootstrapCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        actorResolver.requireInternalService();
        return BoduApiResponse.ok(entitlementService.bootstrapCustomer(cmd), lang);
    }

    @GetMapping("/entitlements/{tenantId}/{customerId}")
    public BoduApiResponse<EntitlementSnapshotVO> getCustomerEntitlements(
            @PathVariable("tenantId") long tenantId,
            @PathVariable("customerId") long customerId,
            @RequestParam(name = "appCode", required = false) String appCode,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        actorResolver.requireInternalService();
        return BoduApiResponse.ok(
                entitlementService.getEntitlementSnapshot(tenantId, customerId, appCode, lang),
                lang
        );
    }

    @PostMapping("/subscriptions/grant")
    public BoduApiResponse<EntitlementSnapshotVO> grantSubscription(
            @Valid @RequestBody SubscriptionGrantCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        actorResolver.requireInternalService();
        return BoduApiResponse.ok(entitlementService.grantSubscriptionInternal(cmd, lang), lang);
    }

    @PostMapping("/quotas/credit")
    public BoduApiResponse<QuotaWalletVO> creditQuota(
            @Valid @RequestBody QuotaCreditCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        actorResolver.requireInternalService();
        return BoduApiResponse.ok(entitlementService.creditQuotaInternal(cmd), lang);
    }

    @PostMapping("/quotas/consume")
    public BoduApiResponse<QuotaMutationResultVO> consumeQuota(
            @Valid @RequestBody InternalQuotaConsumeCmd cmd,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        actorResolver.requireInternalService();
        return BoduApiResponse.ok(entitlementService.consumeQuotaInternal(cmd), lang);
    }
}
