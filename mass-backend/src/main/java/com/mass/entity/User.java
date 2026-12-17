package com.mass.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.Instant;
import lombok.Data;

/** 持久化实体：公司用户身份缓存及有效状态。 */
@Data
@TableName("mass_user")
public class User {

  @TableId(value = "id", type = IdType.AUTO)
  private Long id;

  private String sourceSystem;

  private String externalUserId;

  private String accountName;

  private String displayName;

  private Long departmentId;

  private String avatarUrl;

  private Integer isActive;

  private Instant sourceUpdatedAt;

  private Instant lastSyncedAt;

  @TableField(updateStrategy = FieldStrategy.NEVER)
  private Instant createdAt;

  @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
  private Instant updatedAt;
}
