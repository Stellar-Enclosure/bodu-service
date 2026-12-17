package top.egon.cola.tianshi.bodu.domain.port;

import top.egon.cola.tianshi.bodu.domain.model.QuotaLedgerEntry;

import java.util.List;
import java.util.Optional;

public interface QuotaLedgerRepository {

    Optional<QuotaLedgerEntry> findByIdempotencyKey(String idempotencyKey);

    QuotaLedgerEntry insert(QuotaLedgerEntry entry);

    List<QuotaLedgerEntry> findRecentByCustomer(long tenantId, long customerId, String appCode, int limit);

    List<QuotaLedgerEntry> queryPage(
            long tenantId,
            Long customerId,
            String appCode,
            String quotaCode,
            String txType,
            String sourceType,
            int offset,
            int limit
    );

    long countQuery(
            long tenantId,
            Long customerId,
            String appCode,
            String quotaCode,
            String txType,
            String sourceType
    );

    long sumTotalGrantedByTenant(long tenantId, String appCodeOrNull);
}
