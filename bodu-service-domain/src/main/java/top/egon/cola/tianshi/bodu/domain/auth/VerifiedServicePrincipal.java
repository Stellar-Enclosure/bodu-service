package top.egon.cola.tianshi.bodu.domain.auth;

import java.util.Set;

public record VerifiedServicePrincipal(
        Long tenantId,
        String clientId,
        Set<String> scopes,
        boolean superAdmin
) {
}
