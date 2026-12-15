package top.egon.cola.tianshi.bodu.common;

import java.util.Locale;

public final class BoduI18n {

    private BoduI18n() {
    }

    public static boolean isEnglish(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return false;
        }
        String primary = acceptLanguage.split(",")[0].trim().toLowerCase(Locale.ROOT);
        return primary.startsWith("en");
    }

    public static String normalizeLocaleTag(String acceptLanguage) {
        return isEnglish(acceptLanguage) ? "en-US" : "zh-CN";
    }

    public static String choose(String acceptLanguage, String zhText, String enText) {
        if (isEnglish(acceptLanguage)) {
            return (enText != null && !enText.isBlank()) ? enText : zhText;
        }
        return (zhText != null && !zhText.isBlank()) ? zhText : enText;
    }

    public static String ok(String acceptLanguage) {
        return choose(acceptLanguage, "操作成功", "Success");
    }
}
