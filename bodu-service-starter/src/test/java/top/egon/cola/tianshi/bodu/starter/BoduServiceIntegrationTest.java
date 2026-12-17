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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.TianquanSessionRecordVO;
import top.egon.cola.platform.tianquan.auth.starter.TianquanSessionStore;
import top.egon.cola.tianshi.bodu.infrastructure.auth.ZongrenJwksKeySource;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(BoduServiceIntegrationTest.TestJwksConfig.class)
class BoduServiceIntegrationTest {

    private static final KeyPair ZONGREN_RSA = generateRsaKeyPair();
    private static final KeyPair TIANQUAN_RSA = generateRsaKeyPair();
    private static final String ZONGREN_KID = "zongren-test-kid-1";
    private static final String TIANQUAN_KID = "tianquan-test-kid-1";

    @TestConfiguration(proxyBeanMethods = false)
    static class TestJwksConfig {

        @Bean("zongrenJwksKeySource")
        ZongrenJwksKeySource zongrenJwksKeySource() {
            return () -> Map.of(ZONGREN_KID, (RSAPublicKey) ZONGREN_RSA.getPublic());
        }

        @Bean("tianquanJwksKeySource")
        TianquanJwtVerifier.JwksKeySource tianquanJwksKeySource() {
            return () -> Map.of(TIANQUAN_KID, (RSAPublicKey) TIANQUAN_RSA.getPublic());
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TianquanSessionStore tianquanSessionStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String staffToken;
    private String m2mToken;

    @BeforeEach
    void setUpTokens() throws Exception {
        this.staffToken = createTianquanStaffToken(1L, 9001L, "ops.admin", false);
        this.m2mToken = createTianquanServiceToken("zongren-liesi-m2m", 1L);
    }

    @Test
    void preSeededSmartReaderPlansSupportZhCnAndEnUsLocalization() throws Exception {
        String customerToken = createCustomerToken(1L, 100101L, "alice@example.com", false);

        mockMvc.perform(get("/api/v1/bodu/app/plans")
                        .param("appCode", "smart-reader")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "zh-CN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].planCode").value("FREE"))
                .andExpect(jsonPath("$.data[0].name").value("免费基础版"))
                .andExpect(jsonPath("$.data[0].monthlyAiCredits").value(50))
                .andExpect(jsonPath("$.data[0].maxOnlineDevices").value(2))
                .andExpect(jsonPath("$.data[0].features.cross_paper_qa_max_docs").value(3))
                .andExpect(jsonPath("$.data[1].planCode").value("SCHOLAR"))
                .andExpect(jsonPath("$.data[1].eduOnly").value(true))
                .andExpect(jsonPath("$.data[1].priceCents").value(1900))
                .andExpect(jsonPath("$.data[2].planCode").value("PRO_MONTHLY"))
                .andExpect(jsonPath("$.data[2].maxOnlineDevices").value(5))
                .andExpect(jsonPath("$.data[3].planCode").value("PRO_YEARLY"))
                .andExpect(jsonPath("$.data[3].priceCents").value(36800));

        mockMvc.perform(get("/api/v1/bodu/app/plans")
                        .param("appCode", "smart-reader")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en-US"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Success"))
                .andExpect(jsonPath("$.data[0].name").value("Free Starter"))
                .andExpect(jsonPath("$.data[1].name").value("Scholar Edition (.edu)"))
                .andExpect(jsonPath("$.data[2].name").value("Pro Monthly"))
                .andExpect(jsonPath("$.data[3].name").value("Pro Annual"));
    }

    @Test
    void endToEndBootstrapSubscriptionUpgradeCreditAndDualBucketIdempotentConsumption() throws Exception {
        long cid = 100202L;
        String customerToken = createCustomerToken(1L, cid, "scholar@tsinghua.edu.cn", true);

        // 1. Internal M2M bootstrap with eduVerified=true -> 50 periodic + 100 permanent welcome bonus
        String bootstrapBody = objectMapper.writeValueAsString(Map.of(
                "tenantId", 1,
                "customerId", cid,
                "appCode", "smart-reader",
                "eduVerified", true,
                "sourceRef", "zr-reg-100202"
        ));
        mockMvc.perform(post("/api/v1/bodu/internal/customers/bootstrap")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + m2mToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bootstrapBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.planCode").value("FREE"))
                .andExpect(jsonPath("$.data.maxOnlineDevices").value(2))
                .andExpect(jsonPath("$.data.periodicBalance").value(50))
                .andExpect(jsonPath("$.data.permanentBalance").value(100));

        // Replay bootstrap -> idempotent, must NOT double-credit the 100 .edu bonus
        mockMvc.perform(post("/api/v1/bodu/internal/customers/bootstrap")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + m2mToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bootstrapBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.periodicBalance").value(50))
                .andExpect(jsonPath("$.data.permanentBalance").value(100));

        // 2. Internal subscription grant: PRO_MONTHLY (30 days) upgrades maxOnlineDevices 2 -> 5 and periodic 50 -> 1500
        String grantBody1 = objectMapper.writeValueAsString(Map.of(
                "tenantId", 1,
                "customerId", cid,
                "appCode", "smart-reader",
                "planCode", "PRO_MONTHLY",
                "durationDays", 30,
                "sourceType", "LIESI_REDEEM",
                "idempotencyKey", "liesi-redeem-pro-1",
                "note", "Redeem code PRO30"
        ));
        MvcResult grantRes1 = mockMvc.perform(post("/api/v1/bodu/internal/subscriptions/grant")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + m2mToken)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en-US")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(grantBody1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activePlanCode").value("PRO_MONTHLY"))
                .andExpect(jsonPath("$.data.activePlanName").value("Pro Monthly"))
                .andExpect(jsonPath("$.data.tierLevel").value(20))
                .andExpect(jsonPath("$.data.maxOnlineDevices").value(5))
                .andExpect(jsonPath("$.data.quotas.AI_CREDITS.periodicBalance").value(1500))
                .andExpect(jsonPath("$.data.quotas.AI_CREDITS.permanentBalance").value(100))
                .andExpect(jsonPath("$.data.quotas.AI_CREDITS.totalAvailable").value(1600))
                .andReturn();

        JsonNode grantJson1 = objectMapper.readTree(grantRes1.getResponse().getContentAsString(StandardCharsets.UTF_8));
        Instant firstExpiresAt = Instant.parse(grantJson1.path("data").path("expiresAt").asText());

        // Replay same idempotencyKey -> expiresAt unchanged
        MvcResult grantReplay = mockMvc.perform(post("/api/v1/bodu/internal/subscriptions/grant")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + m2mToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(grantBody1))
                .andExpect(status().isOk())
                .andReturn();
        Instant replayExpiresAt = Instant.parse(
                objectMapper.readTree(grantReplay.getResponse().getContentAsString(StandardCharsets.UTF_8))
                        .path("data").path("expiresAt").asText()
        );
        assertThat(replayExpiresAt).isEqualTo(firstExpiresAt);

        // Second grant of PRO_MONTHLY with new idempotencyKey -> extends expiresAt by 30 days
        String grantBody2 = objectMapper.writeValueAsString(Map.of(
                "tenantId", 1,
                "customerId", cid,
                "appCode", "smart-reader",
                "planCode", "PRO_MONTHLY",
                "durationDays", 30,
                "sourceType", "LIESI_REDEEM",
                "idempotencyKey", "liesi-redeem-pro-2",
                "note", "Second redeem extension"
        ));
        MvcResult grantRes2 = mockMvc.perform(post("/api/v1/bodu/internal/subscriptions/grant")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + m2mToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(grantBody2))
                .andExpect(status().isOk())
                .andReturn();
        Instant extendedExpiresAt = Instant.parse(
                objectMapper.readTree(grantRes2.getResponse().getContentAsString(StandardCharsets.UTF_8))
                        .path("data").path("expiresAt").asText()
        );
        assertThat(ChronoUnit.DAYS.between(firstExpiresAt, extendedExpiresAt)).isEqualTo(30L);

        // 3. Internal campaign permanent credit grant (+300 -> permanent=400, periodic=1500, total=1900)
        String creditBody = objectMapper.writeValueAsString(Map.of(
                "tenantId", 1,
                "customerId", cid,
                "appCode", "smart-reader",
                "quotaCode", "AI_CREDITS",
                "amount", 300,
                "bucket", "PERMANENT",
                "sourceType", "LIESI_CAMPAIGN",
                "idempotencyKey", "campaign-bonus-300",
                "note", "Autumn reading campaign"
        ));
        mockMvc.perform(post("/api/v1/bodu/internal/quotas/credit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + m2mToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(creditBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.periodicBalance").value(1500))
                .andExpect(jsonPath("$.data.permanentBalance").value(400))
                .andExpect(jsonPath("$.data.totalAvailable").value(1900));

        // Check internal entitlement snapshot endpoint called by zongren-service
        mockMvc.perform(get("/api/v1/bodu/internal/entitlements/1/" + cid)
                        .param("appCode", "smart-reader")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + m2mToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.maxOnlineDevices").value(5))
                .andExpect(jsonPath("$.data.quotas.AI_CREDITS.totalAvailable").value(1900));

        // 4. Dual-bucket consumption via C-end /app/quotas/consume:
        // Consume 1650 -> deducts all 1500 periodic FIRST, then 150 from permanent (leaving 0 periodic, 250 permanent)
        String consumeBody = objectMapper.writeValueAsString(Map.of(
                "appCode", "smart-reader",
                "quotaCode", "AI_CREDITS",
                "amount", 1650,
                "idempotencyKey", "reader-qa-tx-001",
                "reason", "Cross-paper deep research synthesis"
        ));
        mockMvc.perform(post("/api/v1/bodu/app/quotas/consume")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(consumeBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.periodicDeducted").value(1500))
                .andExpect(jsonPath("$.data.permanentDeducted").value(150))
                .andExpect(jsonPath("$.data.periodicBalance").value(0))
                .andExpect(jsonPath("$.data.permanentBalance").value(250))
                .andExpect(jsonPath("$.data.totalAvailable").value(250))
                .andExpect(jsonPath("$.data.idempotentReplay").value(false));

        // Replay exact same idempotencyKey -> no double deduction!
        mockMvc.perform(post("/api/v1/bodu/app/quotas/consume")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(consumeBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.periodicBalance").value(0))
                .andExpect(jsonPath("$.data.permanentBalance").value(250))
                .andExpect(jsonPath("$.data.idempotentReplay").value(true));

        // 5. Insufficient quota rejection (requesting 500 when only 250 remains)
        String overConsumeBody = objectMapper.writeValueAsString(Map.of(
                "amount", 500,
                "idempotencyKey", "reader-qa-tx-over-002"
        ));
        mockMvc.perform(post("/api/v1/bodu/app/quotas/consume")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en-US")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(overConsumeBody))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_QUOTA"));

        // 6. Refund 40 credits -> idempotently refunded to permanent_balance (250 -> 290)
        String refundBody = objectMapper.writeValueAsString(Map.of(
                "amount", 40,
                "idempotencyKey", "reader-qa-refund-001",
                "reason", "Upstream LLM stream aborted"
        ));
        mockMvc.perform(post("/api/v1/bodu/app/quotas/refund")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refundBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.permanentBalance").value(290))
                .andExpect(jsonPath("$.data.idempotentReplay").value(false));

        // Verify /app/quotas/me returns wallet + recent ledger entries
        mockMvc.perform(get("/api/v1/bodu/app/quotas/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.wallets[0].permanentBalance").value(290))
                .andExpect(jsonPath("$.data.ledger[0].txType").value("REFUND"));
    }

    @Test
    void firstVisitAutoBootstrapsFreeWalletAndLazyResetsExpiredPeriod() throws Exception {
        long cid = 100303L;
        String customerToken = createCustomerToken(1L, cid, "newbie@example.com", false);

        mockMvc.perform(get("/api/v1/bodu/app/entitlements/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activePlanCode").value("FREE"))
                .andExpect(jsonPath("$.data.maxOnlineDevices").value(2))
                .andExpect(jsonPath("$.data.quotas.AI_CREDITS.periodicBalance").value(50));

        // Consume 30 periodic credits via internal proxy endpoint -> remaining 20
        mockMvc.perform(post("/api/v1/bodu/internal/quotas/consume")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + m2mToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "tenantId", 1,
                                "customerId", cid,
                                "amount", 30,
                                "idempotencyKey", "internal-consume-303"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.periodicBalance").value(20));

        // Move period_reset_at into the past to simulate monthly cycle rollover
        jdbcTemplate.update(
                "UPDATE bd_quota_wallet SET period_reset_at = ? WHERE tenant_id = 1 AND customer_id = ?",
                Timestamp.from(Instant.now().minus(1, ChronoUnit.HOURS)),
                cid
        );

        // Next /entitlements/me call must automatically reset periodic_balance back to 50!
        mockMvc.perform(get("/api/v1/bodu/app/entitlements/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quotas.AI_CREDITS.periodicBalance").value(50));
    }

    @Test
    void enforcesStrictThreePlaneAuthenticationIsolation() throws Exception {
        String customerToken = createCustomerToken(1L, 100404L, "c@example.com", false);

        // 1. ToC Customer JWT works on /app/**, rejected 401 on /admin/** and /internal/**
        mockMvc.perform(get("/api/v1/bodu/app/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/bodu/admin/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/bodu/internal/entitlements/1/100404")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isUnauthorized());

        // 2. ToB Staff JWT works on /admin/**, rejected 401 on /app/** and (non-superAdmin) on /internal/**
        mockMvc.perform(get("/api/v1/bodu/admin/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/bodu/app/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/bodu/internal/entitlements/1/100404")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(status().isUnauthorized());

        // 3. M2M Service JWT works on /internal/**, rejected 401 on /app/** and /admin/**
        mockMvc.perform(get("/api/v1/bodu/internal/entitlements/1/100404")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + m2mToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/bodu/app/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + m2mToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/bodu/admin/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + m2mToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminPlaneSupportsOverviewPlansSubscriptionsAndQuotaLedgerManagement() throws Exception {
        long targetCid = 100505L;

        // Create custom plan
        MvcResult createPlanRes = mockMvc.perform(post("/api/v1/bodu/admin/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "planCode", "TEAM_LAB",
                                "nameZh", "课题组实验室版",
                                "nameEn", "Lab Team Edition",
                                "tierLevel", 40,
                                "billingCycle", "YEARLY",
                                "priceCents", 99900,
                                "monthlyAiCredits", 5000,
                                "maxOnlineDevices", 10,
                                "features", Map.of("cross_paper_qa_max_docs", 200, "cloud_sync_storage_mb", 102400)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.planCode").value("TEAM_LAB"))
                .andExpect(jsonPath("$.data.maxOnlineDevices").value(10))
                .andReturn();

        long createdPlanId = objectMapper.readTree(createPlanRes.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data").path("id").asLong();

        // Update plan
        mockMvc.perform(put("/api/v1/bodu/admin/plans/" + createdPlanId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "planCode", "TEAM_LAB",
                                "nameZh", "课题组旗舰版",
                                "nameEn", "Lab Flagship Edition",
                                "billingCycle", "YEARLY",
                                "priceCents", 89900,
                                "monthlyAiCredits", 6000,
                                "maxOnlineDevices", 12
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nameEn").value("Lab Flagship Edition"))
                .andExpect(jsonPath("$.data.maxOnlineDevices").value(12));

        // Admin manual subscription grant (SCHOLAR)
        mockMvc.perform(post("/api/v1/bodu/admin/subscriptions/grant")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", targetCid,
                                "planCode", "SCHOLAR",
                                "durationDays", 30,
                                "note", "Academic verification manual grant"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activePlanCode").value("SCHOLAR"));

        // Admin manual quota credit
        mockMvc.perform(post("/api/v1/bodu/admin/quotas/credit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", targetCid,
                                "amount", 250,
                                "bucket", "PERMANENT",
                                "note", "Support compensation"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.permanentBalance").value(250));

        // Admin queries: subscriptions, quotas, ledger, overview
        mockMvc.perform(get("/api/v1/bodu/admin/subscriptions")
                        .param("customerId", String.valueOf(targetCid))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(get("/api/v1/bodu/admin/quotas")
                        .param("customerId", String.valueOf(targetCid))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].periodicBalance").value(1000))
                .andExpect(jsonPath("$.data.items[0].permanentBalance").value(250));

        mockMvc.perform(get("/api/v1/bodu/admin/quotas/ledger")
                        .param("customerId", String.valueOf(targetCid))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").isNumber());

        mockMvc.perform(get("/api/v1/bodu/admin/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.scholarSubscriptions").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.totalPlans").value(org.hamcrest.Matchers.greaterThanOrEqualTo(5)))
                .andExpect(jsonPath("$.data.planDistribution").isArray());
    }

    @Test
    void unifiedMembershipPlatformSupportsMultiSchemeEntitlementsAndBatchMatrixConfig() throws Exception {
        // 1. Pre-seeded multi-type membership schemes
        mockMvc.perform(get("/api/v1/bodu/admin/schemes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(3)));

        // 2. Create a new membership scheme (VIP Club)
        MvcResult createSchemeRes = mockMvc.perform(post("/api/v1/bodu/admin/schemes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "appCode", "creator-vip",
                                "nameZh", "创作者权益卡体系",
                                "nameEn", "Creator VIP Club",
                                "schemeType", "VIP_CLUB",
                                "primaryQuotaCode", "RENDER_POINTS",
                                "description", "创作者渲染点数与高清导出会员体系"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appCode").value("creator-vip"))
                .andExpect(jsonPath("$.data.schemeType").value("VIP_CLUB"))
                .andExpect(jsonPath("$.data.primaryQuotaCode").value("RENDER_POINTS"))
                .andExpect(jsonPath("$.data.entitlementCount").value(2))
                .andReturn();

        long schemeId = objectMapper.readTree(createSchemeRes.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data").path("id").asLong();

        mockMvc.perform(put("/api/v1/bodu/admin/schemes/" + schemeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "appCode", "creator-vip",
                                "nameZh", "创作者尊享会员体系",
                                "nameEn", "Creator Premier Club",
                                "schemeType", "VIP_CLUB",
                                "primaryQuotaCode", "RENDER_POINTS"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nameZh").value("创作者尊享会员体系"));

        // 3. Create custom entitlement definition for creator-vip
        mockMvc.perform(post("/api/v1/bodu/admin/entitlements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "appCode", "creator-vip",
                                "entitlementCode", "uhd_watermark_free",
                                "nameZh", "4K 无水印导出",
                                "nameEn", "4K Watermark-Free Export",
                                "category", "FEATURE",
                                "valueType", "BOOLEAN",
                                "defaultValue", "false"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.entitlementCode").value("uhd_watermark_free"));

        mockMvc.perform(get("/api/v1/bodu/admin/entitlements")
                        .param("appCode", "creator-vip")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));

        // 4. Create two plans (QUARTERLY VIP & ONE_TIME ENTERPRISE) and batch-update matrix
        MvcResult p1Res = mockMvc.perform(post("/api/v1/bodu/admin/plans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("appCode", "creator-vip"),
                                Map.entry("planCode", "VIP_QUARTER"),
                                Map.entry("nameZh", "创作者季卡"),
                                Map.entry("nameEn", "Creator Quarterly"),
                                Map.entry("memberType", "VIP"),
                                Map.entry("tierLevel", 10),
                                Map.entry("billingCycle", "QUARTERLY"),
                                Map.entry("priceCents", 7800),
                                Map.entry("monthlyAiCredits", 800),
                                Map.entry("maxOnlineDevices", 3),
                                Map.entry("features", Map.of("uhd_watermark_free", false))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.memberType").value("VIP"))
                .andExpect(jsonPath("$.data.billingCycle").value("QUARTERLY"))
                .andReturn();

        long p1Id = objectMapper.readTree(p1Res.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data").path("id").asLong();

        mockMvc.perform(put("/api/v1/bodu/admin/plans/matrix")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of(
                                        "planId", p1Id,
                                        "monthlyAiCredits", 1200,
                                        "maxOnlineDevices", 4,
                                        "features", Map.of("uhd_watermark_free", true)
                                ))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].monthlyAiCredits").value(1200))
                .andExpect(jsonPath("$.data[0].maxOnlineDevices").value(4))
                .andExpect(jsonPath("$.data[0].features.uhd_watermark_free").value(true));

        // 5. Grant subscription on creator-vip -> initializes RENDER_POINTS primary quota wallet!
        long vipCid = 100808L;
        mockMvc.perform(post("/api/v1/bodu/admin/subscriptions/grant")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", vipCid,
                                "appCode", "creator-vip",
                                "planCode", "VIP_QUARTER",
                                "durationDays", 90,
                                "note", "Creator VIP campaign"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activePlanCode").value("VIP_QUARTER"))
                .andExpect(jsonPath("$.data.quotas.RENDER_POINTS.periodicBalance").value(1200));

        // 6. Filter subscriptions, ledger, plans, and overview by appCode
        mockMvc.perform(get("/api/v1/bodu/admin/plans")
                        .param("appCode", "creator-vip")
                        .param("memberType", "VIP")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(get("/api/v1/bodu/admin/subscriptions")
                        .param("appCode", "creator-vip")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(get("/api/v1/bodu/admin/quotas/ledger")
                        .param("appCode", "creator-vip")
                        .param("quotaCode", "RENDER_POINTS")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        mockMvc.perform(get("/api/v1/bodu/admin/overview")
                        .param("appCode", "creator-vip")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activePaidSubscriptions").value(1))
                .andExpect(jsonPath("$.data.planDistribution[0].appCode").value("creator-vip"));
    }

    private String createCustomerToken(long tid, long cid, String email, boolean edu) throws Exception {
        Instant now = Instant.now();
        String jti = "zr-at-" + UUID.randomUUID();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer("https://zongren.stellar.internal")
                .audience(List.of("stellar-toc"))
                .subject(String.valueOf(cid))
                .jwtID(jti)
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
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(ZONGREN_KID)
                        .type(JOSEObjectType.JWT)
                        .build(),
                claims
        );
        jwt.sign(new RSASSASigner((RSAPrivateKey) ZONGREN_RSA.getPrivate()));
        return jwt.serialize();
    }

    private String createTianquanStaffToken(long tid, long uid, String username, boolean superAdmin) throws Exception {
        Instant now = Instant.now();
        String atJti = "tq-user-at-" + UUID.randomUUID();
        String rtJti = "tq-user-rt-" + UUID.randomUUID();
        String sid = "sid-" + UUID.randomUUID();

        tianquanSessionStore.saveSession(
                tid,
                uid,
                "web",
                new TianquanSessionRecordVO(
                        sid,
                        atJti,
                        null,
                        0L,
                        rtJti,
                        null,
                        0L,
                        now.plusSeconds(900).toString(),
                        now.plusSeconds(86400).toString(),
                        now.toString(),
                        "127.0.0.1",
                        "JUnit",
                        "control",
                        username,
                        superAdmin,
                        1L,
                        1L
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

    private String createTianquanServiceToken(String clientId, long tid) throws Exception {
        Instant now = Instant.now();
        String jti = "tq-svc-at-" + UUID.randomUUID();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer("https://tianquan.stellar.internal")
                .subject(clientId)
                .jwtID(jti)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(1800)))
                .claim("sub_type", "CLIENT")
                .claim("client_id", clientId)
                .claim("tid", tid)
                .claim("scope", "bodu:internal")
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
