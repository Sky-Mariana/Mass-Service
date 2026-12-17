package com.mass.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mass.dto.NotificationResponse;
import com.mass.model.AuthenticatedUser;
import com.mass.service.AuthService;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/** 维护单实例用户连接，发送通知并清理失效会话。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationWebSocketHandler extends TextWebSocketHandler {

  private final AuthService auth;

  private final ObjectMapper json;
  private final Clock clock;

  private final Map<String, WebSocketSession> connections = new ConcurrentHashMap<>();

  /** 所属类：NotificationWebSocketHandler。 用途：检查认证后注册并发安全的 WebSocket 连接。 */
  @Override
  public void afterConnectionEstablished(WebSocketSession session) throws Exception {
    AuthenticatedUser actor = (AuthenticatedUser) session.getAttributes().get("actor");
    if (actor == null || !auth.sessionActive(actor)) {
      session.close(CloseStatus.POLICY_VIOLATION);
      return;
    }
    // 连接建立前的消息由 REST 补查，避免登录时把离线历史逐条作为系统通知推送。
    session.getAttributes().put("connectedAt", clock.instant());
    connections.put(session.getId(), new ConcurrentWebSocketSessionDecorator(session, 5000, 65536));
  }

  /** 所属类：NotificationWebSocketHandler。 用途：移除已关闭连接。 */
  @Override
  public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
    connections.remove(session.getId());
  }

  /** 所属类：NotificationWebSocketHandler。 用途：清理传输失败的连接。 */
  @Override
  public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
    connections.remove(session.getId());
    session.close(CloseStatus.SERVER_ERROR);
  }

  /** 所属类：NotificationWebSocketHandler。用途：只向接收人的有效连接发送建立连接后的新通知；历史由 REST 恢复，发送不修改已读状态。 */
  public boolean send(long userId, NotificationResponse payload) throws IOException {
    TextMessage message = new TextMessage(json.writeValueAsString(payload));
    boolean sent = false;
    for (WebSocketSession session : connections.values()) {
      AuthenticatedUser actor = (AuthenticatedUser) session.getAttributes().get("actor");
      if (!actor.userId().equals(userId)) continue;
      if (!auth.sessionActive(actor)) {
        close(session);
        continue;
      }
      Instant connectedAt = (Instant) session.getAttributes().get("connectedAt");
      if (session.isOpen() && !payload.createdAt().isBefore(connectedAt)) {
        session.sendMessage(message);
        sent = true;
      }
    }
    return sent;
  }

  /** 所属类：NotificationWebSocketHandler。 用途：关闭指定会话的 WebSocket 连接。 */
  public void closeSession(String sessionKey) {
    for (WebSocketSession session : connections.values())
      if (((AuthenticatedUser) session.getAttributes().get("actor"))
          .sessionKey()
          .equals(sessionKey)) close(session);
  }

  /** 所属类：NotificationWebSocketHandler。 用途：关闭指定用户的全部 WebSocket 连接。 */
  public void closeUser(long userId) {
    for (WebSocketSession session : connections.values())
      if (((AuthenticatedUser) session.getAttributes().get("actor")).userId().equals(userId))
        close(session);
  }

  /** 所属类：NotificationWebSocketHandler。 用途：清理会话失效或用户停用的连接。 */
  @Scheduled(fixedDelayString = "${mass.session-scan-ms:30000}")
  public void expireSessions() {
    for (WebSocketSession session : connections.values()) {
      try {
        if (!auth.sessionActive((AuthenticatedUser) session.getAttributes().get("actor")))
          close(session);
      } catch (Exception e) {
        log.warn("WebSocket session validation unavailable");
        close(session);
      }
    }
  }

  /** 所属类：NotificationWebSocketHandler。 用途：移除并关闭底层 WebSocket 连接。 */
  private void close(WebSocketSession session) {
    connections.remove(session.getId());
    try {
      session.close(CloseStatus.POLICY_VIOLATION);
    } catch (IOException e) {
      log.debug("Socket close failed");
    }
  }
}
