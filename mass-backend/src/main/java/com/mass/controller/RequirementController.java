package com.mass.controller;

import com.mass.common.response.ApiResponse;
import com.mass.dto.RequirementQueryRequest;
import com.mass.dto.RequirementRequests;
import com.mass.model.AuthenticatedUser;
import com.mass.service.RequirementCommandService;
import com.mass.service.RequirementQueryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/** RequirementController HTTP 接口入口，委托 Service 执行业务。 */
@RestController
@RequestMapping("/api/v1/requirements")
@RequiredArgsConstructor
@Validated
public class RequirementController {

  private final RequirementCommandService service;

  private final RequirementQueryService reader;

  /** 所属类：RequirementController。 用途：执行当前用户数据范围内的分页查询。 */
  @GetMapping
  public ApiResponse<?> list(
      @AuthenticationPrincipal AuthenticatedUser a, @Valid RequirementQueryRequest filter) {
    return ApiResponse.ok(reader.list(a, filter, "ALL"));
  }

  /** 所属类：RequirementController。 用途：查询可见需求详情及允许操作。 */
  @GetMapping("/{id}")
  public ApiResponse<?> detail(
      @AuthenticationPrincipal AuthenticatedUser a, @PathVariable @Positive long id) {
    return ApiResponse.ok(reader.detail(a, id));
  }

  /** 所属类：RequirementController。 用途：校验 create HTTP 请求，委托对应 Service 并返回统一响应。 */
  @PostMapping
  public ApiResponse<?> create(
      @AuthenticationPrincipal AuthenticatedUser a,
      @Valid @RequestBody RequirementRequests.Create input) {
    return ApiResponse.ok(service.create(a, input));
  }

  /** 所属类：RequirementController。 用途：校验 resubmit HTTP 请求，委托对应 Service 并返回统一响应。 */
  @PostMapping("/{id}/resubmit")
  public ApiResponse<?> resubmit(
      @AuthenticationPrincipal AuthenticatedUser a,
      @PathVariable @Positive long id,
      @Valid @RequestBody RequirementRequests.Resubmit input) {
    return ApiResponse.ok(service.resubmit(a, id, input));
  }

  /** 所属类：RequirementController。 用途：校验 approve HTTP 请求，委托对应 Service 并返回统一响应。 */
  @PostMapping("/{id}/approve")
  public ApiResponse<?> approve(
      @AuthenticationPrincipal AuthenticatedUser a,
      @PathVariable @Positive long id,
      @Valid @RequestBody RequirementRequests.Decision input) {
    return ApiResponse.ok(service.decide(a, id, input, true));
  }

  /** 所属类：RequirementController。 用途：校验 reject HTTP 请求，委托对应 Service 并返回统一响应。 */
  @PostMapping("/{id}/reject")
  public ApiResponse<?> reject(
      @AuthenticationPrincipal AuthenticatedUser a,
      @PathVariable @Positive long id,
      @Valid @RequestBody RequirementRequests.Decision input) {
    return ApiResponse.ok(service.decide(a, id, input, false));
  }

  /** 所属类：RequirementController。 用途：校验 urge HTTP 请求，委托对应 Service 并返回统一响应。 */
  @PostMapping("/{id}/urge")
  public ApiResponse<?> urge(
      @AuthenticationPrincipal AuthenticatedUser a,
      @PathVariable @Positive long id,
      @Valid @RequestBody RequirementRequests.Urge input) {
    return ApiResponse.ok(service.urge(a, id, input));
  }

  /** 所属类：RequirementController。 用途：校验 review HTTP 请求，委托对应 Service 并返回统一响应。 */
  @PostMapping("/{id}/review-result")
  public ApiResponse<?> review(
      @AuthenticationPrincipal AuthenticatedUser a,
      @PathVariable @Positive long id,
      @Valid @RequestBody RequirementRequests.Review input) {
    return ApiResponse.ok(service.review(a, id, input));
  }

  /** 所属类：RequirementController。 用途：校验可见性后读取历次提交审批快照。 */
  @GetMapping("/{id}/submissions")
  public ApiResponse<?> submissions(
      @AuthenticationPrincipal AuthenticatedUser a, @PathVariable @Positive long id) {
    return ApiResponse.ok(reader.submissions(a, id));
  }

  /** 所属类：RequirementController。 用途：校验 events HTTP 请求，委托对应 Service 并返回统一响应。 */
  @GetMapping("/{id}/events")
  public ApiResponse<?> events(
      @AuthenticationPrincipal AuthenticatedUser a, @PathVariable @Positive long id) {
    return ApiResponse.ok(reader.events(a, id));
  }

  /** 所属类：RequirementController。 用途：校验 rounds HTTP 请求，委托对应 Service 并返回统一响应。 */
  @GetMapping("/{id}/review-rounds")
  public ApiResponse<?> rounds(
      @AuthenticationPrincipal AuthenticatedUser a, @PathVariable @Positive long id) {
    return ApiResponse.ok(reader.reviews(a, id));
  }
}
