package com.mass.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.Instant;
import lombok.Data;

/** 持久化实体：公司部门同步缓存及父子关系。 */
@Data
@TableName("mass_department")
public class Department {

  @TableId(value = "id", type = IdType.AUTO)
  private Long id;

  private String sourceSystem;

  private String externalDepartmentId;

  private Long parentDepartmentId;

  private String departmentName;

  private Integer isActive;

  private Instant sourceUpdatedAt;

  private Instant lastSyncedAt;

  @TableField(updateStrategy = FieldStrategy.NEVER)
  private Instant createdAt;

  @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
  private Instant updatedAt;
}
