package top.egon.cola.tianshi.bodu.application.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import top.egon.cola.tianshi.bodu.domain.auth.VerifiedCustomerPrincipal;
import top.egon.cola.tianshi.bodu.domain.auth.VerifiedServicePrincipal;
import top.egon.cola.tianshi.bodu.domain.auth.VerifiedStaffPrincipal;
import top.egon.cola.tianshi.bodu.domain.port.TokenVerificationPort;
import top.egon.cola.tianshi.bodu.facade.auth.CustomerActorVO;
import top.egon.cola.tianshi.bodu.facade.auth.ServiceActorVO;
import top.egon.cola.tianshi.bodu.facade.auth.StaffActorVO;

@Service
@RequiredArgsConstructor
public class BoduAuthApplicationService {

    private final TokenVerificationPort tokenVerificationPort;

    public CustomerActorVO verifyCustomerToken(String rawToken) {
        VerifiedCustomerPrincipal p = tokenVerificationPort.verifyCustomerToken(rawToken);
        return new CustomerActorVO(
                p.tenantId(),
                p.customerId(),
                p.email(),
                p.eduVerified(),
                p.appCode(),
                p.channel(),
                p.deviceId(),
                p.jti()
        );
    }

    public StaffActorVO verifyStaffToken(String rawToken) {
        VerifiedStaffPrincipal p = tokenVerificationPort.verifyStaffToken(rawToken);
        return new StaffActorVO(
                p.tenantId(),
                p.userId(),
                p.username(),
                p.superAdmin(),
                p.roles()
        );
    }

    public ServiceActorVO verifyInternalServiceToken(String rawToken) {
        VerifiedServicePrincipal p = tokenVerificationPort.verifyInternalServiceToken(rawToken);
        return new ServiceActorVO(
                p.tenantId(),
                p.clientId(),
                p.scopes(),
                p.superAdmin()
        );
    }
}
