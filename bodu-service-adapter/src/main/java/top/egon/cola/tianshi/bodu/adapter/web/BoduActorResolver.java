package top.egon.cola.tianshi.bodu.adapter.web;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import top.egon.cola.tianshi.bodu.common.BoduBizException;
import top.egon.cola.tianshi.bodu.facade.auth.CustomerActorVO;
import top.egon.cola.tianshi.bodu.facade.auth.ServiceActorVO;
import top.egon.cola.tianshi.bodu.facade.auth.StaffActorVO;

@Component
public class BoduActorResolver {

    public CustomerActorVO requireCustomer() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomerActorVO customer) {
            return customer;
        }
        throw BoduBizException.unauthorized("CUSTOMER_AUTH_REQUIRED", "请先使用 C 端账号登录", "Customer authentication required");
    }

    public StaffActorVO requireStaff() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof StaffActorVO staff) {
            return staff;
        }
        throw BoduBizException.unauthorized("STAFF_AUTH_REQUIRED", "请先登录天权统一身份中心", "Tianquan staff authentication required");
    }

    public ServiceActorVO requireInternalService() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof ServiceActorVO svc) {
            return svc;
        }
        throw BoduBizException.unauthorized("SERVICE_AUTH_REQUIRED", "需要天权内部服务令牌", "Internal M2M service token required");
    }
}
