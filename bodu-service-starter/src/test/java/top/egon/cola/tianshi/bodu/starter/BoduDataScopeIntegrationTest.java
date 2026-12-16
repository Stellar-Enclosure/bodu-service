package top.egon.cola.tianshi.bodu.starter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.TianquanSessionRecordVO;
import top.egon.cola.platform.tianquan.auth.starter.TianquanSessionStore;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanCompiledScopeVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeProvider;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanMeDataScopeVO;
import top.egon.cola.tianshi.bodu.infrastructure.auth.ZongrenJwksKeySource;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "tianquan.auth.data-scope.fail-closed=true",
        "spring.datasource.url=jdbc:h2:mem:bodu_datascope_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(BoduDataScopeIntegrationTest.TestConfig.class)
class BoduDataScopeIntegrationTest {

    private static final KeyPair ZONGREN_RSA = generateRsaKeyPair();
    private static final KeyPair TIANQUAN_RSA = generateRsaKeyPair();
    private static final String ZONGREN_KID = "bodu-ds-zr-kid";
    private static final String TIANQUAN_KID = "bodu-ds-tq-kid";
    private static final Map<String, TianquanMeDataScopeVO> TOKEN_SCOPES = new ConcurrentHashMap<>();

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean("zongrenJwksKeySource")
        ZongrenJwksKeySource zongrenJwksKeySource() {
            return () -> Map.of(ZONGREN_KID, (RSAPublicKey) ZONGREN_RSA.getPublic());
        }

        @Bean("tianquanJwksKeySource")
        TianquanJwtVerifier.JwksKeySource tianquanJwksKeySource() {
            return () -> Map.of(TIANQUAN_KID, (RSAPublicKey) TIANQUAN_RSA.getPublic());
        }

        @Bean
        @Primary
        TianquanDataScopeProvider testDataScopeProvider() {
            return (rawBearerToken, appCode) -> Optional.ofNullable(TOKEN_SCOPES.get(rawBearerToken));
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TianquanSessionStore tianquanSessionStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void resetScopes() {
        TOKEN_SCOPES.clear();
    }

    @Test
    void enforcesDeptAndSubScopeWriteChecksMissingActionFailClosedAndLeavesAppPlaneUntouched() throws Exception {
        // Seed Dept A (101), SubDept A1 (102), and Dept B (201) plans, subscriptions, wallets, and ledger rows
        jdbcTemplate.update("""
                INSERT INTO bd_membership_plan (
                    tenant_id, app_code, plan_code, name_zh, name_en, tier_level, billing_cycle,
                    price_cents, currency, edu_only, monthly_ai_credits, max_online_devices,
                    features_json, status, sort_order, org_id, dept_id, create_user_id
                ) VALUES
                (1, 'smart-reader', 'DS_PLAN_A', '部门A套餐', 'Dept A Plan', 50, 'MONTHLY', 1000, 'CNY', FALSE, 200, 3, '{}', 'ACTIVE', 50, 10, 101, 'seed_a'),
                (1, 'smart-reader', 'DS_PLAN_A1', '子部门A1套餐', 'SubDept A1 Plan', 51, 'MONTHLY', 1200, 'CNY', FALSE, 250, 3, '{}', 'ACTIVE', 51, 10, 102, 'seed_a1'),
                (1, 'smart-reader', 'DS_PLAN_B', '部门B套餐', 'Dept B Plan', 52, 'MONTHLY', 1500, 'CNY', FALSE, 300, 3, '{}', 'ACTIVE', 52, 10, 201, 'seed_b')
                """);
        Long planA1Id = jdbcTemplate.queryForObject("SELECT id FROM bd_membership_plan WHERE plan_code = 'DS_PLAN_A1'", Long.class);
        Long planBId = jdbcTemplate.queryForObject("SELECT id FROM bd_membership_plan WHERE plan_code = 'DS_PLAN_B'", Long.class);

        Timestamp futureExp = Timestamp.from(Instant.now().plus(30, ChronoUnit.DAYS));
        jdbcTemplate.update("""
                INSERT INTO bd_customer_subscription (
                    tenant_id, customer_id, app_code, plan_code, status, source_type,
                    idempotency_key, expires_at, note, org_id, dept_id, create_user_id
                ) VALUES
                (1, 700101, 'smart-reader', 'PRO_MONTHLY', 'ACTIVE', 'ADMIN_MANUAL', 'ds-sub-a', ?, 'dept A', 10, 101, 'seed_a'),
                (1, 700102, 'smart-reader', 'PRO_MONTHLY', 'ACTIVE', 'ADMIN_MANUAL', 'ds-sub-a1', ?, 'subdept A1', 10, 102, 'seed_a1'),
                (1, 700201, 'smart-reader', 'PRO_MONTHLY', 'ACTIVE', 'ADMIN_MANUAL', 'ds-sub-b', ?, 'dept B', 10, 201, 'seed_b')
                """, futureExp, futureExp, futureExp);

        jdbcTemplate.update("""
                INSERT INTO bd_quota_wallet (
                    tenant_id, customer_id, app_code, quota_code, periodic_balance,
                    periodic_grant_amount, period_reset_at, permanent_balance, total_consumed,
                    version, org_id, dept_id, create_user_id
                ) VALUES
                (1, 700101, 'smart-reader', 'AI_CREDITS', 100, 100, ?, 10, 0, 0, 10, 101, 'seed_a'),
                (1, 700102, 'smart-reader', 'AI_CREDITS', 100, 100, ?, 20, 0, 0, 10, 102, 'seed_a1'),
                (1, 700201, 'smart-reader', 'AI_CREDITS', 100, 100, ?, 30, 0, 0, 10, 201, 'seed_b')
                """, futureExp, futureExp, futureExp);

        jdbcTemplate.update("""
                INSERT INTO bd_quota_ledger (
                    tenant_id, customer_id, app_code, quota_code, tx_type,
                    periodic_delta, permanent_delta, periodic_after, permanent_after,
                    source_type, idempotency_key, note, org_id, dept_id, create_user_id
                ) VALUES
                (1, 700101, 'smart-reader', 'AI_CREDITS', 'GRANT_PERMANENT', 0, 10, 100, 10, 'ADMIN_MANUAL', 'ds-led-a', 'dept A', 10, 101, 'seed_a'),
                (1, 700102, 'smart-reader', 'AI_CREDITS', 'GRANT_PERMANENT', 0, 20, 100, 20, 'ADMIN_MANUAL', 'ds-led-a1', 'subdept A1', 10, 102, 'seed_a1'),
                (1, 700201, 'smart-reader', 'AI_CREDITS', 'GRANT_PERMANENT', 0, 30, 100, 30, 'ADMIN_MANUAL', 'ds-led-b', 'dept B', 10, 201, 'seed_b')
                """);

        TianquanCompiledScopeVO deptAndSubA = TianquanCompiledScopeVO.of(
                "DEPT_AND_SUB", false, false, List.of(), List.of(101L, 102L)
        );
        String deptAMgrJwt = issueStaffToken(1L, 501L, "bodu_dept_a", false);
        TOKEN_SCOPES.put(deptAMgrJwt, new TianquanMeDataScopeVO(
                1L, "control", false, false, 501L, 501L, "bodu_dept_a", "Dept A Mgr",
                10L, 101L, List.of(), List.of(10L), List.of(101L),
                Set.of("DEPT_MGR"), Set.of("bodu"),
                Set.of("bodu.page.overview", "bodu.page.plans", "bodu.page.subscriptions", "bodu.page.quotas"),
                Set.of("bodu:plan:write", "bodu:subscription:grant", "bodu:quota:credit"),
                Map.of(
                        "bodu.page.overview", deptAndSubA,
                        "bodu.page.plans", deptAndSubA,
                        "bodu.page.subscriptions", deptAndSubA,
                        "bodu.page.quotas", deptAndSubA
                ),
                Map.of(
                        "bodu:plan:write", deptAndSubA,
                        "bodu:subscription:grant", deptAndSubA,
                        "bodu:quota:credit", deptAndSubA
                )
        ));

        String readOnlyJwt = issueStaffToken(1L, 502L, "bodu_viewer", false);
        TOKEN_SCOPES.put(readOnlyJwt, new TianquanMeDataScopeVO(
                1L, "control", false, false, 502L, 502L, "bodu_viewer", "Viewer",
                10L, 101L, List.of(), List.of(10L), List.of(101L),
                Set.of("VIEWER"), Set.of("bodu"),
                Set.of("bodu.page.plans"),
                Set.of(), // missing bodu:plan:write and bodu.page.quotas
                Map.of("bodu.page.plans", deptAndSubA),
                Map.of()
        ));

        String superAdminJwt = issueStaffToken(1L, 1L, "super.admin", true);
        TOKEN_SCOPES.put(superAdminJwt, new TianquanMeDataScopeVO(
                1L, "control", true, false, 1L, 1L, "super.admin", "Super Admin",
                10L, 100L, List.of(), List.of(), List.of(),
                Set.of("SYSTEM_SUPER_ADMIN"), Set.of("bodu"),
                Set.of(), Set.of(), Map.of(), Map.of()
        ));

        // 1. DEPT_AND_SUB sees Dept A + SubDept A1 plans, subscriptions, quotas, ledger, NOT Dept B
        MvcResult plansRes = mockMvc.perform(get("/api/v1/bodu/admin/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt))
                .andExpect(status().isOk())
                .andReturn();
        List<String> visiblePlans = extractArrayField(plansRes, "data", "planCode");
        assertThat(visiblePlans).contains("DS_PLAN_A", "DS_PLAN_A1");
        assertThat(visiblePlans).doesNotContain("DS_PLAN_B");

        MvcResult subsRes = mockMvc.perform(get("/api/v1/bodu/admin/subscriptions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt))
                .andExpect(status().isOk())
                .andReturn();
        List<String> visibleSubs = extractPageItemsField(subsRes, "idempotencyKey");
        assertThat(visibleSubs).contains("ds-sub-a", "ds-sub-a1");
        assertThat(visibleSubs).doesNotContain("ds-sub-b");

        MvcResult walletsRes = mockMvc.perform(get("/api/v1/bodu/admin/quotas")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt))
                .andExpect(status().isOk())
                .andReturn();
        List<String> visibleWallets = extractPageItemsField(walletsRes, "customerId");
        assertThat(visibleWallets).contains("700101", "700102");
        assertThat(visibleWallets).doesNotContain("700201");

        MvcResult ledgerRes = mockMvc.perform(get("/api/v1/bodu/admin/quotas/ledger")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt))
                .andExpect(status().isOk())
                .andReturn();
        List<String> visibleLedger = extractPageItemsField(ledgerRes, "idempotencyKey");
        assertThat(visibleLedger).contains("ds-led-a", "ds-led-a1");
        assertThat(visibleLedger).doesNotContain("ds-led-b");

        // 2. DEPT_AND_SUB editing Dept B plan -> HTTP 403!
        mockMvc.perform(put("/api/v1/bodu/admin/plans/" + planBId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "planCode", "DS_PLAN_B",
                                "nameZh", "越权修改",
                                "nameEn", "Forbidden Edit",
                                "billingCycle", "MONTHLY"
                        ))))
                .andExpect(status().isForbidden());

        // 3. DEPT_AND_SUB editing SubDept A1 plan -> HTTP 200
        mockMvc.perform(put("/api/v1/bodu/admin/plans/" + planA1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "planCode", "DS_PLAN_A1",
                                "nameZh", "子部门A1已更新",
                                "nameEn", "SubDept A1 Updated",
                                "billingCycle", "MONTHLY"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nameEn").value("SubDept A1 Updated"));

        // 4. Admin creates plan, grants subscription, credits quota -> stamped with (orgId=10, deptId=101, createUserId=bodu_dept_a)
        MvcResult createdPlanRes = mockMvc.perform(post("/api/v1/bodu/admin/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "planCode", "DS_PLAN_NEW_A",
                                "nameZh", "部门A新套餐",
                                "nameEn", "Dept A New Plan",
                                "billingCycle", "MONTHLY"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long newPlanId = mapper.readTree(createdPlanRes.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data").path("id").asLong();
        Map<String, Object> planStamp = jdbcTemplate.queryForMap(
                "SELECT org_id, dept_id, create_user_id FROM bd_membership_plan WHERE id = ?", newPlanId
        );
        assertThat(((Number) planStamp.get("org_id")).longValue()).isEqualTo(10L);
        assertThat(((Number) planStamp.get("dept_id")).longValue()).isEqualTo(101L);
        assertThat(planStamp.get("create_user_id")).isEqualTo("bodu_dept_a");

        mockMvc.perform(post("/api/v1/bodu/admin/subscriptions/grant")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "customerId", 700999L,
                                "planCode", "SCHOLAR",
                                "durationDays", 30,
                                "idempotencyKey", "ds-grant-700999"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activePlanCode").value("SCHOLAR"));
        Map<String, Object> subStamp = jdbcTemplate.queryForMap(
                "SELECT org_id, dept_id, create_user_id FROM bd_customer_subscription WHERE idempotency_key = 'ds-grant-700999'"
        );
        assertThat(((Number) subStamp.get("org_id")).longValue()).isEqualTo(10L);
        assertThat(((Number) subStamp.get("dept_id")).longValue()).isEqualTo(101L);
        assertThat(subStamp.get("create_user_id")).isEqualTo("bodu_dept_a");

        mockMvc.perform(post("/api/v1/bodu/admin/quotas/credit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "customerId", 700999L,
                                "amount", 120,
                                "bucket", "PERMANENT",
                                "idempotencyKey", "ds-credit-700999"
                        ))))
                .andExpect(status().isOk());
        Map<String, Object> ledStamp = jdbcTemplate.queryForMap(
                "SELECT org_id, dept_id, create_user_id FROM bd_quota_ledger WHERE idempotency_key = 'ds-credit-700999'"
        );
        assertThat(((Number) ledStamp.get("org_id")).longValue()).isEqualTo(10L);
        assertThat(((Number) ledStamp.get("dept_id")).longValue()).isEqualTo(101L);
        assertThat(ledStamp.get("create_user_id")).isEqualTo("bodu_dept_a");

        // 5. Actor missing action bodu:plan:write gets HTTP 403 on POST, while GET /plans returns 200; missing menu -> 403
        mockMvc.perform(get("/api/v1/bodu/admin/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readOnlyJwt))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/bodu/admin/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readOnlyJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "planCode", "DS_PLAN_DENIED",
                                "nameZh", "无权创建",
                                "nameEn", "Denied Plan",
                                "billingCycle", "MONTHLY"
                        ))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/bodu/admin/quotas")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readOnlyJwt))
                .andExpect(status().isForbidden());

        // 6. Fail-closed: unresolved staff DataScope -> HTTP 403
        String unresolvedJwt = issueStaffToken(1L, 999L, "unknown.staff", false);
        mockMvc.perform(get("/api/v1/bodu/admin/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + unresolvedJwt))
                .andExpect(status().isForbidden());

        // 7. superAdmin / ALL sees ALL rows (Dept A, SubDept A1, Dept B, and seeded catalog plans)
        MvcResult superPlansRes = mockMvc.perform(get("/api/v1/bodu/admin/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminJwt))
                .andExpect(status().isOk())
                .andReturn();
        List<String> superPlans = extractArrayField(superPlansRes, "data", "planCode");
        assertThat(superPlans).contains("FREE", "SCHOLAR", "DS_PLAN_A", "DS_PLAN_A1", "DS_PLAN_B", "DS_PLAN_NEW_A");

        // 8. C-end /app/** endpoints remain completely unaffected by ToB Staff DataScope!
        String customerToken = issueCustomerToken(1L, 700999L, "toc.bodu@example.com", false);
        mockMvc.perform(get("/api/v1/bodu/app/plans")
                        .param("appCode", "smart-reader")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(4)));

        mockMvc.perform(get("/api/v1/bodu/app/entitlements/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activePlanCode").value("SCHOLAR"));
    }

    private List<String> extractArrayField(MvcResult result, String rootField, String itemField) throws Exception {
        JsonNode arr = mapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).path(rootField);
        List<String> out = new ArrayList<>();
        arr.forEach(n -> out.add(n.path(itemField).asText()));
        return out;
    }

    private List<String> extractPageItemsField(MvcResult result, String itemField) throws Exception {
        JsonNode arr = mapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data").path("items");
        List<String> out = new ArrayList<>();
        arr.forEach(n -> out.add(n.path(itemField).asText()));
        return out;
    }

    private String issueCustomerToken(long tid, long cid, String email, boolean edu) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer("https://zongren.stellar.internal")
                .audience(List.of("stellar-toc"))
                .subject(String.valueOf(cid))
                .jwtID("zr-at-" + UUID.randomUUID())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(900)))
                .claim("sub_type", "CUSTOMER")
                .claim("token_use", "access")
                .claim("tid", tid)
                .claim("cid", cid)
                .claim("email", email)
                .claim("edu", edu)
                .claim("app", "smart-reader")
                .claim("ch", "desktop")
                .claim("did", "macbook-pro")
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(ZONGREN_KID).type(JOSEObjectType.JWT).build(),
                claims
        );
        jwt.sign(new RSASSASigner((RSAPrivateKey) ZONGREN_RSA.getPrivate()));
        return jwt.serialize();
    }

    private String issueStaffToken(long tid, long uid, String username, boolean superAdmin) throws Exception {
        Instant now = Instant.now();
        String atJti = "tq-user-at-" + UUID.randomUUID();
        String rtJti = "tq-user-rt-" + UUID.randomUUID();
        String sid = "sid-" + UUID.randomUUID();
        tianquanSessionStore.saveSession(
                tid,
                uid,
                "web",
                new TianquanSessionRecordVO(
                        sid, atJti, null, 0L, rtJti, null, 0L,
                        now.plusSeconds(900).toString(), now.plusSeconds(86400).toString(), now.toString(),
                        "127.0.0.1", "JUnit", "control", username, superAdmin, 1L, 1L
                ),
                86400L
        );
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer("https://tianquan.stellar.internal")
                .subject(String.valueOf(uid))
                .jwtID(atJti)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(900)))
                .claim("sub_type", "USER")
                .claim("tid", tid)
                .claim("tcode", "control")
                .claim("sid", sid)
                .claim("ch", "web")
                .claim("uname", username)
                .claim("sa", superAdmin)
                .claim("roles", List.of("PLATFORM_ADMIN"))
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(TIANQUAN_KID)
                        .type(new JOSEObjectType(TianquanJwtVerifier.TYP_ACCESS))
                        .build(),
                claims
        );
        jwt.sign(new RSASSASigner((RSAPrivateKey) TIANQUAN_RSA.getPrivate()));
        return jwt.serialize();
    }

    private static KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            return gen.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
