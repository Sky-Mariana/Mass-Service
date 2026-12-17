package com.mass.common.exception;

import org.springframework.http.HttpStatus;

/** 携带 HTTP 状态与业务说明的可预期异常。 */
public class BusinessException extends RuntimeException {

  private final HttpStatus status;

  /** 所属类：BusinessException。 用途：初始化该类型依赖及内部状态。 */
  public BusinessException(HttpStatus status, String message) {
    super(message);
    this.status = status;
  }

  /** 所属类：BusinessException。 用途：返回业务异常关联的 HTTP 状态。 */
  public HttpStatus status() {
    return status;
  }

  /** 所属类：BusinessException。 用途：构造或返回并发冲突业务响应。 */
  public static BusinessException conflict(String message) {
    return new BusinessException(HttpStatus.CONFLICT, message);
  }

  /** 所属类：BusinessException。 用途：构造无权操作的业务异常。 */
  public static BusinessException forbidden() {
    return new BusinessException(HttpStatus.FORBIDDEN, "无权执行该操作");
  }

  /** 所属类：BusinessException。 用途：构造不存在或不可见的业务异常。 */
  public static BusinessException hidden() {
    return new BusinessException(HttpStatus.NOT_FOUND, "需求不存在或不可见");
  }

  /** 所属类：BusinessException。 用途：构造业务参数错误异常。 */
  public static BusinessException bad(String message) {
    return new BusinessException(HttpStatus.BAD_REQUEST, message);
  }
}
