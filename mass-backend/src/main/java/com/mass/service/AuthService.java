package com.mass.service;

import com.mass.dto.LoginResponse;
import com.mass.model.AuthenticatedUser;

/** 业务接口：负责本地密码认证、随机 Token 签发及撤销，并检查有效用户与角色。 */
public interface AuthService {

  /** 所属类：AuthService。 用途：通过 TokenSessionStore 执行双重限流，校验密码与用户状态，并签发随机 Token；Redis 只保存摘要。 */
  public LoginResponse login(String username, String password, String address);

  /** 所属类：AuthService。 用途：校验 Token 格式和会话，再从数据库重新加载有效用户及最新角色。 */
  public AuthenticatedUser authenticate(String token);

  /** 所属类：AuthService。 用途：撤销本次登录会话。 */
  public void logout(AuthenticatedUser actor);

  /** 所属类：AuthService。 用途：供通知通道在发送或清理连接时复核会话和用户有效状态。 */
  public boolean sessionActive(AuthenticatedUser actor);

  /** 所属类：AuthService。 用途：撤销指定用户的全部会话。 */
  public void revokeUser(long userId);
}
