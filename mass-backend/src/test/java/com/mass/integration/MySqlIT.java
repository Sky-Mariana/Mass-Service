package com.mass.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mass.common.exception.BusinessException;
import com.mass.dto.NotificationResponse;
import com.mass.dto.OrganizationSnapshot;
import com.mass.dto.RequirementActionResponse;
import com.mass.dto.RequirementQueryRequest;
import com.mass.dto.RequirementRequests;
import com.mass.entity.RequirementEvent;
import com.mass.entity.User;
import com.mass.entity.UserCredential;
import com.mass.job.ApprovalOverdueJob;
import com.mass.job.NotificationDeliveryJob;
import com.mass.mapper.NotificationDeliveryMapper;
import com.mass.mapper.NotificationMapper;
import com.mass.mapper.RequirementEventMapper;
import com.mass.mapper.RequirementMapper;
import com.mass.mapper.RequirementSubmissionMapper;
import com.mass.mapper.UserCredentialMapper;
import com.mass.mapper.UserMapper;
import com.mass.model.AuthenticatedUser;
import com.mass.service.AuthService;
import com.mass.service.BatchApprovalService;
import com.mass.service.OrganizationSyncService;
import com.mass.service.RequirementCommandService;
import com.mass.service.RequirementQueryService;
import com.mass.service.TokenSessionStore;
import com.mass.websocket.NotificationWebSocketHandler;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.MySQLContainer;

/** 真实 MySQL 集成测试，验证事务、并发、权限与状态机；只操作独立 _test 数据库。 */
@SpringBootTest(
    properties = {
      "mass.jobs-enabled=false",
      "management.health.redis.enabled=false",
      "springdoc.api-docs.enabled=true"
    })
@AutoConfigureMockMvc
@Import(MySqlIT.TestDependencies.class)
@EnabledIf("databaseAvailable")
class MySqlIT {

  private static MySQLContainer<?> container;

  @Autowired RequirementCommandService service;

  @Autowired RequirementQueryService reader;

  @Autowired RequirementMapper requirements;

  @Autowired RequirementSubmissionMapper submissions;

  @Autowired RequirementEventMapper events;

  @Autowired NotificationMapper notifications;

  @Autowired NotificationDeliveryMapper deliveries;

  @Autowired NotificationDeliveryJob deliveryWorker;

  @Autowired ApprovalOverdueJob overdue;

  @Autowired BatchApprovalService approvals;

  @Autowired OrganizationSyncService organizations;

  @Autowired UserMapper users;

  @Autowired UserCredentialMapper credentials;

  @Autowired PasswordEncoder passwords;

  @Autowired AuthService auth;

  @Autowired JdbcTemplate jdbc;

  @Autowired MutableClock clock;

  @Autowired MemorySessions sessions;

  @Autowired MockMvc mvc;
  @Autowired TransactionTemplate transactions;

  @Autowired com.fasterxml.jackson.databind.ObjectMapper json;

  @MockitoBean NotificationWebSocketHandler socket;

  private AuthenticatedUser pm, leader, otherPm, otherLeader, developer;

  private long line;

  /** 所属类：MySqlIT。 用途：执行 databaseAvailable 操作，供当前模块或测试场景使用。 */
  static public boolean databaseAvailable() {
    return System.getProperty("mass.test.credentials") != null
        || System.getProperty("mass.test.jdbc-url") != null
        || DockerClientFactory.instance().isDockerAvailable();
  }

  /** 所属类：MySqlIT。 用途：执行 database 操作，供当前模块或测试场景使用。 */
  @DynamicPropertySource
  static public void database(DynamicPropertyRegistry properties) throws IOException {
    String url = System.getProperty("mass.test.jdbc-url");
    Properties secrets = new Properties();
    String file = System.getProperty("mass.test.credentials");
    if (file != null)
      try (Reader input = Files.newBufferedReader(Path.of(file))) {
        secrets.load(input);
      }
    if (url == null && file == null) {
      container = new MySQLContainer<>("mysql:8.4").withDatabaseName("mass_quality_test");
      container.start();
      url = container.getJdbcUrl();
      secrets.setProperty("user", container.getUsername());
      secrets.setProperty("password", container.getPassword());
    }
    if (url == null)
      url =
          "jdbc:mysql://127.0.0.1:3306/mass_quality_codex_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true";
    String database = java.net.URI.create(url.substring(5)).getPath();
    if (database == null || !database.endsWith("_test"))
      throw new IllegalArgumentException("集成测试只允许使用名称以 _test 结尾的数据库");
    String jdbcUrl = url;
    properties.add("spring.datasource.url", () -> jdbcUrl);
    properties.add(
        "spring.datasource.username",
        () -> secrets.getProperty("user", System.getProperty("mass.test.jdbc-user", "root")));
    properties.add(
        "spring.datasource.password",
        () ->
            secrets.getProperty(
                "password", System.getenv().getOrDefault("MASS_TEST_DB_PASSWORD", "")));
  }

  /** 所属类：MySqlIT。 用途：执行 prepare 操作，供当前模块或测试场景使用。 */
  @BeforeEach
  public void prepare() {
    for (String table :
        List.of(
            "notification_delivery",
            "notification",
            "requirement_event",
            "requirement_urge_log",
            "requirement_review_round",
            "requirement_submission",
            "requirement",
            "product_line_member",
            "product_line",
            "user_role",
            "user_credential",
            "user",
            "department")) jdbc.update("DELETE FROM mass_" + table);
    sessions.clear();
    reset(socket);
    clock.set(Instant.parse("2026-12-11T06:00:00Z"));
    organizations.synchronize(snapshot(true, true));
    pm = actor("pm1", "PRODUCT_MANAGER");
    leader = actor("leader1", "PRODUCT_LEADER");
    otherPm = actor("pm2", "PRODUCT_MANAGER");
    otherLeader = actor("leader2", "PRODUCT_LEADER");
    developer = actor("dev", "DEVELOPER");
    line = jdbc.queryForObject("SELECT id FROM mass_product_line WHERE line_code='L1'", Long.class);
  }

  /** 所属类：MySqlIT。 用途：执行 snapshot 操作，供当前模块或测试场景使用。 */
  private OrganizationSnapshot snapshot(boolean complete, boolean includePm) {
    var items = new ArrayList<OrganizationSnapshot.UserItem>();
    items.add(user("leader1", "PRODUCT_LEADER"));
    items.add(user("leader2", "PRODUCT_LEADER"));
    if (includePm) items.add(user("pm1", "PRODUCT_MANAGER"));
    items.add(user("pm2", "PRODUCT_MANAGER"));
    items.add(user("dev", "DEVELOPER"));
    return new OrganizationSnapshot(
        complete,
        List.of(new OrganizationSnapshot.DepartmentItem("d", null, "产品中心", true)),
        items,
        List.of(
            new OrganizationSnapshot.LineItem(
                "L1", "产线一", "leader1", true, includePm ? Set.of("pm1") : Set.of()),
            new OrganizationSnapshot.LineItem("L2", "产线二", "leader2", true, Set.of("pm2"))));
  }

  /** 所属类：MySqlIT。 用途：执行 user 操作，供当前模块或测试场景使用。 */
  private OrganizationSnapshot.UserItem user(String id, String role) {
    return new OrganizationSnapshot.UserItem(id, id, id, "d", null, true, Set.of(role));
  }

  /** 所属类：MySqlIT。 用途：把用户与当前角色转换为内部认证上下文。 */
  private AuthenticatedUser actor(String external, String role) {
    User u = users.selectOne(new QueryWrapper<User>().eq("external_user_id", external));
    return new AuthenticatedUser(u.getId(), u.getDisplayName(), Set.of(role), null);
  }

  /** 所属类：MySqlIT。 用途：执行 content 操作，供当前模块或测试场景使用。 */
  private RequirementRequests.Content content(String title) {
    return new RequirementRequests.Content(
        line,
        title,
        "业务部门",
        "规范化管理",
        "https://example.com/requirement",
        LocalDate.of(2026, 12, 20),
        LocalDate.of(2026, 12, 25),
        OffsetDateTime.parse("2026-12-12T10:00:00+08:00"));
  }

  /** 所属类：MySqlIT。 用途：执行 create 操作，供当前模块或测试场景使用。 */
  private RequirementActionResponse create() {
    return service.create(
        pm, new RequirementRequests.Create(content("需求"), UUID.randomUUID().toString()));
  }

  /** 所属类：MySqlIT。 用途：执行 decision 操作，供当前模块或测试场景使用。 */
  private RequirementRequests.Decision decision(
      RequirementActionResponse r, String key, String reason) {
    return new RequirementRequests.Decision(r.submissionNo(), r.rowVersion(), key, reason);
  }

  /** 所属类：MySqlIT。 用途：执行 lifecycleKeepsEveryReviewRoundAndEndsAtReviewed 操作，供当前模块或测试场景使用。 */
  @Test
  public void lifecycleKeepsEveryReviewRoundAndEndsAtReviewed() {
    RequirementActionResponse r = create();
    Long originalId = r.requirementId();
    assertThatThrownBy(() -> reader.detail(developer, originalId))
        .isInstanceOf(BusinessException.class);
    r = service.decide(leader, r.requirementId(), decision(r, "approve", null), true);
    assertThat(reader.detail(developer, r.requirementId()).requirement().getStatus())
        .isEqualTo("PENDING_REVIEW");
    r =
        service.review(
            pm,
            r.requirementId(),
            new RequirementRequests.Review(
                1, 1, r.rowVersion(), "review1", RequirementRequests.ReviewResult.FAILED, null));
    assertThat(r.roundNo()).isEqualTo(2);
    r =
        service.review(
            pm,
            r.requirementId(),
            new RequirementRequests.Review(
                1, 2, r.rowVersion(), "review2", RequirementRequests.ReviewResult.FAILED, "再次调整"));
    r =
        service.review(
            pm,
            r.requirementId(),
            new RequirementRequests.Review(
                1, 3, r.rowVersion(), "review3", RequirementRequests.ReviewResult.PASSED, null));
    assertThat(r.status()).isEqualTo("REVIEWED");
    assertThat(reader.reviews(pm, r.requirementId())).hasSize(3);
    RequirementActionResponse terminal = r;
    assertThatThrownBy(
            () ->
                service.review(
                    pm,
                    terminal.requirementId(),
                    new RequirementRequests.Review(
                        1,
                        3,
                        terminal.rowVersion(),
                        "review4",
                        RequirementRequests.ReviewResult.PASSED,
                        null)))
        .isInstanceOf(BusinessException.class);
  }

  /** 所属类：MySqlIT。 用途：执行 resubmissionRetainsIdentitySnapshotsAndUrgeCooldown 操作，供当前模块或测试场景使用。 */
  @Test
  public void resubmissionRetainsIdentitySnapshotsAndUrgeCooldown() {
    var original = create();
    var urged =
        service.urge(pm, original.requirementId(), new RequirementRequests.Urge(1, "urge1"));
    var rejected =
        service.decide(leader, original.requirementId(), decision(urged, "reject", "补充说明"), false);
    var r =
        service.resubmit(
            pm,
            original.requirementId(),
            new RequirementRequests.Resubmit(
                content("修改后的需求"), 1, rejected.rowVersion(), "resubmit"));
    assertThat(r.requirementNo()).isEqualTo(original.requirementNo());
    assertThat(r.submissionNo()).isEqualTo(2);
    assertThat(reader.submissions(pm, r.requirementId())).hasSize(2);
    assertThat(reader.submissions(pm, r.requirementId()).get(1).getContentSnapshot())
        .contains("需求")
        .doesNotContain("修改后的需求");
    assertThatThrownBy(
            () -> service.urge(pm, r.requirementId(), new RequirementRequests.Urge(2, "urge2")))
        .isInstanceOfSatisfying(
            BusinessException.class, e -> assertThat(e.status().value()).isEqualTo(429));
    clock.advance(Duration.ofSeconds(30));
    assertThat(
            service
                .urge(pm, r.requirementId(), new RequirementRequests.Urge(2, "urge2"))
                .nextAllowedAt())
        .isEqualTo(clock.instant().plusSeconds(30));
    assertThatThrownBy(
            () ->
                service.decide(
                    leader, r.requirementId(), decision(original, "old-batch", null), true))
        .isInstanceOf(BusinessException.class);
  }

  /** 所属类：MySqlIT。 用途：执行 firstSubmissionIsIdempotentEvenWhenConcurrent 操作，供当前模块或测试场景使用。 */
  @Test
  public void firstSubmissionIsIdempotentEvenWhenConcurrent() throws Exception {
    var input = new RequirementRequests.Create(content("并发提需"), "same-create");
    List<Object> results = race(() -> service.create(pm, input), () -> service.create(pm, input));
    assertThat(results).allMatch(RequirementActionResponse.class::isInstance);
    assertThat(((RequirementActionResponse) results.get(0)).requirementId())
        .isEqualTo(((RequirementActionResponse) results.get(1)).requirementId());
    assertThat(requirements.selectCount(null)).isEqualTo(1);
    assertThat(notifications.selectCount(null)).isEqualTo(1);
    assertThatThrownBy(
            () ->
                service.create(pm, new RequirementRequests.Create(content("不同内容"), "same-create")))
        .isInstanceOf(BusinessException.class);
  }

  /** 所属类：MySqlIT。 用途：执行 competingApprovalsOnlyCommitOnce 操作，供当前模块或测试场景使用。 */
  @Test
  public void competingApprovalsOnlyCommitOnce() throws Exception {
    var r = create();
    List<Object> result =
        race(
            () -> service.decide(leader, r.requirementId(), decision(r, "a", null), true),
            () -> service.decide(leader, r.requirementId(), decision(r, "b", "不通过"), false));
    assertThat(result.stream().filter(RequirementActionResponse.class::isInstance).count())
        .isEqualTo(1);
    assertThat(result.stream().filter(BusinessException.class::isInstance).count()).isEqualTo(1);
    assertThat(events.selectCount(null)).isEqualTo(2);
  }

  /** 所属类：MySqlIT。 用途：执行 urgeIsLimitedUnderConcurrencyAndRetriesReplay 操作，供当前模块或测试场景使用。 */
  @Test
  public void urgeIsLimitedUnderConcurrencyAndRetriesReplay() throws Exception {
    var r = create();
    List<Object> result =
        race(
            () -> service.urge(pm, r.requirementId(), new RequirementRequests.Urge(1, "a")),
            () -> service.urge(pm, r.requirementId(), new RequirementRequests.Urge(1, "b")));
    assertThat(result.stream().filter(RequirementActionResponse.class::isInstance).count())
        .isEqualTo(1);
    String accepted = result.get(0) instanceof RequirementActionResponse ? "a" : "b";
    assertThat(
            service
                .urge(pm, r.requirementId(), new RequirementRequests.Urge(1, accepted))
                .rowVersion())
        .isEqualTo(1L);
    assertThat(events.selectCount(new QueryWrapper<RequirementEvent>().eq("event_type", "URGED")))
        .isEqualTo(1);
  }

  /**
   * 所属类：MySqlIT。 用途：执行 batchUsesIndependentTransactionsAndReturnsPartialSuccess 操作，供当前模块或测试场景使用。
   */
  @Test
  public void batchUsesIndependentTransactionsAndReturnsPartialSuccess() {
    var r = create();
    var batch =
        new RequirementRequests.Batch(
            List.of(
                new RequirementRequests.BatchItem(r.requirementId(), decision(r, "good", null)),
                new RequirementRequests.BatchItem(9999999L, decision(r, "bad", null))),
            null);
    var result = approvals.batch(leader, batch, true);
    assertThat(result.get(0).success()).isTrue();
    assertThat(result.get(1).success()).isFalse();
    assertThat(requirements.selectById(r.requirementId()).getStatus()).isEqualTo("PENDING_REVIEW");
  }

  /** 所属类：MySqlIT。 用途：执行 unauthorizedActionsAndHistoriesAreBlocked 操作，供当前模块或测试场景使用。 */
  @Test
  public void unauthorizedActionsAndHistoriesAreBlocked() {
    var r = create();
    assertThatThrownBy(
            () -> service.decide(otherLeader, r.requirementId(), decision(r, "cross", null), true))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(
            () ->
                service.urge(otherPm, r.requirementId(), new RequirementRequests.Urge(1, "cross")))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> reader.submissions(otherPm, r.requirementId()))
        .isInstanceOf(BusinessException.class);
    service.decide(leader, r.requirementId(), decision(r, "approve", null), true);
    assertThat(reader.list(developer, new RequirementQueryRequest(), "REVIEW").total())
        .isEqualTo(1);
    assertThat(reader.list(otherPm, new RequirementQueryRequest(), "ALL").total()).isZero();
  }

  /** 所属类：MySqlIT。 用途：执行 overdueIsDeduplicatedAndDoesNotChangeStatus 操作，供当前模块或测试场景使用。 */
  @Test
  public void overdueIsDeduplicatedAndDoesNotChangeStatus() throws Exception {
    var r = create();
    clock.advance(Duration.ofHours(6));
    assertThat(overdue.scan()).isZero();
    clock.advance(Duration.ofMillis(1));
    race(() -> overdue.scan(), () -> overdue.scan());
    assertThat(
            events.selectCount(
                new QueryWrapper<RequirementEvent>().eq("event_type", "APPROVAL_OVERDUE")))
        .isEqualTo(1);
    assertThat(notifications.selectCount(null)).isEqualTo(3);
    assertThat(requirements.selectById(r.requirementId()).getStatus())
        .isEqualTo("PENDING_APPROVAL");
  }

  /** 所属类：MySqlIT。 用途：执行 eventFailureRollsBackApprovalAndNewReviewRound 操作，供当前模块或测试场景使用。 */
  @Test
  public void eventFailureRollsBackApprovalAndNewReviewRound() {
    var r = create();
    // A database trigger makes notification insertion fail after the approval mutation and event
    // insert.
    jdbc.execute(
        "CREATE TRIGGER mass_test_fail_notification BEFORE INSERT ON mass_notification FOR EACH ROW"
            + " SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='test rollback'");
    try {
      assertThatThrownBy(
              () -> service.decide(leader, r.requirementId(), decision(r, "rollback", null), true))
          .isInstanceOf(RuntimeException.class);
    } finally {
      jdbc.execute("DROP TRIGGER mass_test_fail_notification");
    }
    assertThat(requirements.selectById(r.requirementId()).getStatus())
        .isEqualTo("PENDING_APPROVAL");
    assertThat(reader.reviews(pm, r.requirementId())).isEmpty();
    assertThat(events.selectCount(null)).isEqualTo(1);
  }

  /** 所属类：MySqlIT。 用途：执行 outboxLeasesRecoverAndStaleWorkersCannotComplete 操作，供当前模块或测试场景使用。 */
  @Test
  public void outboxLeasesRecoverAndStaleWorkersCannotComplete() {
    create();
    var first = deliveryWorker.claim().getFirst();
    assertThat(deliveryWorker.claim()).isEmpty();
    clock.advance(Duration.ofSeconds(31));
    var recovered = deliveryWorker.claim().getFirst();
    assertThat(recovered.getAttemptCount()).isEqualTo(2);
    deliveryWorker.finish(first, true, null);
    assertThat(deliveries.selectById(first.getNotificationId()).getDispatchStatus())
        .isEqualTo("IN_FLIGHT");
    deliveryWorker.finish(recovered, true, null);
    assertThat(deliveries.selectById(first.getNotificationId()).getDispatchStatus())
        .isEqualTo("SENT");
  }

  /** 所属类：MySqlIT。 用途：执行 offlineDeliveryStopsRetryingAndKeepsInbox 操作，供当前模块或测试场景使用。 */
  @Test
  public void offlineDeliveryStopsRetryingAndKeepsInbox() throws Exception {
    create();
    when(socket.send(anyLong(), any())).thenReturn(false);
    for (int i = 0; i < 5; i++) {
      deliveryWorker.dispatch();
      clock.advance(Duration.ofMinutes(10));
    }
    assertThat(deliveries.selectList(null).getFirst().getDispatchStatus()).isEqualTo("FAILED");
    assertThat(notifications.selectList(null).getFirst().getReadAt()).isNull();
  }

  /**
   * 所属类：MySqlIT。 用途：执行 incompleteSyncNeverDisablesMissingUsersButCompleteSyncDoes 操作，供当前模块或测试场景使用。
   */
  @Test
  public void incompleteSyncNeverDisablesMissingUsersButCompleteSyncDoes() {
    organizations.synchronize(snapshot(false, false));
    assertThat(users.selectById(pm.userId()).getIsActive()).isEqualTo(1);
    organizations.synchronize(snapshot(true, false));
    assertThat(users.selectById(pm.userId()).getIsActive()).isZero();
    verify(socket).closeUser(pm.userId());
  }

  /** 所属类：MySqlIT。 用途：执行 invalidDepartmentTreeRollsBackTheWholeSnapshot 操作，供当前模块或测试场景使用。 */
  @Test
  public void invalidDepartmentTreeRollsBackTheWholeSnapshot() {
    var invalid =
        new OrganizationSnapshot(
            true,
            List.of(
                new OrganizationSnapshot.DepartmentItem("x", "y", "x", true),
                new OrganizationSnapshot.DepartmentItem("y", "x", "y", true)),
            List.of(),
            List.of());
    assertThatThrownBy(() -> organizations.synchronize(invalid))
        .isInstanceOf(BusinessException.class);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mass_department", Integer.class))
        .isEqualTo(1);
    assertThat(users.selectById(pm.userId()).getIsActive()).isEqualTo(1);
  }

  /** 所属类：MySqlIT。 用途：执行 bearerAuthenticationLogoutAndNotificationOwnership 操作，供当前模块或测试场景使用。 */
  @Test
  public void bearerAuthenticationLogoutAndNotificationOwnership() throws Exception {
    UserCredential c = new UserCredential();
    c.setUserId(pm.userId());
    c.setUsername("ProductUser");
    c.setPasswordHash(passwords.encode("Test-password-123"));
    credentials.insert(c);
    var login = auth.login("ProductUser", "Test-password-123", "127.0.0.1");
    assertThat(auth.authenticate(login.token()).userId()).isEqualTo(pm.userId());
    mvc.perform(get("/api/v1/requirements")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/requirements").header("Authorization", "Bearer " + login.token()))
        .andExpect(status().isOk());
    create();
    long leaderNotification = notifications.selectList(null).getFirst().getId();
    mvc.perform(
            patch("/api/v1/notifications/" + leaderNotification + "/read")
                .header("Authorization", "Bearer " + login.token()))
        .andExpect(status().isNotFound());
    mvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + login.token()))
        .andExpect(status().isOk());
    assertThat(auth.authenticate(login.token())).isNull();
    assertThatThrownBy(() -> auth.login("productuser", "Test-password-123", "127.0.0.1"))
        .isInstanceOf(BusinessException.class);
  }

  /** 所属类：MySqlIT。 用途：执行 openapiIsGeneratedAndBigintValuesAreStrings 操作，供当前模块或测试场景使用。 */
  @Test
  public void openapiIsGeneratedAndBigintValuesAreStrings() throws Exception {
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/requirements']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/notifications/{notificationId}/read']").exists())
        .andExpect(
            jsonPath("$.components.schemas.NotificationResponse.properties.notificationId.type")
                .value("string"))
        .andExpect(
            jsonPath("$.components.schemas.NotificationResponse.properties.requirementId.type")
                .value("string"));
    var r = create();
    assertThat(json.readTree(json.writeValueAsString(r)).get("requirementId").isTextual()).isTrue();
    assertThat(json.readTree(json.writeValueAsString(r)).get("rowVersion").isTextual()).isTrue();
  }

  /** 所属类：MySqlIT。用途：验证负责人完全离线时仍保存提报和加急通知，投递耗尽后登录及再登录仍能恢复未读。 */
  @Test
  public void offlineLeaderRestoresSubmissionAndUrgeAfterLoginUntilExplicitlyRead() throws Exception {
    var r = create();
    var urge = new RequirementRequests.Urge(1, "offline-urge");
    service.urge(pm, r.requirementId(), urge);
    service.urge(pm, r.requirementId(), urge);
    assertThat(notifications.selectCount(null)).isEqualTo(2);
    assertThat(sessions.store).isEmpty();
    when(socket.send(anyLong(), any())).thenReturn(false);
    for (int i = 0; i < 5; i++) {
      deliveryWorker.dispatch();
      clock.advance(Duration.ofMinutes(10));
    }
    assertThat(deliveries.selectList(null)).allMatch(d -> "FAILED".equals(d.getDispatchStatus()));

    String token = loginUser(leader, "offline-leader");
    expectUnread(token, 2);
    var page = inbox(token, true, 1, 1);
    assertThat(page.path("total").asInt()).isEqualTo(2);
    var latest = page.path("items").get(0);
    assertThat(latest.path("eventType").asText()).isEqualTo("URGED");
    assertThat(latest.path("notificationId").isTextual()).isTrue();
    assertThat(latest.path("requirementId").asText()).isEqualTo(r.requirementId().toString());
    assertThat(latest.path("read").asBoolean()).isFalse();
    assertThat(Instant.parse(latest.path("createdAt").asText())).isNotNull();
    assertThat(latest.has("eventId")).isFalse();
    assertThat(notifications.selectList(null)).allMatch(n -> n.getReadAt() == null);

    auth.logout(auth.authenticate(token));
    token = auth.login("offline-leader", "Inbox-test-123", "127.0.0.1").token();
    expectUnread(token, 2);
    long notificationId = latest.path("notificationId").asLong();
    var readResponse =
        mvc.perform(
                patch("/api/v1/notifications/" + notificationId + "/read")
                    .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(json.readTree(readResponse.getResponse().getContentAsString()).get("data").isNull())
        .isTrue();
    Instant firstRead = notifications.selectById(notificationId).getReadAt();
    clock.advance(Duration.ofMinutes(1));
    mvc.perform(
            patch("/api/v1/notifications/" + notificationId + "/read")
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk());
    assertThat(notifications.selectById(notificationId).getReadAt()).isEqualTo(firstRead);
    expectUnread(token, 1);
    assertThat(inbox(token, true, 1, 10).path("items").size()).isEqualTo(1);
    mvc.perform(patch("/api/v1/notifications/read-all").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk());
    auth.logout(auth.authenticate(token));
    token = auth.login("offline-leader", "Inbox-test-123", "127.0.0.1").token();
    expectUnread(token, 0);
    assertThat(inbox(token, false, 1, 10).path("total").asInt()).isEqualTo(2);
  }

  /** 所属类：MySqlIT。用途：分别验证离线产品恢复审批通过或驳回消息；两种角色的消息和已读操作严格隔离。 */
  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  public void offlineProductRestoresApprovalResultAndCannotReadLeaderInbox(boolean approve)
      throws Exception {
    var r = create();
    service.decide(
        leader,
        r.requirementId(),
        decision(r, "offline-decision", approve ? null : "补充诉求"),
        approve);
    assertThat(sessions.store).isEmpty();
    String productToken = loginUser(pm, "offline-product");
    String leaderToken = loginUser(leader, "approval-leader");
    expectUnread(productToken, 1);
    expectUnread(leaderToken, 1);
    var productMessage = inbox(productToken, true, 1, 1).path("items").get(0);
    assertThat(productMessage.path("eventType").asText())
        .isEqualTo(approve ? "APPROVED" : "REJECTED");
    var leaderMessage = inbox(leaderToken, true, 1, 1).path("items").get(0);
    mvc.perform(
            patch(
                    "/api/v1/notifications/"
                        + leaderMessage.path("notificationId").asText()
                        + "/read")
                .header("Authorization", "Bearer " + productToken))
        .andExpect(status().isNotFound());
    mvc.perform(
            get("/api/v1/notifications")
                .param("recipientUserId", leader.userId().toString())
                .header("Authorization", "Bearer " + productToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(
            jsonPath("$.data.items[0].notificationId")
                .value(productMessage.path("notificationId").asText()));
    mvc.perform(
            patch("/api/v1/notifications/read-all")
                .header("Authorization", "Bearer " + leaderToken))
        .andExpect(status().isOk());
    expectUnread(leaderToken, 0);
    expectUnread(productToken, 1);
    assertThat(notifications.selectById(productMessage.path("notificationId").asLong()).getReadAt())
        .isNull();
  }

  /** 所属类：MySqlIT。用途：验证时间相同的消息仍按 ID 稳定分页；未读筛选排除已读，完整历史继续保留。 */
  @Test
  public void notificationPaginationAndUnreadFilterFollowTheContract() throws Exception {
    create();
    create();
    create();
    String token = loginUser(leader, "pagination-leader");
    var firstPage = inbox(token, false, 1, 2);
    var secondPage = inbox(token, false, 2, 2);
    assertThat(firstPage.path("total").asInt()).isEqualTo(3);
    assertThat(firstPage.path("page").asInt()).isEqualTo(1);
    assertThat(firstPage.path("pageSize").asInt()).isEqualTo(2);
    assertThat(firstPage.path("items").size()).isEqualTo(2);
    assertThat(secondPage.path("items").size()).isEqualTo(1);
    long newest = firstPage.path("items").get(0).path("notificationId").asLong();
    long middle = firstPage.path("items").get(1).path("notificationId").asLong();
    long oldest = secondPage.path("items").get(0).path("notificationId").asLong();
    assertThat(newest).isGreaterThan(middle);
    assertThat(middle).isGreaterThan(oldest);
    mvc.perform(
            patch("/api/v1/notifications/" + newest + "/read")
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk());
    var unread = inbox(token, true, 1, 10);
    assertThat(unread.path("total").asInt()).isEqualTo(2);
    assertThat(unread.path("items").get(0).path("notificationId").asLong()).isEqualTo(middle);
    assertThat(inbox(token, false, 1, 10).path("items").get(0).path("read").asBoolean()).isTrue();
    expectUnread(token, 2);
  }

  /** 所属类：MySqlIT。用途：验证实时投递成功及 SENT 状态不会修改持久化 read_at，重试不生成第二条消息。 */
  @Test
  public void successfulPushDoesNotMarkReadOrDuplicateTheNotification() throws Exception {
    var r = create();
    when(socket.send(anyLong(), any())).thenReturn(true);
    deliveryWorker.dispatch();
    deliveryWorker.dispatch();
    var payload = ArgumentCaptor.forClass(NotificationResponse.class);
    verify(socket, times(1)).send(eq(leader.userId()), payload.capture());
    assertThat(payload.getValue().requirementId()).isEqualTo(r.requirementId());
    assertThat(payload.getValue().eventType()).isEqualTo("SUBMITTED");
    assertThat(payload.getValue().read()).isFalse();
    assertThat(deliveries.selectList(null).getFirst().getDispatchStatus()).isEqualTo("SENT");
    assertThat(notifications.selectList(null)).hasSize(1).allMatch(n -> n.getReadAt() == null);
    expectUnread(loginUser(leader, "sent-leader"), 1);
  }

  /** 所属类：MySqlIT。用途：验证独立连接看不到尚未提交的业务、消息与任务；外层事务回滚后也不留下通知。 */
  @Test
  public void uncommittedNotificationsAreInvisibleAndRollbackLeavesNoInboxEntries() {
    transactions.executeWithoutResult(
        status -> {
          create();
          try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var counts =
                executor.submit(
                    () ->
                        List.of(
                            jdbc.queryForObject(
                                "SELECT COUNT(*) FROM mass_requirement", Integer.class),
                            jdbc.queryForObject(
                                "SELECT COUNT(*) FROM mass_notification", Integer.class),
                            jdbc.queryForObject(
                                "SELECT COUNT(*) FROM mass_notification_delivery", Integer.class)));
            assertThat(counts.get(5, TimeUnit.SECONDS)).containsExactly(0, 0, 0);
          } catch (Exception e) {
            throw new IllegalStateException(e);
          }
          verifyNoInteractions(socket);
          status.setRollbackOnly();
        });
    assertThat(requirements.selectCount(null)).isZero();
    assertThat(events.selectCount(null)).isZero();
    assertThat(notifications.selectCount(null)).isZero();
    assertThat(deliveries.selectCount(null)).isZero();
  }

  /** 所属类：MySqlIT。用途：验证同一超时事件分别给双方落库，产品已读不会改变负责人的未读消息。 */
  @Test
  public void overdueEventCreatesIndependentUnreadMessagesForBothRecipients() throws Exception {
    create();
    clock.advance(Duration.ofHours(6).plusMillis(1));
    overdue.scan();
    String productToken = loginUser(pm, "overdue-product");
    String leaderToken = loginUser(leader, "overdue-leader");
    expectUnread(productToken, 1);
    expectUnread(leaderToken, 2);
    var productMessage = inbox(productToken, true, 1, 1).path("items").get(0);
    assertThat(productMessage.path("eventType").asText()).isEqualTo("APPROVAL_OVERDUE");
    mvc.perform(
            patch(
                    "/api/v1/notifications/"
                        + productMessage.path("notificationId").asText()
                        + "/read")
                .header("Authorization", "Bearer " + productToken))
        .andExpect(status().isOk());
    expectUnread(productToken, 0);
    expectUnread(leaderToken, 2);
    assertThat(inbox(leaderToken, true, 1, 1).path("items").get(0).path("eventType").asText())
        .isEqualTo("APPROVAL_OVERDUE");
  }

  /** 所属类：MySqlIT。用途：为当前测试用户建立本地凭据并登录，不向业务库写入测试账号。 */
  private String loginUser(AuthenticatedUser user, String username) {
    var credential = new UserCredential();
    credential.setUserId(user.userId());
    credential.setUsername(username);
    credential.setPasswordHash(passwords.encode("Inbox-test-123"));
    credentials.insert(credential);
    return auth.login(username, "Inbox-test-123", "127.0.0.1").token();
  }

  /** 所属类：MySqlIT。用途：通过实际认证过滤器读取未读计数，并校验 data.count 对接格式。 */
  private void expectUnread(String token, int expected) throws Exception {
    mvc.perform(
            get("/api/v1/notifications/unread-count").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.count").value(expected));
  }

  /** 所属类：MySqlIT。用途：使用前端实际 query 参数读取消息页，校验返回是持久化分页而非内存提示。 */
  private com.fasterxml.jackson.databind.JsonNode inbox(
      String token, boolean unread, int page, int pageSize) throws Exception {
    var response =
        mvc.perform(
                get("/api/v1/notifications")
                    .param("unread", String.valueOf(unread))
                    .param("page", String.valueOf(page))
                    .param("pageSize", String.valueOf(pageSize))
                    .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
    return json.readTree(response.getResponse().getContentAsString()).path("data");
  }

  /** 所属类：MySqlIT。 用途：执行 race 操作，供当前模块或测试场景使用。 */
  private List<Object> race(Callable<?> first, Callable<?> second) throws Exception {
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      List<Future<Object>> futures = new ArrayList<>();
      for (Callable<?> task : List.of(first, second))
        futures.add(
            executor.submit(
                () -> {
                  start.await();
                  try {
                    return task.call();
                  } catch (Exception e) {
                    return e;
                  }
                }));
      start.countDown();
      List<Object> result = new ArrayList<>();
      for (Future<Object> future : futures) result.add(future.get(15, TimeUnit.SECONDS));
      return result;
    }
  }

  /** MySQL 业务集成测试的可控时钟与内存会话依赖。 */
  @TestConfiguration
  static class TestDependencies {

    /** 所属类：TestDependencies。 用途：执行 testClock 操作，供当前模块或测试场景使用。 */
    @Bean
    @Primary
    public MutableClock testClock() {
      return new MutableClock();
    }

    /** 所属类：TestDependencies。 用途：执行 memorySessions 操作，供当前模块或测试场景使用。 */
    @Bean
    @Primary
    public MemorySessions memorySessions() {
      return new MemorySessions();
    }
  }

  /** 可推进的 UTC 测试时钟，用于验证六小时和三十秒边界。 */
  static class MutableClock extends Clock {

    private final AtomicReference<Instant> now =
        new AtomicReference<>(Instant.parse("2026-12-11T06:00:00Z"));

    /** 所属类：MutableClock。 用途：执行 set 操作，供当前模块或测试场景使用。 */
    public void set(Instant value) {
      now.set(value);
    }

    /** 所属类：MutableClock。 用途：执行 advance 操作，供当前模块或测试场景使用。 */
    public void advance(Duration duration) {
      now.updateAndGet(i -> i.plus(duration));
    }

    /** 所属类：MutableClock。 用途：执行 getZone 操作，供当前模块或测试场景使用。 */
    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    /** 所属类：MutableClock。 用途：执行 withZone 操作，供当前模块或测试场景使用。 */
    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    /** 所属类：MutableClock。 用途：执行 instant 操作，供当前模块或测试场景使用。 */
    @Override
    public Instant instant() {
      return now.get();
    }
  }

  /** 仅供 MySQL 测试使用的会话替身；实际会话机制另由真实 Redis 测试验证。 */
  static class MemorySessions implements TokenSessionStore {

    private final Map<String, Long> store = new ConcurrentHashMap<>();

    /** 所属类：MemorySessions。 用途：执行 clear 操作，供当前模块或测试场景使用。 */
    public void clear() {
      store.clear();
    }

    /** 所属类：MemorySessions。 用途：保存会话摘要、用户撤销代次和有效期。 */
    @Override
    public void put(String key, long userId, Duration ttl) {
      store.put(key, userId);
    }

    /** 所属类：MemorySessions。 用途：执行 userId 操作，供当前模块或测试场景使用。 */
    @Override
    public Long userId(String key) {
      return store.get(key);
    }

    /** 所属类：MemorySessions。 用途：删除指定会话摘要。 */
    @Override
    public void delete(String key) {
      store.remove(key);
    }

    /** 所属类：MemorySessions。 用途：撤销指定用户的全部会话。 */
    @Override
    public void revokeUser(long userId) {
      store.entrySet().removeIf(e -> e.getValue() == userId);
    }

    /** 所属类：MemorySessions。 用途：执行 allowLogin 操作，供当前模块或测试场景使用。 */
    @Override
    public boolean allowLogin(String key, Duration window, int max) {
      return true;
    }
  }
}
