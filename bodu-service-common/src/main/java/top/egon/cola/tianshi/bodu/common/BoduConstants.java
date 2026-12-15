package top.egon.cola.tianshi.bodu.common;

import java.util.Locale;

public final class BoduConstants {

    public static final long DEFAULT_TENANT_ID = 1L;
    public static final String DEFAULT_APP_CODE = "smart-reader";
    public static final String DEFAULT_QUOTA_CODE = "AI_CREDITS";

    public static final String PLAN_FREE = "FREE";
    public static final String PLAN_SCHOLAR = "SCHOLAR";
    public static final String PLAN_PRO_MONTHLY = "PRO_MONTHLY";
    public static final String PLAN_PRO_YEARLY = "PRO_YEARLY";

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_INACTIVE = "INACTIVE";
    public static final String STATUS_SUPERSEDED = "SUPERSEDED";
    public static final String STATUS_EXPIRED = "EXPIRED";

    public static final String CYCLE_FOREVER = "FOREVER";
    public static final String CYCLE_MONTHLY = "MONTHLY";
    public static final String CYCLE_YEARLY = "YEARLY";

    public static final String BUCKET_PERIODIC = "PERIODIC";
    public static final String BUCKET_PERMANENT = "PERMANENT";

    public static final String TX_GRANT_PERIODIC = "GRANT_PERIODIC";
    public static final String TX_GRANT_PERMANENT = "GRANT_PERMANENT";
    public static final String TX_CONSUME = "CONSUME";
    public static final String TX_REFUND = "REFUND";

    public static final long DEFAULT_FREE_CREDITS = 50L;
    public static final long EDU_WELCOME_BONUS_CREDITS = 100L;
    public static final int DEFAULT_FREE_MAX_DEVICES = 2;
    public static final long DEFAULT_PERIOD_DAYS = 30L;

    private BoduConstants() {
    }

    public static String normalizeAppCode(String appCode) {
        if (appCode == null || appCode.isBlank()) {
            return DEFAULT_APP_CODE;
        }
        return appCode.trim().toLowerCase(Locale.ROOT);
    }

    public static String normalizeQuotaCode(String quotaCode) {
        if (quotaCode == null || quotaCode.isBlank()) {
            return DEFAULT_QUOTA_CODE;
        }
        return quotaCode.trim().toUpperCase(Locale.ROOT);
    }
}
