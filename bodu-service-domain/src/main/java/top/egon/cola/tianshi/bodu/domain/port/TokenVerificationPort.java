package top.egon.cola.tianshi.bodu.domain.port;

import top.egon.cola.tianshi.bodu.domain.auth.VerifiedCustomerPrincipal;
import top.egon.cola.tianshi.bodu.domain.auth.VerifiedServicePrincipal;
import top.egon.cola.tianshi.bodu.domain.auth.VerifiedStaffPrincipal;

public interface TokenVerificationPort {

    VerifiedCustomerPrincipal verifyCustomerToken(String rawToken);

    VerifiedStaffPrincipal verifyStaffToken(String rawToken);

    VerifiedServicePrincipal verifyInternalServiceToken(String rawToken);
}
