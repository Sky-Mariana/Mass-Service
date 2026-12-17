package com.mass.controller;

import com.mass.common.response.ApiResponse;
import com.mass.dto.RequirementQueryRequest;
import com.mass.model.AuthenticatedUser;
import com.mass.service.RequirementQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** ReviewController HTTP 接口入口，委托 Service 执行业务。 */
@RestController
@RequestMapping("/api/v1/reviews")
@RequiredArgsConstructor
public class ReviewController {

  private final RequirementQueryService reader;

  /** 所属类：ReviewController。 用途：校验 pending HTTP 请求，委托对应 Service 并返回统一响应。 */
  @GetMapping("/pending")
  public ApiResponse<?> pending(
      @AuthenticationPrincipal AuthenticatedUser a, @Valid RequirementQueryRequest filter) {
    return ApiResponse.ok(reader.list(a, filter, "REVIEW"));
  }
}
