package com.mass.service;

import com.mass.dto.BatchApprovalItemResponse;
import com.mass.dto.RequirementRequests;
import com.mass.model.AuthenticatedUser;
import java.util.List;

/** 业务接口：逐条执行独立审批事务，隔离单条失败并返回部分成功结果。 */
public interface BatchApprovalService {

  /** 所属类：BatchApprovalService。 用途：逐条调用 RequirementCommandService 的独立事务审批，单条失败记录原因并继续其他条目。 */
  public List<BatchApprovalItemResponse> batch(
      AuthenticatedUser actor, RequirementRequests.Batch batch, boolean approve);
}
