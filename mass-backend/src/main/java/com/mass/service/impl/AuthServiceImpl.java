package com.mass.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mass.common.exception.BusinessException;
import com.mass.common.util.DigestUtils;
import com.mass.config.MassProperties;
import com.mass.dto.AuthenticatedUserResponse;
import com.mass.dto.LoginResponse;
import com.mass.entity.User;
import com.mass.entity.UserCredential;
import com.mass.entity.UserRole;
import com.mass.mapper.UserCredentialMapper;
import com.mass.mapper.UserMapper;
import com.mass.mapper.UserRoleMapper;
import com.mass.model.AuthenticatedUser;
import com.mass.service.AuthService;
import com.mass.service.TokenSessionStore;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Clock;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** 服务实现类，实现 AuthService。 负责本地密码认证、随机 Token 签发及撤销，并检查有效用户与角色。 */
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

  private final UserMapper users;

  private final UserCredentialMapper credentials;

  private final UserRoleMapper roles;

  private final TokenSessionStore sessions;

  private final PasswordEncoder encoder;

  private final MassProperties properties;

  private final Clock clock;

  private final SecureRandom random = new SecureRandom();

  private final String dummyHash =
      new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(12)
          .encode("unavailable-account");

  /** 所属类：AuthServiceImpl。 用途：通过 TokenSessionStore 执行双重限流，校验密码与用户状态，并签发随机 Token；Redis 只保存摘要。 */
  @Override
  public LoginResponse login(String username, String password, String address) {
    boolean ipAllowed =
        sessions.allowLogin(
            DigestUtils.sha256("ip:" + address),
            properties.getLoginWindow(),
            properties.getLoginMaxAttempts() * 5);
    boolean accountAllowed =
        sessions.allowLogin(
            DigestUtils.sha256("user:" + username),
            properties.getLoginWindow(),
            properties.getLoginMaxAttempts());
    if (!ipAllowed || !accountAllowed)
      throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "登录尝试过多，请稍后重试");
    if (password.getBytes(StandardCharsets.UTF_8).length > 72)
      throw new BusinessException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
    UserCredential credential =
        credentials.selectOne(new QueryWrapper<UserCredential>().eq("username", username));
    boolean valid =
        credential == null
            ? new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder()
                .matches(password, dummyHash)
            : encoder.matches(password, credential.getPasswordHash());
    User user = credential == null ? null : users.selectById(credential.getUserId());
    if (!valid || user == null || user.getIsActive() != 1)
      throw new BusinessException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    sessions.put(DigestUtils.sha256(token), user.getId(), properties.getSessionTtl());
    return new LoginResponse(
        token,
        clock.instant().plus(properties.getSessionTtl()),
        AuthenticatedUserResponse.from(actor(user, null)));
  }

  /** 所属类：AuthServiceImpl。 用途：校验 Token 格式和会话，再从数据库重新加载有效用户及最新角色。 */
  @Override
  public AuthenticatedUser authenticate(String token) {
    if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) return null;
    String key = DigestUtils.sha256(token);
    Long id = sessions.userId(key);
    if (id == null) return null;
    User user = users.selectById(id);
    if (user == null || user.getIsActive() != 1) {
      sessions.delete(key);
      return null;
    }
    return actor(user, key);
  }

  /** 所属类：AuthServiceImpl。 用途：把用户与当前角色转换为内部认证上下文。 */
  private AuthenticatedUser actor(User user, String key) {
    Set<String> codes = new HashSet<>();
    roles
        .selectList(new QueryWrapper<UserRole>().eq("user_id", user.getId()))
        .forEach(r -> codes.add(r.getRoleCode()));
    return new AuthenticatedUser(user.getId(), user.getDisplayName(), Set.copyOf(codes), key);
  }

  /** 所属类：AuthServiceImpl。 用途：撤销本次登录会话。 */
  @Override
  public void logout(AuthenticatedUser actor) {
    sessions.delete(actor.sessionKey());
  }

  /** 所属类：AuthServiceImpl。 用途：供通知通道在发送或清理连接时复核会话和用户有效状态。 */
  @Override
  public boolean sessionActive(AuthenticatedUser actor) {
    return Objects.equals(sessions.userId(actor.sessionKey()), actor.userId())
        && Optional.ofNullable(users.selectById(actor.userId()))
            .map(u -> u.getIsActive() == 1)
            .orElse(false);
  }

  /** 所属类：AuthServiceImpl。 用途：撤销指定用户的全部会话。 */
  @Override
  public void revokeUser(long userId) {
    sessions.revokeUser(userId);
  }
}
