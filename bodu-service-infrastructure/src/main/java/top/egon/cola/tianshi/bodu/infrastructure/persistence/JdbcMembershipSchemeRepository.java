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
import top.egon.cola.tianshi.bodu.domain.model.MembershipScheme;
import top.egon.cola.tianshi.bodu.domain.port.MembershipSchemeRepository;

import java.sql.Types;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class JdbcMembershipSchemeRepository implements MembershipSchemeRepository {

    private static final String SELECT_COLS = """
            SELECT id, tenant_id, app_code, name_zh, name_en, scheme_type,
                   primary_quota_code, description, status, sort_order, created_at, updated_at
            FROM bd_membership_scheme
            """;

    private static final RowMapper<MembershipScheme> ROW_MAPPER = (rs, rowNum) -> MembershipScheme.builder()
            .id(rs.getLong("id"))
            .tenantId(rs.getLong("tenant_id"))
            .appCode(rs.getString("app_code"))
            .nameZh(rs.getString("name_zh"))
            .nameEn(rs.getString("name_en"))
            .schemeType(rs.getString("scheme_type"))
            .primaryQuotaCode(rs.getString("primary_quota_code"))
            .description(rs.getString("description"))
            .status(rs.getString("status"))
            .sortOrder(rs.getInt("sort_order"))
            .createdAt(JdbcTimeSupport.getInstant(rs, "created_at"))
            .updatedAt(JdbcTimeSupport.getInstant(rs, "updated_at"))
            .build();

    private final NamedParameterJdbcTemplate jdbc;

    private record ScopeOwner(Long orgId, Long deptId, String createUserId) {
    }

    @Override
    public List<MembershipScheme> findAllByTenant(long tenantId) {
        StringBuilder sql = new StringBuilder(SELECT_COLS)
                .append(" WHERE tenant_id = :tenantId");
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId);
        appendReadScope(sql, params);
        sql.append(" ORDER BY sort_order ASC, id ASC");
        return jdbc.query(sql.toString(), params, ROW_MAPPER);
    }

    @Override
    public Optional<MembershipScheme> findByCode(long tenantId, String appCode) {
        String sql = SELECT_COLS + " WHERE tenant_id = :tenantId AND app_code = :appCode";
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("appCode", appCode);
        return jdbc.query(sql, params, ROW_MAPPER).stream().findFirst();
    }

    @Override
    public Optional<MembershipScheme> findById(long id) {
        String sql = SELECT_COLS + " WHERE id = :id";
        return jdbc.query(sql, new MapSqlParameterSource("id", id), ROW_MAPPER).stream().findFirst();
    }

    @Override
    public MembershipScheme insert(MembershipScheme scheme) {
        String sql = """
                INSERT INTO bd_membership_scheme (
                    tenant_id, app_code, name_zh, name_en, scheme_type,
                    primary_quota_code, description, status, sort_order,
                    created_at, updated_at, org_id, dept_id, create_user_id
                ) VALUES (
                    :tenantId, :appCode, :nameZh, :nameEn, :schemeType,
                    :primaryQuotaCode, :description, :status, :sortOrder,
                    :createdAt, :updatedAt, :orgId, :deptId, :createUserId
                )
                """;
        MapSqlParameterSource params = toParams(scheme)
                .addValue("orgId", TianquanDataScopeContext.currentOrgId())
                .addValue("deptId", TianquanDataScopeContext.currentDeptId())
                .addValue("createUserId", TianquanDataScopeSqlHelper.currentCreateUserId(""));
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(sql, params, keyHolder, new String[]{"id"});
        Number key = keyHolder.getKey();
        if (key != null) {
            scheme.setId(key.longValue());
        }
        return scheme;
    }

    @Override
    public MembershipScheme update(MembershipScheme scheme) {
        ScopeOwner owner = loadScopeOwner(scheme.getId());
        if (owner != null) {
            TianquanDataScopeContext.assertWriteAllowed(owner.orgId(), owner.deptId(), null, owner.createUserId());
        }
        String sql = """
                UPDATE bd_membership_scheme
                SET name_zh = :nameZh,
                    name_en = :nameEn,
                    scheme_type = :schemeType,
                    primary_quota_code = :primaryQuotaCode,
                    description = :description,
                    status = :status,
                    sort_order = :sortOrder,
                    updated_at = :updatedAt
                WHERE id = :id
                """;
        MapSqlParameterSource params = toParams(scheme).addValue("id", scheme.getId());
        jdbc.update(sql, params);
        return scheme;
    }

    private ScopeOwner loadScopeOwner(long id) {
        List<ScopeOwner> rows = jdbc.query(
                "SELECT org_id, dept_id, create_user_id FROM bd_membership_scheme WHERE id = :id",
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

    private static MapSqlParameterSource toParams(MembershipScheme scheme) {
        return new MapSqlParameterSource()
                .addValue("tenantId", scheme.getTenantId())
                .addValue("appCode", scheme.getAppCode())
                .addValue("nameZh", scheme.getNameZh())
                .addValue("nameEn", scheme.getNameEn())
                .addValue("schemeType", scheme.getSchemeType())
                .addValue("primaryQuotaCode", scheme.getPrimaryQuotaCode())
                .addValue("description", scheme.getDescription() != null ? scheme.getDescription() : "")
                .addValue("status", scheme.getStatus())
                .addValue("sortOrder", scheme.getSortOrder())
                .addValue("createdAt", JdbcTimeSupport.toOffsetDateTime(scheme.getCreatedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("updatedAt", JdbcTimeSupport.toOffsetDateTime(scheme.getUpdatedAt()), Types.TIMESTAMP_WITH_TIMEZONE);
    }
}
