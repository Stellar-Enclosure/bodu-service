package top.egon.cola.tianshi.bodu.facade.auth;

import java.util.List;

public record StaffActorVO(
        long tenantId,
        Long userId,
        String username,
        boolean superAdmin,
        List<String> roles
) {
}
