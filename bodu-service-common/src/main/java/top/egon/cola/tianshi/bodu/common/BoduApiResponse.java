package top.egon.cola.tianshi.bodu.common;

import com.fasterxml.jackson.annotation.JsonInclude;

public record BoduApiResponse<T>(
        boolean success,
        int code,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        String errorCode,
        String message,
        @JsonInclude(JsonInclude.Include.ALWAYS)
        T data
) {
    public static <T> BoduApiResponse<T> ok(T data, String acceptLanguage) {
        return new BoduApiResponse<>(true, 200, null, BoduI18n.ok(acceptLanguage), data);
    }

    public static <T> BoduApiResponse<T> fail(int code, String errorCode, String message) {
        return new BoduApiResponse<>(false, code, errorCode, message, null);
    }
}
