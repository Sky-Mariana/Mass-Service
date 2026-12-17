package com.mass.integration;

import static org.assertj.core.api.Assertions.*;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.*;
import com.mass.dto.OrganizationSnapshot;
import com.mass.dto.RequirementActionResponse;
import com.mass.dto.RequirementRequests;
import com.mass.entity.NotificationDelivery;
import com.mass.entity.ProductLine;
import com.mass.entity.User;
import com.mass.entity.UserCredential;
import com.mass.job.NotificationDeliveryJob;
import com.mass.mapper.NotificationDeliveryMapper;
import com.mass.mapper.NotificationMapper;
import com.mass.mapper.ProductLineMapper;
import com.mass.mapper.UserCredentialMapper;
import com.mass.mapper.UserMapper;
import com.mass.service.AuthService;
import com.mass.service.OrganizationSyncService;
import com.mass.service.RequirementCommandService;
import java.io.Reader;
import java.net.*;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.*;

/** 使用真实 HTTP、WebSocket、Redis 和 MySQL 验证实时通知、离线恢复、显式已读及控制帧心跳。 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"mass.jobs-enabled=false", "management.server.port=0"})
@EnabledIf("configured")
class RealTransportIT {

  private static final String CACHE_PREFIX =
      "mass:integration:transport:" + UUID.randomUUID() + ":";

  @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;
  @LocalServerPort int port;
  @Autowired AuthService auth;
  @Autowired OrganizationSyncService organizations;
  @Autowired UserMapper users;
  @Autowired UserCredentialMapper credentials;
  @Autowired ProductLineMapper lines;
  @Autowired PasswordEncoder encoder;
  @Autowired ObjectMapper json;
  @Autowired RequirementCommandService requirements;
  @Autowired NotificationDeliveryJob delivery;
  @Autowired NotificationMapper notifications;
  @Autowired NotificationDeliveryMapper deliveries;

  /** 所属类：RealTransportIT。用途：仅在明确提供测试数据库及 Redis 时运行实连验证。 */
  static public boolean configured() {
    return System.getProperty("mass.test.credentials") != null
        && System.getProperty("mass.test.redis-port") != null;
  }

  /** 所属类：RealTransportIT。用途：从仓库外读取凭据，只连接 _test 数据库并隔离 Redis 键前缀。 */
  @DynamicPropertySource
  static public void configuration(DynamicPropertyRegistry p) throws Exception {
    Properties secrets = new Properties();
    try (Reader reader =
        Files.newBufferedReader(Path.of(System.getProperty("mass.test.credentials")))) {
      secrets.load(reader);
    }
    String url =
        System.getProperty(
            "mass.test.jdbc-url",
            "jdbc:mysql://127.0.0.1:3306/mass_quality_codex_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true");
    if (!URI.create(url.substring(5)).getPath().endsWith("_test"))
      throw new IllegalArgumentException("Only _test database is allowed");
    p.add("spring.datasource.url", () -> url);
    p.add("spring.datasource.username", () -> secrets.getProperty("user"));
    p.add("spring.datasource.password", () -> secrets.getProperty("password"));
    p.add("spring.data.redis.port", () -> System.getProperty("mass.test.redis-port"));
    p.add("spring.data.redis.database", () -> 15);
    p.add("mass.redis-key-prefix", () -> CACHE_PREFIX);
  }

  /** 所属类：RealTransportIT。用途：仅删除本测试独有命名空间中的键，不清空 Redis 数据库。 */
  @AfterEach
  public void cleanupCache() {
    var keys = new ArrayList<String>();
    try (var cursor =
        redis.scan(
            org.springframework.data.redis.core.ScanOptions.scanOptions()
                .match(CACHE_PREFIX + "*")
                .count(100)
                .build())) {
      cursor.forEachRemaining(keys::add);
    }
    if (!keys.isEmpty()) redis.delete(keys);
  }

  /** 所属类：RealTransportIT。用途：验证实时帧与 REST DTO 一致，ping/pong 正常，推送后退出再登录仍未读，只有 PATCH 才已读。 */
  @Test
  public void deliveredNotificationStaysUnreadAfterReloginAndPingPongWorks() throws Exception {
    var accounts = createAccounts();
    HttpClient client = HttpClient.newHttpClient();
    String pmToken = login(client, accounts.productUsername());
    String leaderToken = login(client, accounts.leaderUsername());
    NotificationListener listener = new NotificationListener(json);
    WebSocket ws = connect(client, leaderToken, listener);
    try {
      var result = createRequirement(accounts, pmToken);
      delivery.dispatch();
      JsonNode message = listener.messages.poll(5, TimeUnit.SECONDS);
      assertThat(message).isNotNull();
      assertThat(message.path("requirementId").asText())
          .isEqualTo(result.requirementId().toString());
      assertThat(message.path("notificationId").isTextual()).isTrue();
      assertThat(message.path("eventType").asText()).isEqualTo("SUBMITTED");
      assertThat(message.path("title").asText()).isNotBlank();
      assertThat(message.path("body").asText()).isNotBlank();
      assertThat(Instant.parse(message.path("createdAt").asText())).isNotNull();
      assertThat(message.path("read").asBoolean()).isFalse();
      assertThat(notifications.selectById(message.path("notificationId").asLong()).getReadAt())
          .isNull();
      assertThat(
              api(client, leaderToken, "GET", "/notifications/unread-count")
                  .path("data")
                  .path("count")
                  .asInt())
          .isEqualTo(1);
      assertThat(
              api(client, leaderToken, "GET", "/notifications?unread=true&page=1&pageSize=1")
                  .path("data")
                  .path("items")
                  .get(0))
          .isEqualTo(message);

      ws.sendPing(ByteBuffer.wrap("mass-heartbeat".getBytes(StandardCharsets.UTF_8)))
          .get(5, TimeUnit.SECONDS);
      assertThat(listener.pong.get(5, TimeUnit.SECONDS)).isEqualTo("mass-heartbeat");
      assertThat(api(client, leaderToken, "POST", "/auth/logout").get("data").isNull()).isTrue();
      assertThat(listener.closed.get(5, TimeUnit.SECONDS)).isEqualTo(1008);
      assertThat(auth.authenticate(leaderToken)).isNull();

      String restoredToken = login(client, accounts.leaderUsername());
      try {
        assertThat(
                api(client, restoredToken, "GET", "/notifications/unread-count")
                    .path("data")
                    .path("count")
                    .asInt())
            .isEqualTo(1);
        var restored =
            api(client, restoredToken, "GET", "/notifications?unread=true&page=1&pageSize=1")
                .path("data")
                .path("items")
                .get(0);
        assertThat(restored).isEqualTo(message);
        assertThat(
                api(
                        client,
                        restoredToken,
                        "PATCH",
                        "/notifications/" + message.path("notificationId").asText() + "/read")
                    .get("data")
                    .isNull())
            .isTrue();
        assertThat(
                api(client, restoredToken, "GET", "/notifications/unread-count")
                    .path("data")
                    .path("count")
                    .asInt())
            .isZero();
        assertThat(notifications.selectById(message.path("notificationId").asLong()).getReadAt())
            .isNotNull();
      } finally {
        logoutIfActive(restoredToken);
      }
    } finally {
      ws.abort();
      logoutIfActive(pmToken);
      logoutIfActive(leaderToken);
    }
  }

  /** 所属类：RealTransportIT。用途：验证未登录期间的历史由 REST 恢复，即使投递任务重试也不向新连接重放历史；新加急则实时推送。 */
  @Test
  public void offlineHistoryUsesRestWhileNewUrgeUsesTheReconnectedSocket() throws Exception {
    var accounts = createAccounts();
    HttpClient client = HttpClient.newHttpClient();
    String pmToken = login(client, accounts.productUsername());
    var requirement = createRequirement(accounts, pmToken);
    delivery.dispatch();

    String leaderToken = login(client, accounts.leaderUsername());
    var history =
        api(client, leaderToken, "GET", "/notifications?unread=true&page=1&pageSize=1")
            .path("data")
            .path("items")
            .get(0);
    assertThat(history.path("eventType").asText()).isEqualTo("SUBMITTED");
    assertThat(
            api(client, leaderToken, "GET", "/notifications/unread-count")
                .path("data")
                .path("count")
                .asInt())
        .isEqualTo(1);
    NotificationListener listener = new NotificationListener(json);
    WebSocket ws = connect(client, leaderToken, listener);
    try {
      deliveries.update(
          null,
          new UpdateWrapper<NotificationDelivery>()
              .eq("notification_id", history.path("notificationId").asLong())
              .set("next_attempt_at", Instant.now().minusSeconds(1)));
      delivery.dispatch();
      assertThat(listener.messages.poll(300, TimeUnit.MILLISECONDS)).isNull();
      assertThat(notifications.selectById(history.path("notificationId").asLong()).getReadAt())
          .isNull();

      requirements.urge(
          auth.authenticate(pmToken),
          requirement.requirementId(),
          new RequirementRequests.Urge(1, "reconnect-urge-" + UUID.randomUUID()));
      delivery.dispatch();
      var live = listener.messages.poll(5, TimeUnit.SECONDS);
      assertThat(live).isNotNull();
      assertThat(live.path("eventType").asText()).isEqualTo("URGED");
      assertThat(live.path("requirementId").asText())
          .isEqualTo(requirement.requirementId().toString());
      assertThat(live.path("notificationId").asText())
          .isNotEqualTo(history.path("notificationId").asText());
      assertThat(
              api(client, leaderToken, "GET", "/notifications/unread-count")
                  .path("data")
                  .path("count")
                  .asInt())
          .isEqualTo(2);
    } finally {
      ws.abort();
      logoutIfActive(pmToken);
      logoutIfActive(leaderToken);
    }
  }

  /** 所属类：RealTransportIT。用途：在测试库创建唯一产线及两种角色，避免与其他测试账号混淆。 */
  private TransportAccounts createAccounts() {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    String pm = "pm-" + suffix, leader = "leader-" + suffix, lineCode = "line-" + suffix;
    organizations.synchronize(
        new OrganizationSnapshot(
            false,
            List.of(),
            List.of(
                new OrganizationSnapshot.UserItem(
                    pm, pm, pm, null, null, true, Set.of("PRODUCT_MANAGER")),
                new OrganizationSnapshot.UserItem(
                    leader, leader, leader, null, null, true, Set.of("PRODUCT_LEADER"))),
            List.of(
                new OrganizationSnapshot.LineItem(lineCode, lineCode, leader, true, Set.of(pm)))));
    for (String external : List.of(pm, leader)) {
      User user = users.selectOne(new QueryWrapper<User>().eq("external_user_id", external));
      UserCredential credential = new UserCredential();
      credential.setUserId(user.getId());
      credential.setUsername(external);
      credential.setPasswordHash(encoder.encode("Transport-test-123"));
      credentials.insert(credential);
    }
    long lineId =
        lines.selectOne(new QueryWrapper<ProductLine>().eq("line_code", lineCode)).getId();
    return new TransportAccounts(pm, leader, lineId);
  }

  /** 所属类：RealTransportIT。用途：生成有真实提交、事件、消息与 Outbox 的测试需求，不模拟通知接口响应。 */
  private RequirementActionResponse createRequirement(TransportAccounts accounts, String pmToken) {
    var content =
        new RequirementRequests.Content(
            accounts.productLineId(),
            "通知对接验证",
            "业务方",
            "业务诉求",
            "https://example.com/document",
            LocalDate.now().plusDays(1),
            LocalDate.now().plusDays(3),
            OffsetDateTime.now().plusHours(1));
    return requirements.create(
        auth.authenticate(pmToken),
        new RequirementRequests.Create(content, "transport-" + UUID.randomUUID()));
  }

  /** 所属类：RealTransportIT。用途：按 Electron 相同约定携带 Bearer 头和允许的 Origin 建立 WebSocket。 */
  private WebSocket connect(HttpClient client, String token, NotificationListener listener)
      throws Exception {
    return client
        .newWebSocketBuilder()
        .header("Authorization", "Bearer " + token)
        .header("Origin", "http://localhost:3000")
        .buildAsync(URI.create("ws://localhost:" + port + "/ws/notifications"), listener)
        .get(5, TimeUnit.SECONDS);
  }

  /** 所属类：RealTransportIT。用途：调用真实 REST 接口并检查统一成功响应，允许显式 data:null。 */
  private JsonNode api(HttpClient client, String token, String method, String path)
      throws Exception {
    var response =
        client.send(
            HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                .header("Authorization", "Bearer " + token)
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).isEqualTo(200);
    var body = json.readTree(response.body());
    assertThat(body.path("code").asInt()).isZero();
    return body;
  }

  /** 所属类：RealTransportIT。用途：通过真实 HTTP 登录读取会话 Token，凭据只用于当前测试。 */
  private String login(HttpClient client, String username) throws Exception {
    String body =
        json.writeValueAsString(Map.of("username", username, "password", "Transport-test-123"));
    var response =
        client.send(
            HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).isEqualTo(200);
    return json.readTree(response.body()).path("data").path("token").asText();
  }

  /** 所属类：RealTransportIT。用途：清理仍有效的测试会话，避免测试后遗留可用 Token。 */
  private void logoutIfActive(String token) {
    var active = auth.authenticate(token);
    if (active != null) auth.logout(active);
  }

  /** 真实传输测试的产品账号、负责人账号及产线标识。 */
  private record TransportAccounts(
      String productUsername, String leaderUsername, Long productLineId) {}

  /** 拼接 WebSocket 分片，分别收集通知、pong 控制帧和关闭状态，不使用自定义 JSON 心跳。 */
  static class NotificationListener implements WebSocket.Listener {
    final BlockingQueue<JsonNode> messages = new LinkedBlockingQueue<>();
    final CompletableFuture<Integer> closed = new CompletableFuture<>();
    final CompletableFuture<String> pong = new CompletableFuture<>();
    final StringBuilder pending = new StringBuilder();
    final ObjectMapper json;

    /** 所属类：NotificationListener。用途：初始化通知帧解析器。 */
    public NotificationListener(ObjectMapper json) {
      this.json = json;
    }

    /** 所属类：NotificationListener。用途：连接建立后申请读取消息或控制帧。 */
    @Override
    public void onOpen(WebSocket ws) {
      ws.request(1);
    }

    /** 所属类：NotificationListener。用途：合并文本分片并放入通知队列，不把任何接收动作标记为已读。 */
    @Override
    public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
      pending.append(data);
      if (last) {
        try {
          messages.add(json.readTree(pending.toString()));
        } catch (Exception e) {
          throw new IllegalStateException(e);
        }
        pending.setLength(0);
      }
      ws.request(1);
      return null;
    }

    /** 所属类：NotificationListener。用途：记录服务端对 ping 的协议级 pong 响应。 */
    @Override
    public CompletionStage<?> onPong(WebSocket ws, ByteBuffer message) {
      pong.complete(StandardCharsets.UTF_8.decode(message).toString());
      ws.request(1);
      return null;
    }

    /** 所属类：NotificationListener。用途：记录退出登录引发的服务端连接关闭。 */
    @Override
    public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
      closed.complete(status);
      return null;
    }
  }
}
