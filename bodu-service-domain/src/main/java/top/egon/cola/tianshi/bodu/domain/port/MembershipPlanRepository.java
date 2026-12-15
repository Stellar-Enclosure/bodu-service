package top.egon.cola.tianshi.bodu.domain.port;

import top.egon.cola.tianshi.bodu.domain.model.MembershipPlan;

import java.util.List;
import java.util.Optional;

public interface MembershipPlanRepository {

    List<MembershipPlan> findByTenantAndApp(long tenantId, String appCode, boolean activeOnly);

    List<MembershipPlan> findAllByTenant(long tenantId, String appCodeOrNull);

    Optional<MembershipPlan> findByCode(long tenantId, String appCode, String planCode);

    Optional<MembershipPlan> findById(long id);

    MembershipPlan insert(MembershipPlan plan);

    MembershipPlan update(MembershipPlan plan);

    long countByTenant(long tenantId);
}
