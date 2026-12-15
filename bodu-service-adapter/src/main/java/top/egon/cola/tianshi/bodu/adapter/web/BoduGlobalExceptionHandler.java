package top.egon.cola.tianshi.bodu.adapter.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import top.egon.cola.tianshi.bodu.common.BoduApiResponse;
import top.egon.cola.tianshi.bodu.common.BoduBizException;
import top.egon.cola.tianshi.bodu.common.BoduI18n;

@RestControllerAdvice
public class BoduGlobalExceptionHandler {

    @ExceptionHandler(BoduBizException.class)
    public ResponseEntity<BoduApiResponse<Void>> handleBiz(BoduBizException ex, HttpServletRequest req) {
        String lang = req.getHeader(HttpHeaders.ACCEPT_LANGUAGE);
        return ResponseEntity.status(ex.getStatus())
                .body(BoduApiResponse.fail(ex.getStatus(), ex.getErrorCode(), ex.localizedMessage(lang)));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<BoduApiResponse<Void>> handleValidation(
            MethodArgumentNotValidException ex,
            HttpServletRequest req
    ) {
        String lang = req.getHeader(HttpHeaders.ACCEPT_LANGUAGE);
        String fieldError = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .findFirst()
                .orElse("invalid parameters");
        String msg = BoduI18n.choose(lang, "请求参数校验失败: " + fieldError, "Validation failed: " + fieldError);
        return ResponseEntity.badRequest().body(BoduApiResponse.fail(400, "VALIDATION_ERROR", msg));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<BoduApiResponse<Void>> handleBadArgument(IllegalArgumentException ex) {
        return ResponseEntity.badRequest()
                .body(BoduApiResponse.fail(400, "INVALID_ARGUMENT", ex.getMessage()));
    }
}
