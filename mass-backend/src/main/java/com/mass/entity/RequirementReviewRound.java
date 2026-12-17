package com.mass.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.Instant;
import lombok.Data;

/** 持久化实体：提交批次中的一轮评审排期与结果。 */
@Data
@TableName("mass_requirement_review_round")
public class RequirementReviewRound {

  @TableId(value = "id", type = IdType.AUTO)
  private Long id;

  private Long requirementId;

  private Integer submissionNo;

  private Integer roundNo;

  private Instant scheduledAt;

  private String result;

  private Long resultRecordedByUserId;

  private Instant resultRecordedAt;

  private String resultNote;

  private String operationKey;

  @TableField(updateStrategy = FieldStrategy.NEVER)
  private Instant createdAt;

  @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
  private Instant updatedAt;
}
