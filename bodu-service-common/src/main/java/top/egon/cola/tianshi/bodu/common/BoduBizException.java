package top.egon.cola.tianshi.bodu.common;

import lombok.Getter;

@Getter
public class BoduBizException extends RuntimeException {

    private final int status;
    private final String errorCode;
    private final String messageZh;
    private final String messageEn;

    public BoduBizException(int status, String errorCode, String messageZh, String messageEn) {
        super(messageZh != null ? messageZh : messageEn);
        this.status = status;
        this.errorCode = errorCode;
        this.messageZh = messageZh;
        this.messageEn = messageEn;
    }

    public String localizedMessage(String acceptLanguage) {
        return BoduI18n.choose(acceptLanguage, messageZh, messageEn);
    }

    public static BoduBizException badRequest(String errorCode, String zh, String en) {
        return new BoduBizException(400, errorCode, zh, en);
    }

    public static BoduBizException unauthorized(String errorCode, String zh, String en) {
        return new BoduBizException(401, errorCode, zh, en);
    }

    public static BoduBizException forbidden(String errorCode, String zh, String en) {
        return new BoduBizException(403, errorCode, zh, en);
    }

    public static BoduBizException notFound(String errorCode, String zh, String en) {
        return new BoduBizException(404, errorCode, zh, en);
    }

    public static BoduBizException conflict(String errorCode, String zh, String en) {
        return new BoduBizException(409, errorCode, zh, en);
    }

    public static BoduBizException insufficientQuota(long available, long requested) {
        return new BoduBizException(
                402,
                "INSUFFICIENT_QUOTA",
                "可用配额不足（INSUFFICIENT_QUOTA）：当前可用 " + available + "，请求扣减 " + requested,
                "Insufficient quota balance (INSUFFICIENT_QUOTA): available " + available + ", requested " + requested
        );
    }
}
