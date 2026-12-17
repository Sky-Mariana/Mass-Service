package com.mass.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mass.common.response.ApiResponse;
import com.mass.security.BearerTokenAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.*;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.*;

/** 配置无状态 Bearer 认证、接口访问边界、跨域和统一认证错误响应。 */
@Configuration
@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
@RequiredArgsConstructor
public class SecurityConfiguration {

  private final BearerTokenAuthenticationFilter tokens;

  private final ObjectMapper json;

  private final MassProperties properties;

  /** 所属类：SecurityConfiguration。 用途：配置 Bearer 认证、访问规则和统一认证错误响应。 */
  @Bean
  public SecurityFilterChain security(HttpSecurity http) throws Exception {
    return http.csrf(c -> c.disable())
        .cors(c -> c.configurationSource(cors()))
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            a ->
                a.requestMatchers(HttpMethod.POST, "/api/v1/auth/login")
                    .permitAll()
                    .requestMatchers(
                        "/actuator/health", "/actuator/health/**", "/actuator/prometheus")
                    .permitAll()
                    .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                    .permitAll()
                    .requestMatchers("/actuator/**")
                    .denyAll()
                    .anyRequest()
                    .authenticated())
        .exceptionHandling(
            e ->
                e.authenticationEntryPoint(
                        (req, res, ex) -> {
                          res.setStatus(401);
                          res.setContentType("application/json;charset=UTF-8");
                          json.writeValue(res.getOutputStream(), ApiResponse.error(401, "请先登录"));
                        })
                    .accessDeniedHandler(
                        (req, res, ex) -> {
                          res.setStatus(403);
                          res.setContentType("application/json;charset=UTF-8");
                          json.writeValue(res.getOutputStream(), ApiResponse.error(403, "无权执行该操作"));
                        }))
        .addFilterBefore(tokens, UsernamePasswordAuthenticationFilter.class)
        .build();
  }

  /** 所属类：SecurityConfiguration。 用途：从配置建立跨域允许来源、方法和请求头。 */
  @Bean
  public CorsConfigurationSource cors() {
    CorsConfiguration c = new CorsConfiguration();
    c.setAllowedOrigins(java.util.List.of(properties.getAllowedOrigins()));
    c.setAllowedMethods(java.util.List.of("GET", "POST", "PATCH", "OPTIONS"));
    c.setAllowedHeaders(java.util.List.of("Authorization", "Content-Type", "X-Trace-Id"));
    c.setExposedHeaders(java.util.List.of("X-Trace-Id"));
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", c);
    return source;
  }
}
