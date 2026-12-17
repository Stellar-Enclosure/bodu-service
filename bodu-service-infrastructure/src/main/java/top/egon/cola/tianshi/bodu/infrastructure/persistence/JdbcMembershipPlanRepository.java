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
import top.egon.cola.tianshi.bodu.domain.model.MembershipPlan;
import top.egon.cola.tianshi.bodu.domain.port.MembershipPlanRepository;

import java.sql.Types;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class JdbcMembershipPlanRepository implements MembershipPlanRepository {

    private static final String SELECT_COLS = """
            SELECT id, tenant_id, app_code, plan_code, name_zh, name_en, member_type,
                   tier_level, billing_cycle, price_cents, currency, edu_only,
                   monthly_ai_credits, max_online_devices, features_json, description,
                   status, sort_order, created_at, updated_at
            FROM bd_membership_plan
            """;

    private static final RowMapper<MembershipPlan> ROW_MAPPER = (rs, rowNum) -> MembershipPlan.builder()
            .id(rs.getLong("id"))
            .tenantId(rs.getLong("tenant_id"))
            .appCode(rs.getString("app_code"))
            .planCode(rs.getString("plan_code"))
            .nameZh(rs.getString("name_zh"))
            .nameEn(rs.getString("name_en"))
            .memberType(rs.getString("member_type"))
            .tierLevel(rs.getInt("tier_level"))
            .billingCycle(rs.getString("billing_cycle"))
            .priceCents(rs.getInt("price_cents"))
            .currency(rs.getString("currency"))
            .eduOnly(rs.getBoolean("edu_only"))
            .monthlyAiCredits(rs.getLong("monthly_ai_credits"))
            .maxOnlineDevices(rs.getInt("max_online_devices"))
            .featuresJson(rs.getString("features_json"))
            .description(rs.getString("description"))
            .status(rs.getString("status"))
            .sortOrder(rs.getInt("sort_order"))
            .createdAt(JdbcTimeSupport.getInstant(rs, "created_at"))
            .updatedAt(JdbcTimeSupport.getInstant(rs, "updated_at"))
            .build();

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public List<MembershipPlan> findByTenantAndApp(long tenantId, String appCode, boolean activeOnly) {
        StringBuilder sql = new StringBuilder(SELECT_COLS)
                .append(" WHERE tenant_id = :tenantId AND app_code = :appCode");
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("appCode", appCode);
        if (activeOnly) {
            sql.append(" AND status = :status");
            params.addValue("status", BoduConstants.STATUS_ACTIVE);
        }
        sql.append(" ORDER BY sort_order ASC, tier_level ASC, id ASC");
        return jdbc.query(sql.toString(), params, ROW_MAPPER);
    }

    private record ScopeOwner(Long orgId, Long deptId, String createUserId) {
    }

    @Override
    public List<MembershipPlan> findAllByTenant(long tenantId, String appCodeOrNull) {
        StringBuilder sql = new StringBuilder(SELECT_COLS)
                .append(" WHERE tenant_id = :tenantId");
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId);
        if (appCodeOrNull != null && !appCodeOrNull.isBlank()) {
            sql.append(" AND app_code = :appCode");
            params.addValue("appCode", appCodeOrNull);
        }
        appendReadScope(sql, params);
        sql.append(" ORDER BY app_code ASC, sort_order ASC, tier_level ASC, id ASC");
        return jdbc.query(sql.toString(), params, ROW_MAPPER);
    }

    @Override
    public Optional<MembershipPlan> findByCode(long tenantId, String appCode, String planCode) {
        String sql = SELECT_COLS + " WHERE tenant_id = :tenantId AND app_code = :appCode AND plan_code = :planCode";
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("appCode", appCode)
                .addValue("planCode", planCode);
        return jdbc.query(sql, params, ROW_MAPPER).stream().findFirst();
    }

    @Override
    public Optional<MembershipPlan> findById(long id) {
        String sql = SELECT_COLS + " WHERE id = :id";
        return jdbc.query(sql, new MapSqlParameterSource("id", id), ROW_MAPPER).stream().findFirst();
    }

    @Override
    public MembershipPlan insert(MembershipPlan plan) {
        String sql = """
                INSERT INTO bd_membership_plan (
                    tenant_id, app_code, plan_code, name_zh, name_en, member_type, tier_level, billing_cycle,
                    price_cents, currency, edu_only, monthly_ai_credits, max_online_devices,
                    features_json, description, status, sort_order, created_at, updated_at,
                    org_id, dept_id, create_user_id
                ) VALUES (
                    :tenantId, :appCode, :planCode, :nameZh, :nameEn, :memberType, :tierLevel, :billingCycle,
                    :priceCents, :currency, :eduOnly, :monthlyAiCredits, :maxOnlineDevices,
                    :featuresJson, :description, :status, :sortOrder, :createdAt, :updatedAt,
                    :orgId, :deptId, :createUserId
                )
                """;
        MapSqlParameterSource params = toParams(plan)
                .addValue("orgId", TianquanDataScopeContext.currentOrgId())
                .addValue("deptId", TianquanDataScopeContext.currentDeptId())
                .addValue("createUserId", TianquanDataScopeSqlHelper.currentCreateUserId(""));
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(sql, params, keyHolder, new String[]{"id"});
        Number key = keyHolder.getKey();
        if (key != null) {
            plan.setId(key.longValue());
        }
        return plan;
    }

    @Override
    public MembershipPlan update(MembershipPlan plan) {
        ScopeOwner owner = loadScopeOwner(plan.getId());
        if (owner != null) {
            TianquanDataScopeContext.assertWriteAllowed(owner.orgId(), owner.deptId(), null, owner.createUserId());
        }
        String sql = """
                UPDATE bd_membership_plan
                SET name_zh = :nameZh,
                    name_en = :nameEn,
                    member_type = :memberType,
                    tier_level = :tierLevel,
                    billing_cycle = :billingCycle,
                    price_cents = :priceCents,
                    currency = :currency,
                    edu_only = :eduOnly,
                    monthly_ai_credits = :monthlyAiCredits,
                    max_online_devices = :maxOnlineDevices,
                    features_json = :featuresJson,
                    description = :description,
                    status = :status,
                    sort_order = :sortOrder,
                    updated_at = :updatedAt
                WHERE id = :id
                """;
        MapSqlParameterSource params = toParams(plan).addValue("id", plan.getId());
        jdbc.update(sql, params);
        return plan;
    }

    @Override
    public long countByTenant(long tenantId) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM bd_membership_plan WHERE tenant_id = :tenantId");
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId);
        appendReadScope(sql, params);
        Long count = jdbc.queryForObject(sql.toString(), params, Long.class);
        return count != null ? count : 0L;
    }

    private ScopeOwner loadScopeOwner(long id) {
        List<ScopeOwner> rows = jdbc.query(
                "SELECT org_id, dept_id, create_user_id FROM bd_membership_plan WHERE id = :id",
                new MapSqlParameterSource("id", id),
                (rs, rowNum) -> new ScopeOwner(rs.getLong("org_id"), rs.getLong("dept_id"), rs.getString("create_user_id"))
        );
        return rows.isEmpty() ? null : rows.getFirst();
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

    private static MapSqlParameterSource toParams(MembershipPlan plan) {
        return new MapSqlParameterSource()
                .addValue("tenantId", plan.getTenantId())
                .addValue("appCode", plan.getAppCode())
                .addValue("planCode", plan.getPlanCode())
                .addValue("nameZh", plan.getNameZh())
                .addValue("nameEn", plan.getNameEn())
                .addValue("memberType", plan.getMemberType() != null ? plan.getMemberType() : BoduConstants.MEMBER_INDIVIDUAL)
                .addValue("tierLevel", plan.getTierLevel())
                .addValue("billingCycle", plan.getBillingCycle())
                .addValue("priceCents", plan.getPriceCents())
                .addValue("currency", plan.getCurrency())
                .addValue("eduOnly", plan.isEduOnly())
                .addValue("monthlyAiCredits", plan.getMonthlyAiCredits())
                .addValue("maxOnlineDevices", plan.getMaxOnlineDevices())
                .addValue("featuresJson", plan.getFeaturesJson())
                .addValue("description", plan.getDescription() != null ? plan.getDescription() : "")
                .addValue("status", plan.getStatus())
                .addValue("sortOrder", plan.getSortOrder())
                .addValue("createdAt", JdbcTimeSupport.toOffsetDateTime(plan.getCreatedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("updatedAt", JdbcTimeSupport.toOffsetDateTime(plan.getUpdatedAt()), Types.TIMESTAMP_WITH_TIMEZONE);
    }
}
