package com.mass.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mass.common.response.ApiResponse;
import com.mass.model.AuthenticatedUser;
import com.mass.service.AuthService;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** 读取 Bearer Token 并将已认证用户写入 Spring Security 上下文。 */
@Component
@RequiredArgsConstructor
public class BearerTokenAuthenticationFilter extends OncePerRequestFilter {

  private final AuthService auth;

  private final ObjectMapper json;

  /** 所属类：BearerTokenAuthenticationFilter。 用途：在当前 HTTP 请求中建立认证或追踪上下文并继续过滤器链。 */
  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String header = request.getHeader("Authorization");
    if (header != null && header.startsWith("Bearer ")) {
      AuthenticatedUser actor;
      try {
        actor = auth.authenticate(header.substring(7));
      } catch (org.springframework.dao.DataAccessException e) {
        response.setStatus(503);
        response.setContentType("application/json;charset=UTF-8");
        json.writeValue(response.getOutputStream(), ApiResponse.error(503, "认证服务暂时不可用"));
        return;
      }
      if (actor != null)
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    actor,
                    null,
                    actor.roles().stream()
                        .map(r -> new SimpleGrantedAuthority("ROLE_" + r))
                        .toList()));
    }
    chain.doFilter(request, response);
  }
}
