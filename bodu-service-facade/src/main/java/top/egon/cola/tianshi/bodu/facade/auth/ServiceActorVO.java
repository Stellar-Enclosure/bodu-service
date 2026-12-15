package top.egon.cola.tianshi.bodu.facade.auth;

import java.util.Set;

public record ServiceActorVO(
        Long tenantId,
        String clientId,
        Set<String> scopes,
        boolean superAdmin
) {
}
