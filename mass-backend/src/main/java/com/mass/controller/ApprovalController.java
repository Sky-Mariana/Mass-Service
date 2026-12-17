package com.mass.controller;

import com.mass.common.response.ApiResponse;
import com.mass.dto.RequirementQueryRequest;
import com.mass.dto.RequirementRequests;
import com.mass.model.AuthenticatedUser;
import com.mass.service.BatchApprovalService;
import com.mass.service.RequirementQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** ApprovalController HTTP 接口入口，委托 Service 执行业务。 */
@Slf4j
@RestController
@RequestMapping("/api/v1/approvals")
@RequiredArgsConstructor
public class ApprovalController {

  private final BatchApprovalService service;

  private final RequirementQueryService reader;

  /** 所属类：ApprovalController。 用途：校验 pending HTTP 请求，委托对应 Service 并返回统一响应。 */
  @GetMapping("/pending")     //Spring security提供的
  public ApiResponse<?> pending(@AuthenticationPrincipal AuthenticatedUser a, @Valid RequirementQueryRequest filter) {
    log.info("ApprovalController/pending接口：pending方法说明：查询当前登录人需要审批的需求，支持分页、关键词、产线等筛选");
    return ApiResponse.ok(reader.list(a, filter, "APPROVAL"));
  }

  /** 所属类：ApprovalController。 用途：校验 approve HTTP 请求，委托对应 Service 并返回统一响应。 */
  @PostMapping("/batch-approve")
  public ApiResponse<?> approve(@AuthenticationPrincipal AuthenticatedUser a,
                                @Valid @RequestBody RequirementRequests.Batch input) {
    log.info("ApprovalController/batch-approve接口：approve方法说明：批量通过需求");
    return ApiResponse.ok(service.batch(a, input, true));
  }

  /** 所属类：ApprovalController。 用途：校验 reject HTTP 请求，委托对应 Service 并返回统一响应。 */
  @PostMapping("/batch-reject")
  public ApiResponse<?> reject(@AuthenticationPrincipal AuthenticatedUser a,
                               @Valid @RequestBody RequirementRequests.Batch input) {
    log.info("ApprovalController/batch-reject接口：reject方法说明：批量驳回需求，必须提供驳回原因");
    return ApiResponse.ok(service.batch(a, input, false));
  }
}
