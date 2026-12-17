package com.mass.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Data;

/** 持久化实体：需求当前状态、批次、轮次、加急时间及版本。 */
@Data
@TableName("mass_requirement")
public class Requirement {

  @TableId(value = "id", type = IdType.AUTO)
  private Long id;

  private String requirementNo;

  private Long productLineId;

  private Long applicantUserId;

  private String title;

  private String businessParty;

  private String businessDemand;

  private String documentUrl;

  private LocalDate expectedLaunchStartDate;

  private LocalDate expectedLaunchEndDate;

  private Instant reviewScheduledAt;

  private String status;

  private Integer currentSubmissionNo;

  private Instant latestSubmittedAt;

  private Integer currentReviewRoundNo;

  private Instant lastUrgedAt;

  private Long rowVersion;

  @TableField(updateStrategy = FieldStrategy.NEVER)
  private Instant createdAt;

  @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
  private Instant updatedAt;
}
