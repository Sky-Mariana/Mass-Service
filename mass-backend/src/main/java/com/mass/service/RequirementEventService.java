package com.mass.service;

import com.mass.entity.Requirement;
import com.mass.entity.RequirementEvent;
import java.time.Instant;
import java.util.Map;

/** 业务接口：在调用方事务内生成唯一事件、接收人消息与 Outbox 投递任务。 */
public interface RequirementEventService {

  /** 所属类：RequirementEventService。 用途：在业务事务内写入唯一事件、各接收人消息及 Outbox；任一写入失败整体回滚。 */
  public RequirementEvent record(
      Requirement r,
      String eventKey,
      String type,
      Long actorId,
      String before,
      Integer round,
      Map<String, ?> detail,
      Instant now,
      Long... recipients);
}
