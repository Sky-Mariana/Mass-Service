package com.mass.dto;

import com.mass.model.AuthenticatedUser;
import java.util.Set;

/** 对外展示当前用户标识、姓名与角色，不包含内部会话摘要。 */
public record AuthenticatedUserResponse(Long userId, String displayName, Set<String> roles) {

  /** 所属类：AuthenticatedUserResponse。 用途：转换为不含会话摘要的对外用户响应。 */
  public static AuthenticatedUserResponse from(AuthenticatedUser user) {
    return new AuthenticatedUserResponse(user.userId(), user.displayName(), user.roles());
  }
}
