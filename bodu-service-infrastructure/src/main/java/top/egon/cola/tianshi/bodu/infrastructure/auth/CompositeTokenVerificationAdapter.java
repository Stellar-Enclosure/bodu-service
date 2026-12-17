package top.egon.cola.tianshi.bodu.infrastructure.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerificationException;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.TianquanVerifiedJwtVO;
import top.egon.cola.tianshi.bodu.common.BoduBizException;
import top.egon.cola.tianshi.bodu.domain.auth.VerifiedCustomerPrincipal;
import top.egon.cola.tianshi.bodu.domain.auth.VerifiedServicePrincipal;
import top.egon.cola.tianshi.bodu.domain.auth.VerifiedStaffPrincipal;
import top.egon.cola.tianshi.bodu.domain.port.TokenVerificationPort;
import top.egon.cola.tianshi.zongren.auth.starter.ZongrenCustomerJwtVerifier;
import top.egon.cola.tianshi.zongren.auth.starter.ZongrenCustomerPrincipalVO;
import top.egon.cola.tianshi.zongren.auth.starter.ZongrenJwtVerificationException;

@Component
@RequiredArgsConstructor
public class CompositeTokenVerificationAdapter implements TokenVerificationPort {

    private final ZongrenCustomerJwtVerifier zongrenCustomerJwtVerifier;
    private final TianquanJwtVerifier tianquanJwtVerifier;

    @Override
    public VerifiedCustomerPrincipal verifyCustomerToken(String rawToken) {
        try {
            ZongrenCustomerPrincipalVO verified = zongrenCustomerJwtVerifier.verifyAccessToken(rawToken);
            return new VerifiedCustomerPrincipal(
                    verified.tenantId(),
                    verified.customerId(),
                    verified.email(),
                    verified.eduVerified(),
                    verified.appCode(),
                    verified.channel(),
                    verified.deviceId(),
                    verified.jti()
            );
        } catch (ZongrenJwtVerificationException ex) {
            throw BoduBizException.unauthorized(ex.getErrorCode(), ex.getMessageZh(), ex.getMessageEn());
        }
    }

    @Override
    public VerifiedStaffPrincipal verifyStaffToken(String rawToken) {
        TianquanVerifiedJwtVO verified = verifyTianquanAccess(rawToken);
        if (verified.kind() != TianquanVerifiedJwtVO.TokenKind.USER_ACCESS) {
            throw BoduBizException.unauthorized(
                    "STAFF_TOKEN_REQUIRED",
                    "管理面接口仅允许天权企业职员令牌（USER_ACCESS）访问",
                    "Admin plane requires Tianquan staff USER_ACCESS token"
            );
        }
        return new VerifiedStaffPrincipal(
                verified.tenantId(),
                verified.userId(),
                verified.username(),
                verified.superAdmin(),
                verified.roles()
        );
    }

    @Override
    public VerifiedServicePrincipal verifyInternalServiceToken(String rawToken) {
        TianquanVerifiedJwtVO verified = verifyTianquanAccess(rawToken);
        if (verified.kind() == TianquanVerifiedJwtVO.TokenKind.SERVICE_ACCESS) {
            return new VerifiedServicePrincipal(
                    verified.tenantId(),
                    verified.clientId(),
                    verified.scopes(),
                    false
            );
        }
        if (verified.kind() == TianquanVerifiedJwtVO.TokenKind.USER_ACCESS && verified.superAdmin()) {
            return new VerifiedServicePrincipal(
                    verified.tenantId(),
                    "superadmin:" + verified.userId(),
                    verified.scopes(),
                    true
            );
        }
        throw BoduBizException.unauthorized(
                "INTERNAL_TOKEN_REQUIRED",
                "内部服务面仅允许天权 M2M 服务令牌（SERVICE_ACCESS）或超级管理员访问",
                "Internal M2M plane requires Tianquan SERVICE_ACCESS or superAdmin token"
        );
    }

    private TianquanVerifiedJwtVO verifyTianquanAccess(String rawToken) {
        if (!tianquanJwtVerifier.isTianquanJwt(rawToken)) {
            throw BoduBizException.unauthorized(
                    "TIANQUAN_TOKEN_REQUIRED",
                    "请提供天权（Tianquan）签发的有效认证令牌",
                    "Valid Tianquan access token is required"
            );
        }
        try {
            return tianquanJwtVerifier.verifyAccessToken(rawToken);
        } catch (TianquanJwtVerificationException ex) {
            throw BoduBizException.unauthorized(ex.getErrorCode(), ex.getMessage(), "Invalid Tianquan access token");
        }
    }
}
