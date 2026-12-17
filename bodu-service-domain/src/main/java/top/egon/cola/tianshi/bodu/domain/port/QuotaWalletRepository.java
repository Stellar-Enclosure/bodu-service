package top.egon.cola.tianshi.bodu.domain.port;

import top.egon.cola.tianshi.bodu.domain.model.QuotaWallet;

import java.util.List;
import java.util.Optional;

public interface QuotaWalletRepository {

    Optional<QuotaWallet> findByCustomerAndCode(long tenantId, long customerId, String appCode, String quotaCode);

    Optional<QuotaWallet> findForUpdate(long tenantId, long customerId, String appCode, String quotaCode);

    List<QuotaWallet> findByCustomer(long tenantId, long customerId, String appCode);

    QuotaWallet insert(QuotaWallet wallet);

    void update(QuotaWallet wallet);

    List<QuotaWallet> queryPage(
            long tenantId,
            Long customerId,
            String appCode,
            String quotaCode,
            int offset,
            int limit
    );

    long countQuery(long tenantId, Long customerId, String appCode, String quotaCode);

    long countByTenant(long tenantId);

    long countByTenantAndApp(long tenantId, String appCode);

    long sumTotalConsumedByTenant(long tenantId, String appCodeOrNull);
}
