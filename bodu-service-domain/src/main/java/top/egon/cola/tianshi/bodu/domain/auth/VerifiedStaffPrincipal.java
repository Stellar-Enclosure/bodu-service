package top.egon.cola.tianshi.bodu.domain.auth;

import java.util.List;

public record VerifiedStaffPrincipal(
        long tenantId,
        Long userId,
        String username,
        boolean superAdmin,
        List<String> roles
) {
}
