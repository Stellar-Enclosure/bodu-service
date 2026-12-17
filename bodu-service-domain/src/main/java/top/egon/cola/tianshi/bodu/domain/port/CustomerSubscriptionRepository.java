package top.egon.cola.tianshi.bodu.domain.port;

import top.egon.cola.tianshi.bodu.domain.model.CustomerSubscription;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CustomerSubscriptionRepository {

    Optional<CustomerSubscription> findByIdempotencyKey(String idempotencyKey);

    List<CustomerSubscription> findActiveByCustomer(long tenantId, long customerId, String appCode, Instant now);

    Optional<CustomerSubscription> findActiveByCustomerAndPlanForUpdate(
            long tenantId,
            long customerId,
            String appCode,
            String planCode,
            Instant now
    );

    CustomerSubscription insert(CustomerSubscription subscription);

    void updateStatus(long id, String status, Instant updatedAt);

    List<CustomerSubscription> queryPage(
            long tenantId,
            Long customerId,
            String appCode,
            String planCode,
            String status,
            String sourceType,
            int offset,
            int limit
    );

    long countQuery(long tenantId, Long customerId, String appCode, String planCode, String status, String sourceType);

    long countActivePaidByTenant(long tenantId, String appCodeOrNull, Instant now);

    long countActiveByTenantAndPlan(long tenantId, String planCode, Instant now);

    long countActiveByTenantAndAppAndPlan(long tenantId, String appCode, String planCode, Instant now);

    long countDistinctActivePaidCustomers(long tenantId, String appCode, Instant now);
}
