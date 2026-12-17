package com.mass.controller;

import com.mass.common.response.ApiResponse;
import com.mass.model.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** ProductLineController HTTP 接口入口，委托 Service 执行业务。 */
@RestController
@RequestMapping("/api/v1/product-lines")
@RequiredArgsConstructor
public class ProductLineController {

  private final com.mass.service.ProductLineQueryService service;

  /** 所属类：ProductLineController。 用途：查询当前用户可提报且 Leader 有效的产线。 */
  @GetMapping("/available")
  public ApiResponse<?> available(@AuthenticationPrincipal AuthenticatedUser actor) {
    return ApiResponse.ok(service.available(actor));
  }
}
