package com.mass.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.Instant;
import lombok.Data;

/** 持久化实体：需求业务事件历史及通知来源。 */
@Data
@TableName("mass_requirement_event")
public class RequirementEvent {

  @TableId(value = "id", type = IdType.AUTO)
  private Long id;

  private Long requirementId;

  private Integer submissionNo;

  private Integer reviewRoundNo;

  private String eventKey;

  private String eventType;

  private Long actorUserId;

  private String statusBefore;

  private String statusAfter;

  private String detail;

  private Instant occurredAt;

  @TableField(updateStrategy = FieldStrategy.NEVER)
  private Instant createdAt;
}
