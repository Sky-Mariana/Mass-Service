package com.mass.command;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mass.entity.Requirement;
import com.mass.entity.RequirementSubmission;
import com.mass.entity.User;
import com.mass.entity.UserCredential;
import com.mass.entity.UserRole;
import com.mass.mapper.RequirementMapper;
import com.mass.mapper.RequirementSubmissionMapper;
import com.mass.mapper.UserCredentialMapper;
import com.mass.mapper.UserMapper;
import com.mass.mapper.UserRoleMapper;
import com.mass.service.AuthService;
import com.mass.service.OrganizationSyncService;
import com.mass.service.RequirementEventService;
import java.time.Clock;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 仅在非 Web maintenance 模式同步组织、发放密码或审计迁移审批人。 */
@Component
@Profile("maintenance")
@RequiredArgsConstructor
public class AdministrativeMaintenanceCommand implements CommandLineRunner {

  private final Environment env;

  private final OrganizationSyncService sync;

  private final UserMapper users;

  private final UserRoleMapper roles;

  private final UserCredentialMapper credentials;

  private final RequirementMapper requirements;

  private final RequirementSubmissionMapper submissions;

  private final RequirementEventService events;

  private final PasswordEncoder encoder;

  private final AuthService auth;

  private final TransactionTemplate transactions;

  private final Clock clock;

  private final ConfigurableApplicationContext context;

  /** 所属类：AdministrativeMaintenanceCommand。 用途：执行明确的管理员维护命令，结束后关闭应用。 */
  @Override
  public void run(String... args) {
    String action = env.getRequiredProperty("mass.maintenance.action");
    try {
      switch (action) {
        case "sync-organization" -> sync.syncConfiguredSource();
        case "set-password" -> setPassword();
        case "migrate-approver" -> migrateApprover();
        default -> throw new IllegalArgumentException("未知维护命令");
      }
    } finally {
      context.close();
    }
  }

  /** 所属类：AdministrativeMaintenanceCommand。 用途：按公司身份定位有效用户，校验账号和初始密码，保存强哈希并撤销旧会话。 */
  private void setPassword() {
    String password = env.getRequiredProperty("MASS_INITIAL_PASSWORD");
    if (password.length() < 12
        || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new IllegalArgumentException("初始密码至少12个字符且UTF-8编码不超过72字节");
    Long userId =
        transactions.execute(
            status -> {
              User user =
                  users.selectOne(
                      new QueryWrapper<User>()
                          .eq(
                              "source_system",
                              env.getRequiredProperty("mass.maintenance.source-system"))
                          .eq(
                              "external_user_id",
                              env.getRequiredProperty("mass.maintenance.external-user-id")));
              if (user == null || user.getIsActive() != 1)
                throw new IllegalArgumentException("有效公司用户不存在，请先同步");
              String username = env.getRequiredProperty("mass.maintenance.username");
              if (username.isBlank()
                  || !username.equals(username.strip())
                  || username.length() > 128) throw new IllegalArgumentException("用户名无效");
              UserCredential credential = credentials.selectById(user.getId());
              boolean insert = credential == null;
              if (insert) {
                credential = new UserCredential();
                credential.setUserId(user.getId());
              }
              credential.setUsername(username);
              credential.setPasswordHash(encoder.encode(password));
              if (insert) credentials.insert(credential);
              else credentials.updateById(credential);
              return user.getId();
            });
    auth.revokeUser(userId);
  }

  /** 所属类：AdministrativeMaintenanceCommand。 用途：锁定待审批需求和提交，迁移到有效 Leader，增加版本并记录审批人变更审计事件及通知。 */
  private void migrateApprover() {
    long id = Long.parseLong(env.getRequiredProperty("mass.maintenance.requirement-id"));
    long approver = Long.parseLong(env.getRequiredProperty("mass.maintenance.approver-user-id"));
    transactions.executeWithoutResult(
        status -> {
          Requirement r = requirements.lock(id);
          if (r == null || !"PENDING_APPROVAL".equals(r.getStatus()))
            throw new IllegalArgumentException("只能迁移待审批需求");
          RequirementSubmission s = submissions.lock(id, r.getCurrentSubmissionNo());
          User user = users.selectById(approver);
          if (user == null
              || user.getIsActive() != 1
              || roles.selectCount(
                      new QueryWrapper<UserRole>()
                          .eq("user_id", approver)
                          .eq("role_code", "PRODUCT_LEADER"))
                  == 0) throw new IllegalArgumentException("目标审批人无效");
          if (s.getAssignedApproverUserId() == approver) return;
          Long previous = s.getAssignedApproverUserId();
          s.setAssignedApproverUserId(approver);
          submissions.updateById(s);
          r.setRowVersion(r.getRowVersion() + 1);
          requirements.updateById(r);
          events.record(
              r,
              "approver:" + java.util.UUID.randomUUID(),
              "APPROVER_CHANGED",
              null,
              r.getStatus(),
              null,
              Map.of("previousApproverId", previous, "newApproverId", approver),
              clock.instant(),
              approver,
              r.getApplicantUserId());
        });
  }
}
