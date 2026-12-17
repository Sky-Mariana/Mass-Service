package com.mass.controller;

import com.mass.common.response.ApiResponse;
import com.mass.dto.AuthenticatedUserResponse;
import com.mass.dto.LoginRequest;
import com.mass.model.AuthenticatedUser;
import com.mass.service.AuthService;
import com.mass.websocket.NotificationWebSocketHandler;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** AuthController HTTP 接口入口，委托 Service 执行业务。 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

  private final AuthService auth;

  private final NotificationWebSocketHandler sockets;

  /** 所属类：AuthController。 用途：校验 login HTTP 请求，委托对应 Service 并返回统一响应。 */
  @PostMapping("/login")
  public ApiResponse<?> login(@Valid @RequestBody LoginRequest input, HttpServletRequest request) {
    log.info("登陆接口，用户名："+ input.username());
    return ApiResponse.ok(auth.login(input.username(), input.password(), request.getRemoteAddr()));
  }

  /** 所属类：AuthController。 用途：撤销本次登录会话。 */
  @PostMapping("/logout")
  public ApiResponse<?> logout(@AuthenticationPrincipal AuthenticatedUser actor) {
    log.info("登出接口，用户id："+ actor.userId());
    auth.logout(actor);
    sockets.closeSession(actor.sessionKey());
    return ApiResponse.ok(null);
  }

  /** 所属类：AuthController。 用途：校验 me HTTP 请求，委托对应 Service 并返回统一响应。 */
  @GetMapping("/me")
  public ApiResponse<?> me(@AuthenticationPrincipal AuthenticatedUser actor) {
    return ApiResponse.ok(AuthenticatedUserResponse.from(actor));
  }
}
