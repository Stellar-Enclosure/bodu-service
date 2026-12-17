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
import top.egon.cola.tianshi.bodu.common.BoduConstants;
import top.egon.cola.tianshi.bodu.domain.model.CustomerSubscription;
import top.egon.cola.tianshi.bodu.domain.port.CustomerSubscriptionRepository;

import java.sql.Types;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class JdbcCustomerSubscriptionRepository implements CustomerSubscriptionRepository {

    private static final String SELECT_COLS = """
            SELECT id, tenant_id, customer_id, app_code, plan_code, status, source_type,
                   idempotency_key, started_at, expires_at, note, created_at, updated_at
            FROM bd_customer_subscription
            """;

    private static final RowMapper<CustomerSubscription> ROW_MAPPER = (rs, rowNum) -> CustomerSubscription.builder()
            .id(rs.getLong("id"))
            .tenantId(rs.getLong("tenant_id"))
            .customerId(rs.getLong("customer_id"))
            .appCode(rs.getString("app_code"))
            .planCode(rs.getString("plan_code"))
            .status(rs.getString("status"))
            .sourceType(rs.getString("source_type"))
            .idempotencyKey(rs.getString("idempotency_key"))
            .startedAt(JdbcTimeSupport.getInstant(rs, "started_at"))
            .expiresAt(JdbcTimeSupport.getInstant(rs, "expires_at"))
            .note(rs.getString("note"))
            .createdAt(JdbcTimeSupport.getInstant(rs, "created_at"))
            .updatedAt(JdbcTimeSupport.getInstant(rs, "updated_at"))
            .build();

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public Optional<CustomerSubscription> findByIdempotencyKey(String idempotencyKey) {
        String sql = SELECT_COLS + " WHERE idempotency_key = :key";
        return jdbc.query(sql, new MapSqlParameterSource("key", idempotencyKey), ROW_MAPPER).stream().findFirst();
    }

    @Override
    public List<CustomerSubscription> findActiveByCustomer(long tenantId, long customerId, String appCode, Instant now) {
        String sql = SELECT_COLS + """
                WHERE tenant_id = :tenantId
                  AND customer_id = :customerId
                  AND app_code = :appCode
                  AND status = :status
                  AND (expires_at IS NULL OR expires_at > :now)
                ORDER BY id DESC
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("customerId", customerId)
                .addValue("appCode", appCode)
                .addValue("status", BoduConstants.STATUS_ACTIVE)
                .addValue("now", JdbcTimeSupport.toOffsetDateTime(now), Types.TIMESTAMP_WITH_TIMEZONE);
        return jdbc.query(sql, params, ROW_MAPPER);
    }

    @Override
    public Optional<CustomerSubscription> findActiveByCustomerAndPlanForUpdate(
            long tenantId,
            long customerId,
            String appCode,
            String planCode,
            Instant now
    ) {
        String sql = SELECT_COLS + """
                WHERE tenant_id = :tenantId
                  AND customer_id = :customerId
                  AND app_code = :appCode
                  AND plan_code = :planCode
                  AND status = :status
                  AND (expires_at IS NULL OR expires_at > :now)
                ORDER BY id DESC
                FOR UPDATE
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("customerId", customerId)
                .addValue("appCode", appCode)
                .addValue("planCode", planCode)
                .addValue("status", BoduConstants.STATUS_ACTIVE)
                .addValue("now", JdbcTimeSupport.toOffsetDateTime(now), Types.TIMESTAMP_WITH_TIMEZONE);
        return jdbc.query(sql, params, ROW_MAPPER).stream().findFirst();
    }

    @Override
    public CustomerSubscription insert(CustomerSubscription sub) {
        String sql = """
                INSERT INTO bd_customer_subscription (
                    tenant_id, customer_id, app_code, plan_code, status, source_type,
                    idempotency_key, started_at, expires_at, note, created_at, updated_at,
                    org_id, dept_id, create_user_id
                ) VALUES (
                    :tenantId, :customerId, :appCode, :planCode, :status, :sourceType,
                    :idempotencyKey, :startedAt, :expiresAt, :note, :createdAt, :updatedAt,
                    :orgId, :deptId, :createUserId
                )
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", sub.getTenantId())
                .addValue("customerId", sub.getCustomerId())
                .addValue("appCode", sub.getAppCode())
                .addValue("planCode", sub.getPlanCode())
                .addValue("status", sub.getStatus())
                .addValue("sourceType", sub.getSourceType())
                .addValue("idempotencyKey", sub.getIdempotencyKey())
                .addValue("startedAt", JdbcTimeSupport.toOffsetDateTime(sub.getStartedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("expiresAt", JdbcTimeSupport.toOffsetDateTime(sub.getExpiresAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("note", sub.getNote() != null ? sub.getNote() : "")
                .addValue("createdAt", JdbcTimeSupport.toOffsetDateTime(sub.getCreatedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("updatedAt", JdbcTimeSupport.toOffsetDateTime(sub.getUpdatedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("orgId", TianquanDataScopeContext.currentOrgId())
                .addValue("deptId", TianquanDataScopeContext.currentDeptId())
                .addValue("createUserId", TianquanDataScopeSqlHelper.currentCreateUserId(""));
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(sql, params, keyHolder, new String[]{"id"});
        Number key = keyHolder.getKey();
        if (key != null) {
            sub.setId(key.longValue());
        }
        return sub;
    }

    @Override
    public void updateStatus(long id, String status, Instant updatedAt) {
        String sql = "UPDATE bd_customer_subscription SET status = :status, updated_at = :updatedAt WHERE id = :id";
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("status", status)
                .addValue("updatedAt", JdbcTimeSupport.toOffsetDateTime(updatedAt), Types.TIMESTAMP_WITH_TIMEZONE);
        jdbc.update(sql, params);
    }

    @Override
    public List<CustomerSubscription> queryPage(
            long tenantId,
            Long customerId,
            String appCode,
            String planCode,
            String status,
            String sourceType,
            int offset,
            int limit
    ) {
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId)
                .addValue("offset", offset)
                .addValue("limit", limit);
        String where = buildWhereClause(customerId, appCode, planCode, status, sourceType, params);
        String sql = SELECT_COLS + where + " ORDER BY id DESC LIMIT :limit OFFSET :offset";
        return jdbc.query(sql, params, ROW_MAPPER);
    }

    @Override
    public long countQuery(
            long tenantId,
            Long customerId,
            String appCode,
            String planCode,
            String status,
            String sourceType
    ) {
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId);
        String where = buildWhereClause(customerId, appCode, planCode, status, sourceType, params);
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM bd_customer_subscription " + where,
                params,
                Long.class
        );
        return count != null ? count : 0L;
    }

    @Override
    public long countActivePaidByTenant(long tenantId, String appCodeOrNull, Instant now) {
        StringBuilder sql = new StringBuilder("""
                SELECT COUNT(*)
                FROM bd_customer_subscription
                WHERE tenant_id = :tenantId
                  AND status = :status
                  AND plan_code <> :freePlan
                  AND (expires_at IS NULL OR expires_at > :now)
                """);
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("status", BoduConstants.STATUS_ACTIVE)
                .addValue("freePlan", BoduConstants.PLAN_FREE)
                .addValue("now", JdbcTimeSupport.toOffsetDateTime(now), Types.TIMESTAMP_WITH_TIMEZONE);
        if (appCodeOrNull != null && !appCodeOrNull.isBlank()) {
            sql.append(" AND app_code = :appCode");
            params.addValue("appCode", appCodeOrNull);
        }
        appendReadScope(sql, params);
        Long count = jdbc.queryForObject(sql.toString(), params, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public long countActiveByTenantAndPlan(long tenantId, String planCode, Instant now) {
        StringBuilder sql = new StringBuilder("""
                SELECT COUNT(*)
                FROM bd_customer_subscription
                WHERE tenant_id = :tenantId
                  AND status = :status
                  AND plan_code = :planCode
                  AND (expires_at IS NULL OR expires_at > :now)
                """);
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("status", BoduConstants.STATUS_ACTIVE)
                .addValue("planCode", planCode)
                .addValue("now", JdbcTimeSupport.toOffsetDateTime(now), Types.TIMESTAMP_WITH_TIMEZONE);
        appendReadScope(sql, params);
        Long count = jdbc.queryForObject(sql.toString(), params, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public long countActiveByTenantAndAppAndPlan(long tenantId, String appCode, String planCode, Instant now) {
        StringBuilder sql = new StringBuilder("""
                SELECT COUNT(*)
                FROM bd_customer_subscription
                WHERE tenant_id = :tenantId
                  AND app_code = :appCode
                  AND status = :status
                  AND plan_code = :planCode
                  AND (expires_at IS NULL OR expires_at > :now)
                """);
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("appCode", appCode)
                .addValue("status", BoduConstants.STATUS_ACTIVE)
                .addValue("planCode", planCode)
                .addValue("now", JdbcTimeSupport.toOffsetDateTime(now), Types.TIMESTAMP_WITH_TIMEZONE);
        appendReadScope(sql, params);
        Long count = jdbc.queryForObject(sql.toString(), params, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public long countDistinctActivePaidCustomers(long tenantId, String appCode, Instant now) {
        StringBuilder sql = new StringBuilder("""
                SELECT COUNT(DISTINCT customer_id)
                FROM bd_customer_subscription
                WHERE tenant_id = :tenantId
                  AND app_code = :appCode
                  AND status = :status
                  AND plan_code <> :freePlan
                  AND (expires_at IS NULL OR expires_at > :now)
                """);
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("appCode", appCode)
                .addValue("status", BoduConstants.STATUS_ACTIVE)
                .addValue("freePlan", BoduConstants.PLAN_FREE)
                .addValue("now", JdbcTimeSupport.toOffsetDateTime(now), Types.TIMESTAMP_WITH_TIMEZONE);
        appendReadScope(sql, params);
        Long count = jdbc.queryForObject(sql.toString(), params, Long.class);
        return count != null ? count : 0L;
    }

    private static String buildWhereClause(
            Long customerId,
            String appCode,
            String planCode,
            String status,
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
        if (planCode != null && !planCode.isBlank()) {
            sb.append(" AND plan_code = :planCode");
            params.addValue("planCode", planCode);
        }
        if (status != null && !status.isBlank()) {
            sb.append(" AND status = :status");
            params.addValue("status", status);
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
