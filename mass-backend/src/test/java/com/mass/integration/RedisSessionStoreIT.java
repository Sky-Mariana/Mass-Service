package com.mass.integration;

import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

import com.mass.service.impl.RedisTokenSessionStoreImpl;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/** 验证真实 Redis Lua 限流、会话撤销及过期，只清理随机命名空间中的测试键。 */
@EnabledIfSystemProperty(named = "mass.test.redis-port", matches = "\\d+")
class RedisSessionStoreIT {

  private LettuceConnectionFactory factory;

  private StringRedisTemplate redis;

  private RedisTokenSessionStoreImpl sessions;

  private final List<String> keys = new ArrayList<>();

  private final String prefix = "mass:integration:redis:" + UUID.randomUUID() + ":";

  /** 所属类：RedisSessionStoreIT。 用途：执行 connect 操作，供当前模块或测试场景使用。 */
  @BeforeEach
  public void connect() {
    factory =
        new LettuceConnectionFactory(
            "127.0.0.1", Integer.parseInt(System.getProperty("mass.test.redis-port")));
    factory.setDatabase(15);
    factory.afterPropertiesSet();
    factory.start();
    redis = new StringRedisTemplate(factory);
    var properties = new com.mass.config.MassProperties();
    properties.setRedisKeyPrefix(prefix);
    sessions = new RedisTokenSessionStoreImpl(redis, properties);
  }

  /** 所属类：RedisSessionStoreIT。 用途：移除并关闭底层 WebSocket 连接。 */
  @AfterEach
  public void close() {
    if (!keys.isEmpty()) redis.delete(keys);
    factory.destroy();
  }

  /** 所属类：RedisSessionStoreIT。 用途：执行 revocationAndLogout 操作，供当前模块或测试场景使用。 */
  @Test
  public void revocationAndLogout() {
    long user = Math.abs(UUID.randomUUID().getMostSignificantBits());
    String first = UUID.randomUUID().toString(), second = UUID.randomUUID().toString();
    keys.addAll(
        List.of(
            prefix + "session:" + first,
            prefix + "session:" + second,
            prefix + "session-generation:" + user));
    sessions.put(first, user, Duration.ofMinutes(1));
    assertThat(sessions.userId(first)).isEqualTo(user);
    sessions.revokeUser(user);
    assertThat(sessions.userId(first)).isNull();
    sessions.put(second, user, Duration.ofMinutes(1));
    assertThat(sessions.userId(second)).isEqualTo(user);
    sessions.delete(second);
    assertThat(sessions.userId(second)).isNull();
  }

  /** 所属类：RedisSessionStoreIT。 用途：执行 luaRateLimitIsAtomicAndHasExpiry 操作，供当前模块或测试场景使用。 */
  @Test
  public void luaRateLimitIsAtomicAndHasExpiry() throws Exception {
    String key = UUID.randomUUID().toString();
    keys.add(prefix + "login:" + key);
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      List<Future<Boolean>> results = new ArrayList<>();
      for (int i = 0; i < 20; i++)
        results.add(executor.submit(() -> sessions.allowLogin(key, Duration.ofSeconds(2), 3)));
      int accepted = 0;
      for (var future : results) if (future.get()) accepted++;
      assertThat(accepted).isEqualTo(3);
      assertThat(redis.getExpire(prefix + "login:" + key, TimeUnit.MILLISECONDS))
          .isPositive()
          .isLessThanOrEqualTo(2000);
    }
  }

  /** 所属类：RedisSessionStoreIT。 用途：执行 sessionExpiry 操作，供当前模块或测试场景使用。 */
  @Test
  public void sessionExpiry() {
    String key = UUID.randomUUID().toString();
    keys.add(prefix + "session:" + key);
    sessions.put(key, 42, Duration.ofMillis(100));
    await()
        .atMost(Duration.ofSeconds(2))
        .untilAsserted(() -> assertThat(sessions.userId(key)).isNull());
  }
}
