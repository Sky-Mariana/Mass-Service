package com.mass.config;

import com.mass.model.AuthenticatedUser;
import com.mass.websocket.NotificationWebSocketHandler;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.server.HandshakeInterceptor;

/** 配置通知连接路径、Origin 及握手认证上下文。 */
@Configuration
@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfiguration implements WebSocketConfigurer {

  private final NotificationWebSocketHandler socket;

  private final MassProperties properties;

  /** 所属类：WebSocketConfiguration。 用途：注册通知 WebSocket 端点并校验握手身份。 */
  @Override
  public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
    registry
        .addHandler(socket, "/ws/notifications")
        .setAllowedOrigins(properties.getAllowedOrigins())
        .addInterceptors(
            new HandshakeInterceptor() {

              /** 所属类：WebSocketConfiguration。 用途：检查已认证主体并把用户上下文保存到连接属性。 */
              @Override
              public boolean beforeHandshake(
                  ServerHttpRequest request,
                  ServerHttpResponse response,
                  WebSocketHandler handler,
                  Map<String, Object> attributes) {
                if (request.getPrincipal() instanceof Authentication authentication
                    && authentication.getPrincipal() instanceof AuthenticatedUser actor) {
                  attributes.put("actor", actor);
                  return true;
                }
                return false;
              }

              /** 所属类：WebSocketConfiguration。 用途：保留握手完成的回调扩展点。 */
              @Override
              public void afterHandshake(
                  ServerHttpRequest request,
                  ServerHttpResponse response,
                  WebSocketHandler handler,
                  Exception exception) {}
            });
  }
}
