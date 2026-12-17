package com.mass.service.impl;

import com.mass.common.exception.BusinessException;
import com.mass.config.MassProperties;
import com.mass.dto.BatchApprovalItemResponse;
import com.mass.dto.RequirementRequests;
import com.mass.model.AuthenticatedUser;
import com.mass.service.BatchApprovalService;
import com.mass.service.RequirementCommandService;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 服务实现类，实现 BatchApprovalService。 逐条执行独立审批事务，隔离单条失败并返回部分成功结果。 */
@Service
@RequiredArgsConstructor
public class BatchApprovalServiceImpl implements BatchApprovalService {

  private final RequirementCommandService requirements;

  private final MassProperties properties;

  /** 所属类：BatchApprovalServiceImpl。 用途：逐条调用 RequirementCommandService 的独立事务审批，单条失败记录原因并继续其他条目。 */
  @Override
  public List<BatchApprovalItemResponse> batch(
      AuthenticatedUser actor, RequirementRequests.Batch batch, boolean approve) {
    if (batch.sharedRejectionReason() != null
        && (approve || !properties.isBatchSharedRejectionReason()))
      throw BusinessException.bad("当前操作不支持共用驳回原因");
    List<BatchApprovalItemResponse> results = new ArrayList<>();
    for (var item : batch.items()) {
      var decision = item.decision();
      if (!approve && batch.sharedRejectionReason() != null)
        decision =
            new RequirementRequests.Decision(
                decision.submissionNo(),
                decision.rowVersion(),
                decision.operationKey(),
                batch.sharedRejectionReason());
      try {
        results.add(
            new BatchApprovalItemResponse(
                item.requirementId(),
                true,
                0,
                "成功",
                requirements.decide(actor, item.requirementId(), decision, approve)));
      } catch (BusinessException e) {
        results.add(
            new BatchApprovalItemResponse(
                item.requirementId(), false, e.status().value(), e.getMessage(), null));
      } catch (org.springframework.dao.DataAccessException e) {
        results.add(
            new BatchApprovalItemResponse(
                item.requirementId(), false, 409, "数据冲突或暂时不可用，请重试该条", null));
      }
    }
    return results;
  }
}
