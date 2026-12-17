package top.egon.cola.tianshi.bodu.infrastructure.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeSqlHelper;
import top.egon.cola.tianshi.bodu.domain.model.QuotaLedgerEntry;
import top.egon.cola.tianshi.bodu.domain.port.QuotaLedgerRepository;

import java.sql.Types;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class JdbcQuotaLedgerRepository implements QuotaLedgerRepository {

    private static final String SELECT_COLS = """
            SELECT id, tenant_id, customer_id, app_code, quota_code, tx_type,
                   periodic_delta, permanent_delta, periodic_after, permanent_after,
                   source_type, idempotency_key, note, created_at
            FROM bd_quota_ledger
            """;

    private static final RowMapper<QuotaLedgerEntry> ROW_MAPPER = (rs, rowNum) -> new QuotaLedgerEntry(
            rs.getLong("id"),
            rs.getLong("tenant_id"),
            rs.getLong("customer_id"),
            rs.getString("app_code"),
            rs.getString("quota_code"),
            rs.getString("tx_type"),
            rs.getLong("periodic_delta"),
            rs.getLong("permanent_delta"),
            rs.getLong("periodic_after"),
            rs.getLong("permanent_after"),
            rs.getString("source_type"),
            rs.getString("idempotency_key"),
            rs.getString("note"),
            JdbcTimeSupport.getInstant(rs, "created_at")
    );

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public Optional<QuotaLedgerEntry> findByIdempotencyKey(String idempotencyKey) {
        String sql = SELECT_COLS + " WHERE idempotency_key = :key";
        return jdbc.query(sql, new MapSqlParameterSource("key", idempotencyKey), ROW_MAPPER).stream().findFirst();
    }

    @Override
    public QuotaLedgerEntry insert(QuotaLedgerEntry entry) {
        String sql = """
                INSERT INTO bd_quota_ledger (
                    tenant_id, customer_id, app_code, quota_code, tx_type,
                    periodic_delta, permanent_delta, periodic_after, permanent_after,
                    source_type, idempotency_key, note, created_at,
                    org_id, dept_id, create_user_id
                ) VALUES (
                    :tenantId, :customerId, :appCode, :quotaCode, :txType,
                    :periodicDelta, :permanentDelta, :periodicAfter, :permanentAfter,
                    :sourceType, :idempotencyKey, :note, :createdAt,
                    :orgId, :deptId, :createUserId
                )
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", entry.tenantId())
                .addValue("customerId", entry.customerId())
                .addValue("appCode", entry.appCode())
                .addValue("quotaCode", entry.quotaCode())
                .addValue("txType", entry.txType())
                .addValue("periodicDelta", entry.periodicDelta())
                .addValue("permanentDelta", entry.permanentDelta())
                .addValue("periodicAfter", entry.periodicAfter())
                .addValue("permanentAfter", entry.permanentAfter())
                .addValue("sourceType", entry.sourceType())
                .addValue("idempotencyKey", entry.idempotencyKey())
                .addValue("note", entry.note() != null ? entry.note() : "")
                .addValue("createdAt", JdbcTimeSupport.toOffsetDateTime(entry.createdAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("orgId", TianquanDataScopeContext.currentOrgId())
                .addValue("deptId", TianquanDataScopeContext.currentDeptId())
                .addValue("createUserId", TianquanDataScopeSqlHelper.currentCreateUserId(""));
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(sql, params, keyHolder, new String[]{"id"});
        Number key = keyHolder.getKey();
        Long id = key != null ? key.longValue() : null;
        return new QuotaLedgerEntry(
                id,
                entry.tenantId(),
                entry.customerId(),
                entry.appCode(),
                entry.quotaCode(),
                entry.txType(),
                entry.periodicDelta(),
                entry.permanentDelta(),
                entry.periodicAfter(),
                entry.permanentAfter(),
                entry.sourceType(),
                entry.idempotencyKey(),
                entry.note() != null ? entry.note() : "",
                entry.createdAt()
        );
    }

    @Override
    public List<QuotaLedgerEntry> findRecentByCustomer(long tenantId, long customerId, String appCode, int limit) {
        String sql = SELECT_COLS + """
                WHERE tenant_id = :tenantId
                  AND customer_id = :customerId
                  AND app_code = :appCode
                ORDER BY id DESC
                LIMIT :limit
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("customerId", customerId)
                .addValue("appCode", appCode)
                .addValue("limit", limit);
        return jdbc.query(sql, params, ROW_MAPPER);
    }

    @Override
    public List<QuotaLedgerEntry> queryPage(
            long tenantId,
            Long customerId,
            String appCode,
            String quotaCode,
            String txType,
            String sourceType,
            int offset,
            int limit
    ) {
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId)
                .addValue("offset", offset)
                .addValue("limit", limit);
        String where = buildWhereClause(customerId, appCode, quotaCode, txType, sourceType, params);
        String sql = SELECT_COLS + where + " ORDER BY id DESC LIMIT :limit OFFSET :offset";
        return jdbc.query(sql, params, ROW_MAPPER);
    }

    @Override
    public long countQuery(
            long tenantId,
            Long customerId,
            String appCode,
            String quotaCode,
            String txType,
            String sourceType
    ) {
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId);
        String where = buildWhereClause(customerId, appCode, quotaCode, txType, sourceType, params);
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM bd_quota_ledger " + where,
                params,
                Long.class
        );
        return count != null ? count : 0L;
    }

    @Override
    public long sumTotalGrantedByTenant(long tenantId, String appCodeOrNull) {
        StringBuilder sql = new StringBuilder("""
                SELECT COALESCE(SUM(
                    CASE WHEN (periodic_delta + permanent_delta) > 0 THEN (periodic_delta + permanent_delta) ELSE 0 END
                ), 0)
                FROM bd_quota_ledger
                WHERE tenant_id = :tenantId
                  AND tx_type IN ('GRANT_PERIODIC', 'GRANT_PERMANENT')
                """);
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId);
        if (appCodeOrNull != null && !appCodeOrNull.isBlank()) {
            sql.append(" AND app_code = :appCode");
            params.addValue("appCode", appCodeOrNull);
        }
        appendReadScope(sql, params);
        Long sum = jdbc.queryForObject(sql.toString(), params, Long.class);
        return sum != null ? sum : 0L;
    }

    private static String buildWhereClause(
            Long customerId,
            String appCode,
            String quotaCode,
            String txType,
            String sourceType,
            MapSqlParameterSource params
    ) {
        StringBuilder sb = new StringBuilder(" WHERE tenant_id = :tenantId");
        if (customerId != null) {
            sb.append(" AND customer_id = :customerId");
            params.addValue("customerId", customerId);
        }
        if (appCode != null && !appCode.isBlank()) {
            sb.append(" AND app_code = :appCode");
            params.addValue("appCode", appCode);
        }
        if (quotaCode != null && !quotaCode.isBlank()) {
            sb.append(" AND quota_code = :quotaCode");
            params.addValue("quotaCode", quotaCode);
        }
        if (txType != null && !txType.isBlank()) {
            sb.append(" AND tx_type = :txType");
            params.addValue("txType", txType);
        }
        if (sourceType != null && !sourceType.isBlank()) {
            sb.append(" AND source_type = :sourceType");
            params.addValue("sourceType", sourceType);
        }
        appendReadScope(sb, params);
        return sb.toString();
    }

    private static void appendReadScope(StringBuilder sql, MapSqlParameterSource params) {
        Map<String, Object> dsParams = new LinkedHashMap<>();
        TianquanDataScopeSqlHelper.appendNamedReadPredicate(
                sql, dsParams, TianquanDataScopeSqlHelper.SqlColumns.standard(null), "ds"
        );
        if (!dsParams.isEmpty()) {
            params.addValues(dsParams);
        }
    }
}
