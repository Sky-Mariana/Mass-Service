package com.mass.policy;

import static org.assertj.core.api.Assertions.*;

import com.mass.common.exception.BusinessException;
import com.mass.config.MassProperties;
import com.mass.dto.RequirementRequests;
import com.mass.entity.Requirement;
import com.mass.entity.RequirementSubmission;
import com.mass.model.AuthenticatedUser;
import java.time.*;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 验证业务状态、数据所有权、审批归属及内容校验的单元测试。 */
class RequirementPolicyTest {

  private final RequirementPolicy policy = new RequirementPolicy(new MassProperties());

  /** 所属类：RequirementPolicyTest。 用途：执行 ownershipAndAssigneeMustBothMatchRoles 操作，供当前模块或测试场景使用。 */
  @Test
  public void ownershipAndAssigneeMustBothMatchRoles() {
    Requirement r = new Requirement();
    r.setApplicantUserId(1L);
    assertThatThrownBy(
            () ->
                policy.owner(new AuthenticatedUser(2L, "其他产品", Set.of("PRODUCT_MANAGER"), null), r))
        .isInstanceOf(BusinessException.class);
    RequirementSubmission s = new RequirementSubmission();
    s.setAssignedApproverUserId(3L);
    assertThatThrownBy(
            () ->
                policy.approver(
                    new AuthenticatedUser(4L, "其他Leader", Set.of("PRODUCT_LEADER"), null), s))
        .isInstanceOf(BusinessException.class);
  }

  /** 所属类：RequirementPolicyTest。 用途：执行 terminalStateAndOldRevisionAreRejected 操作，供当前模块或测试场景使用。 */
  @Test
  public void terminalStateAndOldRevisionAreRejected() {
    Requirement r = new Requirement();
    r.setStatus("REVIEWED");
    r.setCurrentSubmissionNo(2);
    r.setRowVersion(3L);
    assertThatThrownBy(() -> policy.state(r, "PENDING_REVIEW"))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> policy.revision(r, 1, 3L)).isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> policy.revision(r, 2, 2L)).isInstanceOf(BusinessException.class);
  }

  /** 所属类：RequirementPolicyTest。 用途：执行 documentProtocolAndDateRangeAreValidated 操作，供当前模块或测试场景使用。 */
  @Test
  public void documentProtocolAndDateRangeAreValidated() {
    var day = LocalDate.of(2026, 12, 11);
    assertThatThrownBy(
            () ->
                policy.content(
                    new RequirementRequests.Content(
                        1L,
                        "名称",
                        "业务方",
                        "诉求",
                        "javascript:alert(1)",
                        day,
                        day,
                        OffsetDateTime.now())))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(
            () ->
                policy.content(
                    new RequirementRequests.Content(
                        1L,
                        "名称",
                        "业务方",
                        "诉求",
                        "https://example.com",
                        day.plusDays(1),
                        day,
                        OffsetDateTime.now())))
        .isInstanceOf(BusinessException.class);
  }
}
