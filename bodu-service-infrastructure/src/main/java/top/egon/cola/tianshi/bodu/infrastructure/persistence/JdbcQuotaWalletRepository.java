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
import top.egon.cola.tianshi.bodu.common.BoduBizException;
import top.egon.cola.tianshi.bodu.domain.model.QuotaWallet;
import top.egon.cola.tianshi.bodu.domain.port.QuotaWalletRepository;

import java.sql.Types;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class JdbcQuotaWalletRepository implements QuotaWalletRepository {

    private static final String SELECT_COLS = """
            SELECT id, tenant_id, customer_id, app_code, quota_code, periodic_balance,
                   periodic_grant_amount, period_reset_at, permanent_balance, total_consumed,
                   version, updated_at
            FROM bd_quota_wallet
            """;

    private static final RowMapper<QuotaWallet> ROW_MAPPER = (rs, rowNum) -> QuotaWallet.builder()
            .id(rs.getLong("id"))
            .tenantId(rs.getLong("tenant_id"))
            .customerId(rs.getLong("customer_id"))
            .appCode(rs.getString("app_code"))
            .quotaCode(rs.getString("quota_code"))
            .periodicBalance(rs.getLong("periodic_balance"))
            .periodicGrantAmount(rs.getLong("periodic_grant_amount"))
            .periodResetAt(JdbcTimeSupport.getInstant(rs, "period_reset_at"))
            .permanentBalance(rs.getLong("permanent_balance"))
            .totalConsumed(rs.getLong("total_consumed"))
            .version(rs.getInt("version"))
            .updatedAt(JdbcTimeSupport.getInstant(rs, "updated_at"))
            .build();

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public Optional<QuotaWallet> findByCustomerAndCode(long tenantId, long customerId, String appCode, String quotaCode) {
        String sql = SELECT_COLS + """
                WHERE tenant_id = :tenantId
                  AND customer_id = :customerId
                  AND app_code = :appCode
                  AND quota_code = :quotaCode
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("customerId", customerId)
                .addValue("appCode", appCode)
                .addValue("quotaCode", quotaCode);
        return jdbc.query(sql, params, ROW_MAPPER).stream().findFirst();
    }

    @Override
    public Optional<QuotaWallet> findForUpdate(long tenantId, long customerId, String appCode, String quotaCode) {
        String sql = SELECT_COLS + """
                WHERE tenant_id = :tenantId
                  AND customer_id = :customerId
                  AND app_code = :appCode
                  AND quota_code = :quotaCode
                FOR UPDATE
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("customerId", customerId)
                .addValue("appCode", appCode)
                .addValue("quotaCode", quotaCode);
        return jdbc.query(sql, params, ROW_MAPPER).stream().findFirst();
    }

    @Override
    public List<QuotaWallet> findByCustomer(long tenantId, long customerId, String appCode) {
        String sql = SELECT_COLS + """
                WHERE tenant_id = :tenantId
                  AND customer_id = :customerId
                  AND app_code = :appCode
                ORDER BY id ASC
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("customerId", customerId)
                .addValue("appCode", appCode);
        return jdbc.query(sql, params, ROW_MAPPER);
    }

    @Override
    public QuotaWallet insert(QuotaWallet wallet) {
        String sql = """
                INSERT INTO bd_quota_wallet (
                    tenant_id, customer_id, app_code, quota_code, periodic_balance,
                    periodic_grant_amount, period_reset_at, permanent_balance,
                    total_consumed, version, updated_at,
                    org_id, dept_id, create_user_id
                ) VALUES (
                    :tenantId, :customerId, :appCode, :quotaCode, :periodicBalance,
                    :periodicGrantAmount, :periodResetAt, :permanentBalance,
                    :totalConsumed, :version, :updatedAt,
                    :orgId, :deptId, :createUserId
                )
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", wallet.getTenantId())
                .addValue("customerId", wallet.getCustomerId())
                .addValue("appCode", wallet.getAppCode())
                .addValue("quotaCode", wallet.getQuotaCode())
                .addValue("periodicBalance", wallet.getPeriodicBalance())
                .addValue("periodicGrantAmount", wallet.getPeriodicGrantAmount())
                .addValue("periodResetAt", JdbcTimeSupport.toOffsetDateTime(wallet.getPeriodResetAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("permanentBalance", wallet.getPermanentBalance())
                .addValue("totalConsumed", wallet.getTotalConsumed())
                .addValue("version", wallet.getVersion())
                .addValue("updatedAt", JdbcTimeSupport.toOffsetDateTime(wallet.getUpdatedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("orgId", TianquanDataScopeContext.currentOrgId())
                .addValue("deptId", TianquanDataScopeContext.currentDeptId())
                .addValue("createUserId", TianquanDataScopeSqlHelper.currentCreateUserId(""));
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(sql, params, keyHolder, new String[]{"id"});
        Number key = keyHolder.getKey();
        if (key != null) {
            wallet.setId(key.longValue());
        }
        return wallet;
    }

    @Override
    public void update(QuotaWallet wallet) {
        String sql = """
                UPDATE bd_quota_wallet
                SET periodic_balance = :periodicBalance,
                    periodic_grant_amount = :periodicGrantAmount,
                    period_reset_at = :periodResetAt,
                    permanent_balance = :permanentBalance,
                    total_consumed = :totalConsumed,
                    version = version + 1,
                    updated_at = :updatedAt
                WHERE id = :id AND version = :version
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", wallet.getId())
                .addValue("version", wallet.getVersion())
                .addValue("periodicBalance", wallet.getPeriodicBalance())
                .addValue("periodicGrantAmount", wallet.getPeriodicGrantAmount())
                .addValue("periodResetAt", JdbcTimeSupport.toOffsetDateTime(wallet.getPeriodResetAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("permanentBalance", wallet.getPermanentBalance())
                .addValue("totalConsumed", wallet.getTotalConsumed())
                .addValue("updatedAt", JdbcTimeSupport.toOffsetDateTime(wallet.getUpdatedAt()), Types.TIMESTAMP_WITH_TIMEZONE);
        int affected = jdbc.update(sql, params);
        if (affected != 1) {
            throw BoduBizException.conflict(
                    "WALLET_CONCURRENT_CONFLICT",
                    "配额钱包并发更新冲突，请重试",
                    "Quota wallet concurrent update conflict, please retry"
            );
        }
        wallet.setVersion(wallet.getVersion() + 1);
    }

    @Override
    public List<QuotaWallet> queryPage(
            long tenantId,
            Long customerId,
            String appCode,
            String quotaCode,
            int offset,
            int limit
    ) {
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId)
                .addValue("offset", offset)
                .addValue("limit", limit);
        String where = buildWhereClause(customerId, appCode, quotaCode, params);
        String sql = SELECT_COLS + where + " ORDER BY updated_at DESC, id DESC LIMIT :limit OFFSET :offset";
        return jdbc.query(sql, params, ROW_MAPPER);
    }

    @Override
    public long countQuery(long tenantId, Long customerId, String appCode, String quotaCode) {
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId);
        String where = buildWhereClause(customerId, appCode, quotaCode, params);
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM bd_quota_wallet " + where,
                params,
                Long.class
        );
        return count != null ? count : 0L;
    }

    @Override
    public long countByTenant(long tenantId) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM bd_quota_wallet WHERE tenant_id = :tenantId");
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId);
        appendReadScope(sql, params);
        Long count = jdbc.queryForObject(sql.toString(), params, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public long countByTenantAndApp(long tenantId, String appCode) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM bd_quota_wallet WHERE tenant_id = :tenantId AND app_code = :appCode");
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId).addValue("appCode", appCode);
        appendReadScope(sql, params);
        Long count = jdbc.queryForObject(sql.toString(), params, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public long sumTotalConsumedByTenant(long tenantId, String appCodeOrNull) {
        StringBuilder sql = new StringBuilder("SELECT COALESCE(SUM(total_consumed), 0) FROM bd_quota_wallet WHERE tenant_id = :tenantId");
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
