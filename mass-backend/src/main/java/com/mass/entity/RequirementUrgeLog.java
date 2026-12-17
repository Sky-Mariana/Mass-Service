package com.mass.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.Instant;
import lombok.Data;

/** 持久化实体：成功加急记录与需求维度幂等键。 */
@Data
@TableName("mass_requirement_urge_log")
public class RequirementUrgeLog {

  @TableId(value = "id", type = IdType.AUTO)
  private Long id;

  private Long requirementId;

  private Integer submissionNo;

  private Long actorUserId;

  private String operationKey;

  private Instant urgedAt;
}
