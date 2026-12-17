package com.mass.policy;

import com.mass.common.exception.BusinessException;
import com.mass.config.MassProperties;
import com.mass.dto.RequirementRequests;
import com.mass.entity.Requirement;
import com.mass.entity.RequirementSubmission;
import com.mass.model.AuthenticatedUser;
import java.net.URI;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 集中检查数据所有权、指派审批人、状态、版本及业务字段。 */
@Component
@RequiredArgsConstructor
public class RequirementPolicy {

  private final MassProperties properties;

  /** 所属类：RequirementPolicy。 用途：同时校验产品经理角色与需求所属人，阻止同角色用户互相操作。 */
  public void owner(AuthenticatedUser actor, Requirement r) {
    if (!actor.has("PRODUCT_MANAGER") || !actor.userId().equals(r.getApplicantUserId()))
      throw BusinessException.forbidden();
  }

  /** 所属类：RequirementPolicy。 用途：同时校验 Leader 角色与当前提交记录的指派审批人。 */
  public void approver(AuthenticatedUser actor, RequirementSubmission s) {
    if (!actor.has("PRODUCT_LEADER") || !actor.userId().equals(s.getAssignedApproverUserId()))
      throw BusinessException.forbidden();
  }

  /** 所属类：RequirementPolicy。 用途：校验当前业务状态允许执行该动作。 */
  public void state(Requirement r, String... allowed) {
    if (!Arrays.asList(allowed).contains(r.getStatus()))
      throw BusinessException.conflict("需求当前状态不允许此操作");
  }

  /** 所属类：RequirementPolicy。 用途：校验客户端批次及版本与数据库一致，拒绝旧批次和旧页面。 */
  public void revision(Requirement r, int submissionNo, Long version) {
    if (r.getCurrentSubmissionNo() != submissionNo || !Objects.equals(r.getRowVersion(), version))
      throw BusinessException.conflict("需求批次或版本已变化，请刷新");
  }

  /** 所属类：RequirementPolicy。 用途：检查上线日期范围和文档 URL 的协议、主机及用户信息。 */
  public void content(RequirementRequests.Content input) {
    if (input.expectedLaunchStartDate().isAfter(input.expectedLaunchEndDate()))
      throw BusinessException.bad("上线开始日期不得晚于结束日期");
    try {
      URI uri = URI.create(input.documentUrl());
      if (!Set.of("http", "https").contains(uri.getScheme())
          || uri.getHost() == null
          || uri.getUserInfo() != null) throw new IllegalArgumentException();
    } catch (IllegalArgumentException e) {
      throw BusinessException.bad("需求文档必须是有效的 HTTP/HTTPS 链接");
    }
  }

  /** 所属类：RequirementPolicy。 用途：按角色、所有权、指派审批人和状态计算界面可执行操作。 */
  public List<String> actions(AuthenticatedUser actor, Requirement r, RequirementSubmission s) {
    List<String> actions = new ArrayList<>();
    boolean owner = actor.has("PRODUCT_MANAGER") && actor.userId().equals(r.getApplicantUserId());
    if (owner && "REJECTED".equals(r.getStatus())) actions.add("RESUBMIT");
    if (owner && properties.getUrgeStatuses().contains(r.getStatus())) actions.add("URGE");
    if (owner && Set.of("PENDING_REVIEW", "PENDING_RE_REVIEW").contains(r.getStatus()))
      actions.add("RECORD_REVIEW");
    if (actor.has("PRODUCT_LEADER")
        && actor.userId().equals(s.getAssignedApproverUserId())
        && "PENDING_APPROVAL".equals(r.getStatus())) actions.addAll(List.of("APPROVE", "REJECT"));
    return actions;
  }
}
