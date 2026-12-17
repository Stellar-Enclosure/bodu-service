package top.egon.cola.tianshi.bodu.domain.port;

import top.egon.cola.tianshi.bodu.domain.model.MembershipScheme;

import java.util.List;
import java.util.Optional;

public interface MembershipSchemeRepository {

    List<MembershipScheme> findAllByTenant(long tenantId);

    Optional<MembershipScheme> findByCode(long tenantId, String appCode);

    Optional<MembershipScheme> findById(long id);

    MembershipScheme insert(MembershipScheme scheme);

    MembershipScheme update(MembershipScheme scheme);
}
