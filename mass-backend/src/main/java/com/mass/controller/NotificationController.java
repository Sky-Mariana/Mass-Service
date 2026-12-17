package com.mass.controller;

import com.mass.common.response.ApiResponse;
import com.mass.common.response.PageResult;
import com.mass.dto.NotificationResponse;
import com.mass.dto.UnreadNotificationCountResponse;
import com.mass.model.AuthenticatedUser;
import com.mass.service.NotificationService;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/** 提供当前接收人的消息分页、未读计数和已读 HTTP 接口。 */
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Validated
public class NotificationController {

  private final NotificationService service;

  /** 所属类：NotificationController。用途：按 unread 参数查询当前账号的历史或未读消息，供登录、轮询、重连和消息中心补查。 */
  @GetMapping
  public ApiResponse<PageResult<NotificationResponse>> list(
      @AuthenticationPrincipal AuthenticatedUser actor,
      @RequestParam(defaultValue = "1") @Min(1) @Max(1000000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize,
      @RequestParam(defaultValue = "false") boolean unread) {
    return ApiResponse.ok(service.list(actor, page, pageSize, unread));
  }

  /** 所属类：NotificationController。用途：返回当前登录用户的持久化未读数量，使用 data.count 协议。 */
  @GetMapping("/unread-count")
  public ApiResponse<UnreadNotificationCountResponse> unread(
      @AuthenticationPrincipal AuthenticatedUser actor) {
    return ApiResponse.ok(new UnreadNotificationCountResponse(service.unreadCount(actor)));
  }

  /** 所属类：NotificationController。 用途：校验 read HTTP 请求，委托对应 Service 并返回统一响应。 */
  @PatchMapping("/{notificationId}/read")
  public ApiResponse<Void> read(
      @AuthenticationPrincipal AuthenticatedUser actor,
      @PathVariable @Positive long notificationId) {
    service.markRead(actor, notificationId);
    return ApiResponse.ok(null);
  }

  /** 所属类：NotificationController。 用途：校验 all HTTP 请求，委托对应 Service 并返回统一响应。 */
  @PatchMapping("/read-all")
  public ApiResponse<Void> all(@AuthenticationPrincipal AuthenticatedUser actor) {
    service.markAllRead(actor);
    return ApiResponse.ok(null);
  }
}
