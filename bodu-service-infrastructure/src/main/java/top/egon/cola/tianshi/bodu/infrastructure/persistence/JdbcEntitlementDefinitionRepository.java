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
import top.egon.cola.tianshi.bodu.domain.model.EntitlementDefinition;
import top.egon.cola.tianshi.bodu.domain.port.EntitlementDefinitionRepository;

import java.sql.Types;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class JdbcEntitlementDefinitionRepository implements EntitlementDefinitionRepository {

    private static final String SELECT_COLS = """
            SELECT id, tenant_id, app_code, entitlement_code, name_zh, name_en,
                   category, value_type, unit_zh, unit_en, default_value,
                   status, sort_order, created_at, updated_at
            FROM bd_entitlement_definition
            """;

    private static final RowMapper<EntitlementDefinition> ROW_MAPPER = (rs, rowNum) -> EntitlementDefinition.builder()
            .id(rs.getLong("id"))
            .tenantId(rs.getLong("tenant_id"))
            .appCode(rs.getString("app_code"))
            .entitlementCode(rs.getString("entitlement_code"))
            .nameZh(rs.getString("name_zh"))
            .nameEn(rs.getString("name_en"))
            .category(rs.getString("category"))
            .valueType(rs.getString("value_type"))
            .unitZh(rs.getString("unit_zh"))
            .unitEn(rs.getString("unit_en"))
            .defaultValue(rs.getString("default_value"))
            .status(rs.getString("status"))
            .sortOrder(rs.getInt("sort_order"))
            .createdAt(JdbcTimeSupport.getInstant(rs, "created_at"))
            .updatedAt(JdbcTimeSupport.getInstant(rs, "updated_at"))
            .build();

    private final NamedParameterJdbcTemplate jdbc;

    private record ScopeOwner(Long orgId, Long deptId, String createUserId) {
    }

    @Override
    public List<EntitlementDefinition> findAllByTenant(long tenantId, String appCodeOrNull) {
        StringBuilder sql = new StringBuilder(SELECT_COLS)
                .append(" WHERE tenant_id = :tenantId");
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId);
        if (appCodeOrNull != null && !appCodeOrNull.isBlank()) {
            sql.append(" AND app_code = :appCode");
            params.addValue("appCode", appCodeOrNull);
        }
        appendReadScope(sql, params);
        sql.append(" ORDER BY app_code ASC, sort_order ASC, id ASC");
        return jdbc.query(sql.toString(), params, ROW_MAPPER);
    }

    @Override
    public Optional<EntitlementDefinition> findByCode(long tenantId, String appCode, String entitlementCode) {
        String sql = SELECT_COLS + """
                WHERE tenant_id = :tenantId
                  AND app_code = :appCode
                  AND entitlement_code = :entitlementCode
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("appCode", appCode)
                .addValue("entitlementCode", entitlementCode);
        return jdbc.query(sql, params, ROW_MAPPER).stream().findFirst();
    }

    @Override
    public Optional<EntitlementDefinition> findById(long id) {
        String sql = SELECT_COLS + " WHERE id = :id";
        return jdbc.query(sql, new MapSqlParameterSource("id", id), ROW_MAPPER).stream().findFirst();
    }

    @Override
    public EntitlementDefinition insert(EntitlementDefinition def) {
        String sql = """
                INSERT INTO bd_entitlement_definition (
                    tenant_id, app_code, entitlement_code, name_zh, name_en,
                    category, value_type, unit_zh, unit_en, default_value,
                    status, sort_order, created_at, updated_at,
                    org_id, dept_id, create_user_id
                ) VALUES (
                    :tenantId, :appCode, :entitlementCode, :nameZh, :nameEn,
                    :category, :valueType, :unitZh, :unitEn, :defaultValue,
                    :status, :sortOrder, :createdAt, :updatedAt,
                    :orgId, :deptId, :createUserId
                )
                """;
        MapSqlParameterSource params = toParams(def)
                .addValue("orgId", TianquanDataScopeContext.currentOrgId())
                .addValue("deptId", TianquanDataScopeContext.currentDeptId())
                .addValue("createUserId", TianquanDataScopeSqlHelper.currentCreateUserId(""));
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(sql, params, keyHolder, new String[]{"id"});
        Number key = keyHolder.getKey();
        if (key != null) {
            def.setId(key.longValue());
        }
        return def;
    }

    @Override
    public EntitlementDefinition update(EntitlementDefinition def) {
        ScopeOwner owner = loadScopeOwner(def.getId());
        if (owner != null) {
            TianquanDataScopeContext.assertWriteAllowed(owner.orgId(), owner.deptId(), null, owner.createUserId());
        }
        String sql = """
                UPDATE bd_entitlement_definition
                SET name_zh = :nameZh,
                    name_en = :nameEn,
                    category = :category,
                    value_type = :valueType,
                    unit_zh = :unitZh,
                    unit_en = :unitEn,
                    default_value = :defaultValue,
                    status = :status,
                    sort_order = :sortOrder,
                    updated_at = :updatedAt
                WHERE id = :id
                """;
        MapSqlParameterSource params = toParams(def).addValue("id", def.getId());
        jdbc.update(sql, params);
        return def;
    }

    private ScopeOwner loadScopeOwner(long id) {
        List<ScopeOwner> rows = jdbc.query(
                "SELECT org_id, dept_id, create_user_id FROM bd_entitlement_definition WHERE id = :id",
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

    private static MapSqlParameterSource toParams(EntitlementDefinition def) {
        return new MapSqlParameterSource()
                .addValue("tenantId", def.getTenantId())
                .addValue("appCode", def.getAppCode())
                .addValue("entitlementCode", def.getEntitlementCode())
                .addValue("nameZh", def.getNameZh())
                .addValue("nameEn", def.getNameEn())
                .addValue("category", def.getCategory())
                .addValue("valueType", def.getValueType())
                .addValue("unitZh", def.getUnitZh() != null ? def.getUnitZh() : "")
                .addValue("unitEn", def.getUnitEn() != null ? def.getUnitEn() : "")
                .addValue("defaultValue", def.getDefaultValue() != null ? def.getDefaultValue() : "")
                .addValue("status", def.getStatus())
                .addValue("sortOrder", def.getSortOrder())
                .addValue("createdAt", JdbcTimeSupport.toOffsetDateTime(def.getCreatedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("updatedAt", JdbcTimeSupport.toOffsetDateTime(def.getUpdatedAt()), Types.TIMESTAMP_WITH_TIMEZONE);
    }
}
