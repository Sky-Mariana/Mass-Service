package com.mass.service;

import java.time.Duration;

/** 定义会话存取、按用户撤销和登录限流的存储接口。 */
public interface TokenSessionStore {

  /** 所属类：TokenSessionStore。 用途：保存会话摘要、用户撤销代次和有效期。 */
  public void put(String tokenHash, long userId, Duration ttl);

  /** 所属类：TokenSessionStore。 用途：执行 userId 操作，供当前模块或测试场景使用。 */
  public Long userId(String tokenHash);

  /** 所属类：TokenSessionStore。 用途：删除指定会话摘要。 */
  public void delete(String tokenHash);

  /** 所属类：TokenSessionStore。 用途：撤销指定用户的全部会话。 */
  public void revokeUser(long userId);

  /** 所属类：TokenSessionStore。 用途：执行 allowLogin 操作，供当前模块或测试场景使用。 */
  public boolean allowLogin(String key, Duration window, int maximum);
}
