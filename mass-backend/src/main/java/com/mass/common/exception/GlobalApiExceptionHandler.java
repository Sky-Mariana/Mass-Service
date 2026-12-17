package com.mass.common.exception;

import com.mass.common.response.ApiResponse;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 统一处理业务、参数、权限及并发异常，屏蔽内部错误细节。 */
@Slf4j
@RestControllerAdvice
public class GlobalApiExceptionHandler {

  /** 所属类：GlobalApiExceptionHandler。 用途：将业务异常转换为约定 HTTP 响应。 */
  @ExceptionHandler(BusinessException.class)
  public ResponseEntity<?> business(BusinessException e) {
    return ResponseEntity.status(e.status())
        .body(ApiResponse.error(e.status().value(), e.getMessage()));
  }

  /** 所属类：GlobalApiExceptionHandler。 用途：将参数和请求格式错误转换为统一 400 响应。 */
  @ExceptionHandler({
    MethodArgumentNotValidException.class,
    ConstraintViolationException.class,
    HttpMessageNotReadableException.class,
    org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
    org.springframework.web.bind.MissingServletRequestParameterException.class
  })
  public ResponseEntity<?> invalid(Exception e) {
    String message =
        e instanceof MethodArgumentNotValidException v
            ? v.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .findFirst()
                .orElse("参数错误")
            : "参数格式不正确";
    return ResponseEntity.badRequest().body(ApiResponse.error(400, message));
  }

  /** 所属类：GlobalApiExceptionHandler。 用途：构造或返回并发冲突业务响应。 */
  @ExceptionHandler({DuplicateKeyException.class, PessimisticLockingFailureException.class})
  public ResponseEntity<?> conflict(Exception e) {
    return ResponseEntity.status(409).body(ApiResponse.error(409, "并发操作冲突，请刷新后重试"));
  }

  /** 所属类：GlobalApiExceptionHandler。 用途：返回统一权限拒绝响应。 */
  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<?> denied(Exception e) {
    return ResponseEntity.status(403).body(ApiResponse.error(403, "无权执行该操作"));
  }

  /** 所属类：GlobalApiExceptionHandler。 用途：记录内部异常并返回脱敏的服务异常响应。 */
  @ExceptionHandler(Exception.class)
  public ResponseEntity<?> unexpected(Exception e) {
    log.error("Unhandled request failure", e);
    return ResponseEntity.internalServerError().body(ApiResponse.error(500, "服务异常，请稍后重试"));
  }
}
