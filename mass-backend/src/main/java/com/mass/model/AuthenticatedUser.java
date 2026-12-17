package com.mass.model;

import java.util.Set;

/** 已认证用户的内部上下文，包含当前角色和会话摘要。 */
public record AuthenticatedUser(
    Long userId, String displayName, Set<String> roles, String sessionKey) {

  /** 所属类：AuthenticatedUser。 用途：判断已认证用户是否拥有指定固定业务角色。 */
  public boolean has(String role) {
    return roles.contains(role);
  }
}
