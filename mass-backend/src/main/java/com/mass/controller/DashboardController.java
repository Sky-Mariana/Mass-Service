package com.mass.controller;

import com.mass.common.response.ApiResponse;
import com.mass.dto.RequirementQueryRequest;
import com.mass.model.AuthenticatedUser;
import com.mass.service.RequirementQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** DashboardController HTTP 接口入口，委托 Service 执行业务。 */
@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
public class DashboardController {

  private final RequirementQueryService reader;

  /** 所属类：DashboardController。 用途：按与需求列表一致的权限统计状态和待办。 */
  @GetMapping("/summary")
  public ApiResponse<?> summary(@AuthenticationPrincipal AuthenticatedUser a) {
    return ApiResponse.ok(reader.summary(a));
  }

  /** 所属类：DashboardController。 用途：校验 todos HTTP 请求，委托对应 Service 并返回统一响应。 */
  @GetMapping("/todos")
  public ApiResponse<?> todos(
      @AuthenticationPrincipal AuthenticatedUser a, @Valid RequirementQueryRequest filter) {
    return ApiResponse.ok(
        java.util.Map.of(
            "approvals",
            reader.list(a, filter, "APPROVAL"),
            "reviews",
            reader.list(a, filter, "REVIEW")));
  }
}
