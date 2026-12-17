package top.egon.cola.tianshi.bodu.domain.port;

import top.egon.cola.tianshi.bodu.domain.model.EntitlementDefinition;

import java.util.List;
import java.util.Optional;

public interface EntitlementDefinitionRepository {

    List<EntitlementDefinition> findAllByTenant(long tenantId, String appCodeOrNull);

    Optional<EntitlementDefinition> findByCode(long tenantId, String appCode, String entitlementCode);

    Optional<EntitlementDefinition> findById(long id);

    EntitlementDefinition insert(EntitlementDefinition def);

    EntitlementDefinition update(EntitlementDefinition def);
}
