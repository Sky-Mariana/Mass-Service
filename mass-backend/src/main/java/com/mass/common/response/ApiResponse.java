package com.mass.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import org.slf4j.MDC;

/** 统一响应信封，携带业务码、消息、数据、链路标识及时间。 */
public record ApiResponse<T>(
    int code,
    String message,
    @JsonInclude(JsonInclude.Include.ALWAYS) T data,
    String traceId,
    Instant timestamp) {

  /** 所属类：ApiResponse。 用途：构造带 traceId 的成功响应。 */
  public static <T> ApiResponse<T> ok(T data) {
    return new ApiResponse<>(0, "成功", data, MDC.get("traceId"), Instant.now());
  }

  /** 所属类：ApiResponse。 用途：构造带 traceId 的错误响应。 */
  public static ApiResponse<Void> error(int code, String message) {
    return new ApiResponse<>(code, message, null, MDC.get("traceId"), Instant.now());
  }
}
