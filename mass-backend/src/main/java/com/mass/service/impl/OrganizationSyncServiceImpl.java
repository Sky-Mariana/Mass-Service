package com.mass.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.mass.common.exception.BusinessException;
import com.mass.config.MassProperties;
import com.mass.dto.OrganizationSnapshot;
import com.mass.entity.Department;
import com.mass.entity.ProductLine;
import com.mass.entity.ProductLineMember;
import com.mass.entity.User;
import com.mass.entity.UserRole;
import com.mass.integration.OrganizationProvider;
import com.mass.mapper.DepartmentMapper;
import com.mass.mapper.ProductLineMapper;
import com.mass.mapper.ProductLineMemberMapper;
import com.mass.mapper.UserMapper;
import com.mass.mapper.UserRoleMapper;
import com.mass.service.AuthService;
import com.mass.service.OrganizationSyncService;
import com.mass.websocket.NotificationWebSocketHandler;
import jakarta.validation.Validator;
import java.time.Clock;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** 服务实现类，实现 OrganizationSyncService。 在事务内同步公司组织及角色、产线映射，仅完整快照停用缺失用户。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrganizationSyncServiceImpl implements OrganizationSyncService {

  private final DepartmentMapper departments;

  private final UserMapper users;

  private final UserRoleMapper roles;

  private final ProductLineMapper lines;

  private final ProductLineMemberMapper members;

  private final MassProperties properties;

  private final TransactionTemplate transactions;

  private final Validator validator;

  private final Clock clock;

  private final AuthService auth;

  private final NotificationWebSocketHandler socket;

  private final Optional<OrganizationProvider> provider;

  /** 所属类：OrganizationSyncServiceImpl。 用途：由调度器触发，按配置开关执行业务任务。 */
  @Scheduled(fixedDelayString = "${mass.organization.sync-ms:300000}")
  public void scheduled() {
    if (!properties.isJobsEnabled() || !properties.getOrganization().isEnabled()) return;
    try {
      syncConfiguredSource();
    } catch (Exception e) {
      log.error("Organization sync failed; previous snapshot retained", e);
    }
  }

  /** 所属类：OrganizationSyncServiceImpl。 用途：通过 OrganizationProvider 拉取公司组织快照，交给 synchronize 校验及应用。 */
  @Override
  public void syncConfiguredSource() {
    synchronize(provider.orElseThrow(() -> new IllegalStateException("尚未配置公司组织接口")).fetch());
  }

  /** 所属类：OrganizationSyncServiceImpl。 用途：校验快照字段和唯一标识，串行执行同步事务；提交后关闭停用或角色变化用户的连接并撤销会话。 */
  @Override
  public synchronized void synchronize(OrganizationSnapshot snapshot) {
    if (snapshot == null || !validator.validate(snapshot).isEmpty())
      throw BusinessException.bad("组织快照不完整或字段无效");
    unique(
        snapshot.departments().stream()
            .map(OrganizationSnapshot.DepartmentItem::externalId)
            .toList());
    unique(snapshot.users().stream().map(OrganizationSnapshot.UserItem::externalId).toList());
    unique(snapshot.productLines().stream().map(OrganizationSnapshot.LineItem::code).toList());
    List<Long> revoke = transactions.execute(status -> apply(snapshot));
    // DB state is authoritative even if Redis is temporarily unavailable. Authentication checks
    // is_active each time.
    for (Long id : revoke) {
      socket.closeUser(id);
      try {
        auth.revokeUser(id);
      } catch (Exception e) {
        log.error("Session revocation unavailable userId={}", id);
      }
    }
  }

  /** 所属类：OrganizationSyncServiceImpl。 用途：事务内按部门、用户、角色、产线、成员顺序同步；完整快照成功时才停用缺失记录。 */
  private List<Long> apply(OrganizationSnapshot snapshot) {
    String source = properties.getOrganization().getSourceSystem();
    var now = clock.instant();
    Map<String, Department> departmentMap = new HashMap<>();
    departments
        .selectList(new QueryWrapper<Department>().eq("source_system", source))
        .forEach(d -> departmentMap.put(d.getExternalDepartmentId(), d));
    for (var item : snapshot.departments()) {
      Department d = departmentMap.get(item.externalId());
      boolean insert = d == null;
      if (insert) {
        d = new Department();
        d.setSourceSystem(source);
        d.setExternalDepartmentId(item.externalId());
      }
      d.setDepartmentName(item.name());
      d.setIsActive(item.active() ? 1 : 0);
      d.setLastSyncedAt(now);
      if (insert) departments.insert(d);
      else departments.updateById(d);
      departmentMap.put(item.externalId(), d);
    }
    for (var item : snapshot.departments()) {
      Department d = departmentMap.get(item.externalId());
      Department parent =
          item.parentExternalId() == null ? null : departmentMap.get(item.parentExternalId());
      if (item.parentExternalId() != null && parent == null)
        throw BusinessException.bad("部门父节点不存在");
      d.setParentDepartmentId(parent == null ? null : parent.getId());
      departments.updateById(d);
    }
    validateTree(departmentMap.values());
    if (snapshot.complete()) {
      Set<String> present =
          new HashSet<>(
              snapshot.departments().stream()
                  .map(OrganizationSnapshot.DepartmentItem::externalId)
                  .toList());
      departmentMap.forEach(
          (external, d) -> {
            if (!present.contains(external)) {
              d.setIsActive(0);
              departments.updateById(d);
            }
          });
    }
    Map<String, User> userMap = new HashMap<>();
    users
        .selectList(new QueryWrapper<User>().eq("source_system", source))
        .forEach(u -> userMap.put(u.getExternalUserId(), u));
    List<Long> revoke = new ArrayList<>();
    for (var item : snapshot.users()) {
      User u = userMap.get(item.externalId());
      boolean insert = u == null;
      if (insert) {
        u = new User();
        u.setSourceSystem(source);
        u.setExternalUserId(item.externalId());
      }
      if (!item.active() || !insert && !roleSet(u.getId()).equals(item.roles()))
        revoke.add(u.getId());
      Department department =
          item.departmentExternalId() == null
              ? null
              : departmentMap.get(item.departmentExternalId());
      if (item.departmentExternalId() != null && department == null)
        throw BusinessException.bad("用户部门不存在");
      u.setAccountName(item.accountName());
      u.setDisplayName(item.displayName());
      u.setDepartmentId(department == null ? null : department.getId());
      u.setAvatarUrl(item.avatarUrl());
      u.setIsActive(item.active() ? 1 : 0);
      u.setLastSyncedAt(now);
      if (insert) users.insert(u);
      else users.updateById(u);
      userMap.put(item.externalId(), u);
      roles.delete(new QueryWrapper<UserRole>().eq("user_id", u.getId()));
      for (String role : item.roles()) {
        UserRole r = new UserRole();
        r.setUserId(u.getId());
        r.setRoleCode(role);
        r.setLastSyncedAt(now);
        roles.insert(r);
      }
    }
    if (snapshot.complete()) {
      Set<String> present =
          new HashSet<>(
              snapshot.users().stream().map(OrganizationSnapshot.UserItem::externalId).toList());
      userMap.forEach(
          (external, u) -> {
            if (!present.contains(external)) {
              u.setIsActive(0);
              users.updateById(u);
              revoke.add(u.getId());
            }
          });
    }
    for (var item : snapshot.productLines()) {
      User leader = userMap.get(item.leaderExternalUserId());
      if (leader == null
          || leader.getIsActive() != 1
          || !roleSet(leader.getId()).contains("PRODUCT_LEADER"))
        throw BusinessException.bad("产线 Leader 无效或缺少角色");
      ProductLine line =
          lines.selectOne(new QueryWrapper<ProductLine>().eq("line_code", item.code()));
      boolean insert = line == null;
      if (insert) {
        line = new ProductLine();
        line.setLineCode(item.code());
      }
      line.setLineName(item.name());
      line.setLeaderUserId(leader.getId());
      line.setIsActive(item.active() ? 1 : 0);
      if (insert) lines.insert(line);
      else lines.updateById(line);
      members.update(
          null,
          new UpdateWrapper<ProductLineMember>()
              .eq("product_line_id", line.getId())
              .set("is_active", 0));
      for (String external : item.memberExternalUserIds()) {
        User member = userMap.get(external);
        if (member == null
            || member.getIsActive() != 1
            || !roleSet(member.getId()).contains("PRODUCT_MANAGER"))
          throw BusinessException.bad("产线成员无效或缺少产品经理角色");
        QueryWrapper<ProductLineMember> query =
            new QueryWrapper<ProductLineMember>()
                .eq("product_line_id", line.getId())
                .eq("user_id", member.getId());
        ProductLineMember relation = members.selectOne(query);
        if (relation == null) {
          relation = new ProductLineMember();
          relation.setProductLineId(line.getId());
          relation.setUserId(member.getId());
          relation.setIsActive(1);
          members.insert(relation);
        } else
          members.update(
              null,
              new UpdateWrapper<ProductLineMember>()
                  .eq("product_line_id", line.getId())
                  .eq("user_id", member.getId())
                  .set("is_active", 1));
      }
    }
    if (snapshot.complete()) {
      Set<String> present =
          new HashSet<>(
              snapshot.productLines().stream().map(OrganizationSnapshot.LineItem::code).toList());
      for (ProductLine line : lines.selectList(null))
        if (!present.contains(line.getLineCode())) {
          line.setIsActive(0);
          lines.updateById(line);
        }
    }
    revoke.removeIf(Objects::isNull);
    return revoke;
  }

  /** 所属类：OrganizationSyncServiceImpl。 用途：读取用户的固定业务角色集合。 */
  private Set<String> roleSet(Long userId) {
    Set<String> result = new HashSet<>();
    roles
        .selectList(new QueryWrapper<UserRole>().eq("user_id", userId))
        .forEach(r -> result.add(r.getRoleCode()));
    return result;
  }

  /** 所属类：OrganizationSyncServiceImpl。 用途：拒绝快照中的重复外部标识。 */
  private void unique(List<String> ids) {
    if (new HashSet<>(ids).size() != ids.size()) throw BusinessException.bad("组织快照包含重复标识");
  }

  /** 所属类：OrganizationSyncServiceImpl。 用途：遍历部门父链检测循环；发现异常使整个组织快照回滚。 */
  private void validateTree(Collection<Department> departments) {
    Map<Long, Long> parents = new HashMap<>();
    departments.forEach(d -> parents.put(d.getId(), d.getParentDepartmentId()));
    for (Long id : parents.keySet()) {
      Set<Long> path = new HashSet<>();
      Long cursor = id;
      while (cursor != null) {
        if (!path.add(cursor)) throw BusinessException.bad("部门层级存在循环");
        cursor = parents.get(cursor);
      }
    }
  }
}
