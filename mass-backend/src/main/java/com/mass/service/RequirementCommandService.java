package com.mass.service;

import com.mass.dto.RequirementActionResponse;
import com.mass.dto.RequirementRequests;
import com.mass.model.AuthenticatedUser;

/** 业务接口：用行锁、版本校验、事件幂等和单事务编排需求写操作及通知。 */
public interface RequirementCommandService {

  /** 所属类：RequirementCommandService。 用途：校验产品经理及产线成员，创建需求、审批快照、SUBMITTED 事件及 Leader 消息；所有写入共用一个事务。 */
  public RequirementActionResponse create(AuthenticatedUser actor, RequirementRequests.Create input);

  /** 所属类：RequirementCommandService。 用途：仅允许本人重提已驳回需求；保留 ID、编号和加急时间，增加批次并重新快照 Leader 和审批期限。 */
  public RequirementActionResponse resubmit(
      AuthenticatedUser actor, long id, RequirementRequests.Resubmit input);

  /** 所属类：RequirementCommandService。 用途：按需求到提交批次顺序加锁，校验指派审批人、状态、版本；通过则创建首轮评审，驳回则保存原因。 */
  public RequirementActionResponse decide(
      AuthenticatedUser actor, long id, RequirementRequests.Decision input, boolean approve);

  /** 所属类：RequirementCommandService。 用途：仅允许提需人录入当前未完成轮次；失败新增下一轮，通过进入已评审终态。 */
  public RequirementActionResponse review(
      AuthenticatedUser actor, long id, RequirementRequests.Review input);

  /** 所属类：RequirementCommandService。 用途：锁需求后读取服务端时间；检查本人、批次及三十秒冷却，再原子保存加急记录、事件及 Leader 强提醒。 */
  public RequirementActionResponse urge(AuthenticatedUser actor, long id, RequirementRequests.Urge input);
}
