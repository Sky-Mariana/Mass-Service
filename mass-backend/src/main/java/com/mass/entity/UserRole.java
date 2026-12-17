package com.mass.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.Instant;
import lombok.Data;

/** 持久化实体：用户与固定业务角色联合主键映射。 */
@Data
@TableName("mass_user_role")
public class UserRole {

  private Long userId;

  private String roleCode;

  private Instant lastSyncedAt;

  @TableField(updateStrategy = FieldStrategy.NEVER)
  private Instant createdAt;
}
