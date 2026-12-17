package com.mass.service.impl;

import com.mass.config.MassProperties;
import com.mass.service.TokenSessionStore;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/** 用 Redis 保存 Token 摘要，以用户代次撤销会话，并用 Lua 原子执行登录限流。 */
@Component
@RequiredArgsConstructor
public class RedisTokenSessionStoreImpl implements TokenSessionStore {

  private final StringRedisTemplate redis;

  private final MassProperties properties;

  private static final DefaultRedisScript<Long> LIMIT =
      new DefaultRedisScript<>(
          "local n=redis.call('INCR',KEYS[1]); if n==1 then redis.call('PEXPIRE',KEYS[1],ARGV[1]);"
              + " end; return n",
          Long.class);

  // A per-user generation invalidates all existing sessions atomically without a SCAN.
  /** 所属类：RedisTokenSessionStoreImpl。 用途：保存会话摘要、用户撤销代次和有效期。 */
  @Override
  public void put(String hash, long userId, Duration ttl) {
    String generation =
        redis.opsForValue().get(properties.getRedisKeyPrefix() + "session-generation:" + userId);
    redis
        .opsForValue()
        .set(
            properties.getRedisKeyPrefix() + "session:" + hash,
            userId + ":" + (generation == null ? "0" : generation),
            ttl);
  }

  /** 所属类：RedisTokenSessionStoreImpl。 用途：读取会话并校验用户撤销代次，不匹配时视为历史会话失效。 */
  @Override
  public Long userId(String hash) {
    String value = redis.opsForValue().get(properties.getRedisKeyPrefix() + "session:" + hash);
    if (value == null) return null;
    String[] parts = value.split(":");
    String generation =
        redis.opsForValue().get(properties.getRedisKeyPrefix() + "session-generation:" + parts[0]);
    return parts[1].equals(generation == null ? "0" : generation) ? Long.valueOf(parts[0]) : null;
  }

  /** 所属类：RedisTokenSessionStoreImpl。 用途：删除指定会话摘要。 */
  @Override
  public void delete(String hash) {
    redis.delete(properties.getRedisKeyPrefix() + "session:" + hash);
  }

  /** 所属类：RedisTokenSessionStoreImpl。 用途：原子增加撤销代次，使该用户全部旧代次会话失效。 */
  @Override
  public void revokeUser(long userId) {
    redis.opsForValue().increment(properties.getRedisKeyPrefix() + "session-generation:" + userId);
  }

  /** 所属类：RedisTokenSessionStoreImpl。 用途：使用 Lua 原子计数并设置首次窗口过期时间，避免并发绕过登录限流。 */
  @Override
  public boolean allowLogin(String key, Duration window, int maximum) {
    Long count =
        redis.execute(
            LIMIT,
            List.of(properties.getRedisKeyPrefix() + "login:" + key),
            String.valueOf(window.toMillis()));
    return count != null && count <= maximum;
  }
}
