package top.egon.cola.tianshi.bodu.facade.auth;

public record CustomerActorVO(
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
