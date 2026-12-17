package com.mass.common.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** 为 HTTP 请求建立 traceId 并同步到响应头和日志上下文。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestTraceFilter extends OncePerRequestFilter {

  /** 所属类：RequestTraceFilter。 用途：在当前 HTTP 请求中建立认证或追踪上下文并继续过滤器链。 */
  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String trace = request.getHeader("X-Trace-Id");
    if (trace == null || !trace.matches("[a-zA-Z0-9-]{1,64}")) trace = UUID.randomUUID().toString();
    MDC.put("traceId", trace);
    response.setHeader("X-Trace-Id", trace);
    try {
      chain.doFilter(request, response);
    } finally {
      MDC.remove("traceId");
    }
  }
}
