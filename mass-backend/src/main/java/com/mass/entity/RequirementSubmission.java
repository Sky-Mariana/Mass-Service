package com.mass.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.Instant;
import lombok.Data;

/** 持久化实体：提交审批轮次、内容快照、指派审批人及超时阈值。 */
@Data
@TableName("mass_requirement_submission")
public class RequirementSubmission {

  @TableId(value = "id", type = IdType.AUTO)
  private Long id;

  private Long requirementId;

  private Integer submissionNo;

  private Long submittedByUserId;

  private Long assignedApproverUserId;

  private Instant submittedAt;

  private Integer approvalTimeoutSeconds;

  private Instant approvalDueAt;

  private String contentSnapshot;

  private String decision;

  private Long decidedByUserId;

  private Instant decidedAt;

  private String rejectionReason;

  private String approvalOperationKey;

  private Instant overdueEventCreatedAt;

  @TableField(updateStrategy = FieldStrategy.NEVER)
  private Instant createdAt;

  @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
  private Instant updatedAt;
}
