package top.egon.cola.tianshi.bodu.domain.auth;

public record VerifiedCustomerPrincipal(
        long tenantId,
        long customerId,
        String email,
        boolean eduVerified,
        String appCode,
        String channel,
        String deviceId,
        String jti
) {
}
